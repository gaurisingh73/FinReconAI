package com.finrecon;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static com.finrecon.Models.*;

@Service
public class ReconciliationService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final AiClient ai;
    private final Validator validator;
    public ReconciliationService(JdbcTemplate db, ObjectMapper json, AiClient ai, Validator validator) {
        this.db=db; this.json=json; this.ai=ai; this.validator=validator;
    }

    public List<InvoiceRecord> list() {
        return db.query("SELECT * FROM invoices ORDER BY created_at DESC, id", this::mapRecord);
    }
    public InvoiceRecord get(String id) {
        return db.query("SELECT * FROM invoices WHERE id=?",this::mapRecord,id).stream().findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Invoice not found."));
    }
    public Detail detail(String id) {
        var r=get(id);
        List<Audit> audits=db.query("SELECT action,note,occurred_at FROM audit_events WHERE invoice_id=? ORDER BY occurred_at, id",
            (rs,n)->new Audit(rs.getString(1),rs.getString(2),rs.getString(3)),id);
        return new Detail(r,audits,po(r.invoice().poNumber()),payments(r.invoice()));
    }
    public List<Map<String,Object>> purchaseOrders() {
        return db.query("SELECT * FROM purchase_orders ORDER BY po_number",(rs,n)->Map.of(
            "poNumber",rs.getString("po_number"),"vendorCode",rs.getString("vendor_code"),"vendorName",rs.getString("vendor_name"),
            "subtotal",rs.getBigDecimal("subtotal"),"gstRate",rs.getBigDecimal("gst_rate")));
    }
    public List<Map<String,Object>> allPayments() {
        return db.query("SELECT * FROM payments ORDER BY payment_id",(rs,n)->Map.of(
            "paymentId",rs.getString("payment_id"),"vendorCode",rs.getString("vendor_code"),"invoiceNumber",rs.getString("invoice_number"),
            "amount",rs.getBigDecimal("amount"),"status",rs.getString("status")));
    }
    @Transactional
    public Map<String,Object> addPurchaseOrder(PurchaseOrderEntry entry) {
        lock();
        String id=key(entry.poNumber()), vendor=key(entry.vendorCode());
        if (po(id)!=null) throw new ResponseStatusException(HttpStatus.CONFLICT,"Purchase order already exists.");
        db.update("INSERT INTO purchase_orders VALUES (?,?,?,?,?)",id,vendor,entry.vendorName().strip(),entry.subtotal(),entry.gstRate());
        return Map.of("poNumber",id,"vendorCode",vendor,"vendorName",entry.vendorName().strip(),"subtotal",entry.subtotal(),"gstRate",entry.gstRate());
    }
    @Transactional
    public Map<String,Object> addPayment(PaymentEntry entry) {
        lock();
        String id=key(entry.paymentId()),vendor=key(entry.vendorCode()),invoice=key(entry.invoiceNumber());
        if (db.queryForObject("SELECT COUNT(*) FROM payments WHERE payment_id=?",Integer.class,id)>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Payment ID already exists.");
        if (db.queryForObject("SELECT COUNT(*) FROM invoices WHERE vendor_code=? AND invoice_number=? AND status='APPROVED'",Integer.class,vendor,invoice)>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Payments cannot be added to an approved invoice in this MVP.");
        db.update("INSERT INTO payments VALUES (?,?,?,?,?)",id,vendor,invoice,entry.amount(),entry.status());
        return Map.of("paymentId",id,"vendorCode",vendor,"invoiceNumber",invoice,"amount",entry.amount(),"status",entry.status());
    }
    private String key(String value) { return value.strip().toUpperCase(java.util.Locale.ROOT); }
    @Transactional
    public InvoiceRecord create(Invoice raw, String source, String extractionMode) {
        Invoice invoice=valid(raw);
        lock();
        String id=UUID.randomUUID().toString(), now=Instant.now().toString();
        Report report=evaluate(id,invoice);
        String status=reviewStatus(report);
        db.update("INSERT INTO invoices (id,vendor_code,invoice_number,po_number,status,source_name,extraction_mode,invoice_json,report_json,created_at,updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
            id,invoice.vendorCode(),invoice.invoiceNumber(),invoice.poNumber(),status,source,extractionMode,encode(invoice),encode(report),now,now);
        audit(id,"INGESTED","Source: "+source+"; extraction: "+extractionMode);
        audit(id,"RECONCILED_CHECKS",summary(report));
        return get(id);
    }
    @Transactional
    public InvoiceRecord edit(String id, Invoice raw) {
        lock(); var existing=get(id); ensureOpen(existing);
        Invoice invoice=valid(raw);
        var report=evaluate(id,invoice);
        db.update("UPDATE invoices SET vendor_code=?, invoice_number=?, po_number=?, invoice_json=?, report_json=?, status=?, updated_at=? WHERE id=?",
            invoice.vendorCode(),invoice.invoiceNumber(),invoice.poNumber(),encode(invoice),encode(report),reviewStatus(report),Instant.now().toString(),id);
        audit(id,"FIELDS_CORRECTED","Reviewer corrected invoice fields. Previous: "+encode(existing.invoice()));
        audit(id,"RECONCILED_CHECKS",summary(report));
        return get(id);
    }
    @Transactional
    public InvoiceRecord recheck(String id) {
        lock(); var existing=get(id); ensureOpen(existing);
        var report=evaluate(id,existing.invoice());
        saveReport(id,report,reviewStatus(report));
        audit(id,"RECONCILED_CHECKS",summary(report));
        return get(id);
    }
    @Transactional
    public InvoiceRecord approve(String id,String note) {
        lock(); var existing=get(id); ensureOpen(existing);
        // Always recalculate against the latest committed data under the shared DB lock.
        var report=evaluate(id,existing.invoice());
        if (!report.eligibleForApproval()) {
            saveReport(id,report,"NEEDS_ATTENTION");
            audit(id,"APPROVAL_BLOCKED",summary(report));
            return get(id); // HTTP endpoint returns this updated result; UI shows blocked status.
        }
        saveReport(id,report,"APPROVED");
        audit(id,"APPROVED",note.strip());
        return get(id);
    }
    @Transactional
    public InvoiceRecord reject(String id,String note) {
        lock(); var existing=get(id); ensureOpen(existing);
        db.update("UPDATE invoices SET status='REJECTED',updated_at=? WHERE id=?",Instant.now().toString(),id);
        audit(id,"REJECTED",note.strip());
        return get(id);
    }
    private void lock() { db.queryForObject("SELECT id FROM reconciliation_mutex WHERE id=1 FOR UPDATE",Integer.class); }
    private void ensureOpen(InvoiceRecord r) {
        if (r.status().equals("APPROVED")||r.status().equals("REJECTED"))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Finalized invoices are immutable.");
    }
    private Invoice valid(Invoice i) {
        if(i==null || !validator.validate(i).isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Missing or invalid invoice fields.");
        return i.normalized();
    }
    private Report evaluate(String id, Invoice invoice) {
        var dup=db.queryForList("SELECT id FROM invoices WHERE vendor_code=? AND invoice_number=? AND status<>'REJECTED' AND id<>? ORDER BY id",
            String.class,invoice.vendorCode(),invoice.invoiceNumber(),id);
        return ai.reconcile(new ReconciliationInput(invoice,po(invoice.poNumber()),payments(invoice),dup));
    }
    private PurchaseOrder po(String id) {
        return db.query("SELECT po_number,vendor_code,subtotal,gst_rate FROM purchase_orders WHERE po_number=?",
            (rs,n)->new PurchaseOrder(rs.getString(1),rs.getString(2),rs.getBigDecimal(3),rs.getBigDecimal(4)),id)
            .stream().findFirst().orElse(null);
    }
    private List<Payment> payments(Invoice i) {
        return db.query("SELECT payment_id,amount,status FROM payments WHERE vendor_code=? AND invoice_number=? ORDER BY payment_id",
            (rs,n)->new Payment(rs.getString(1),rs.getBigDecimal(2),rs.getString(3)),i.vendorCode(),i.invoiceNumber());
    }
    private void audit(String id,String action,String note) {
        db.update("INSERT INTO audit_events VALUES (?,?,?,?,?)",UUID.randomUUID().toString(),id,action,note,Instant.now().toString());
    }
    private void saveReport(String id,Report report,String status) {
        db.update("UPDATE invoices SET report_json=?,status=?,updated_at=? WHERE id=?",encode(report),status,Instant.now().toString(),id);
    }
    private String reviewStatus(Report r) {return r.eligibleForApproval()?"PENDING_REVIEW":"NEEDS_ATTENTION";}
    private String summary(Report r) {return r.failedCount()+" discrepancies; "+r.checks().size()+" checks executed.";}
    private InvoiceRecord mapRecord(ResultSet rs,int n) throws SQLException {
        return new InvoiceRecord(rs.getString("id"), decode(rs.getString("invoice_json"),Invoice.class),
            rs.getString("status"),rs.getString("source_name"),rs.getString("extraction_mode"),
            decode(rs.getString("report_json"),Report.class),rs.getString("created_at"),rs.getString("updated_at"));
    }
    private String encode(Object value) {
        try {return json.writeValueAsString(value);} catch (Exception e) {throw new IllegalStateException(e);}
    }
    private <T>T decode(String value,Class<T> type) {
        try {return json.readValue(value,type);} catch (Exception e) {throw new IllegalStateException(e);}
    }
}
