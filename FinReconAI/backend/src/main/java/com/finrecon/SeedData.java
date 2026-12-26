package com.finrecon;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
@Component
public class SeedData implements CommandLineRunner {
    private final JdbcTemplate db;
    public SeedData(JdbcTemplate db) { this.db=db; }
    public void run(String... args) {
        if (db.queryForObject("SELECT COUNT(*) FROM reconciliation_mutex", Integer.class)==0)
            db.update("INSERT INTO reconciliation_mutex VALUES (1)");
        po("PO-1001","SUP-001","Aster Office Supplies","50000","18");
        po("PO-1002","SUP-002","Meridian Logistics","24000","18");
        po("PO-1003","SUP-003","Harbor Technologies","32000","18");
        po("PO-1004","SUP-004","Northstar Services","18000","18");
        pay("PAY-901","SUP-001","INV-1001","59000","SETTLED");
        pay("PAY-902","SUP-002","INV-1002","28320","SETTLED");
        pay("PAY-903","SUP-003","INV-1003","30000","SETTLED");
        pay("PAY-904","SUP-003","INV-1003","7760","PENDING");
        pay("PAY-905","SUP-004","INV-1004","21240","SETTLED");
    }
    private void po(String id,String v,String name,String total,String gst) {
        if (db.queryForObject("SELECT COUNT(*) FROM purchase_orders WHERE po_number=?",Integer.class,id)==0)
            db.update("INSERT INTO purchase_orders VALUES (?,?,?,?,?)",id,v,name,new BigDecimal(total),new BigDecimal(gst));
    }
    private void pay(String id,String v,String i,String amt,String s) {
        if (db.queryForObject("SELECT COUNT(*) FROM payments WHERE payment_id=?",Integer.class,id)==0)
            db.update("INSERT INTO payments VALUES (?,?,?,?,?)",id,v,i,new BigDecimal(amt),s);
    }
}
