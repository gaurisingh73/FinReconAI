package com.finrecon;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import jakarta.validation.constraints.*;

public final class Models {
    private Models() {}
    public record Invoice(
        @NotBlank @Size(max=80) String vendorCode,
        @NotBlank @Size(max=100) String invoiceNumber,
        @NotBlank @Size(max=100) String poNumber,
        @NotNull LocalDate invoiceDate,
        @NotNull @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal subtotal,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer=3,fraction=2) BigDecimal gstRate,
        @NotNull @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal gstAmount,
        @NotNull @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal total
    ) {
        public Invoice normalized() {
            return new Invoice(vendorCode.strip().toUpperCase(java.util.Locale.ROOT),
                invoiceNumber.strip().toUpperCase(java.util.Locale.ROOT),
                poNumber.strip().toUpperCase(java.util.Locale.ROOT), invoiceDate, subtotal, gstRate, gstAmount, total);
        }
    }
    public record PurchaseOrderEntry(
        @NotBlank @Size(max=100) String poNumber,
        @NotBlank @Size(max=80) String vendorCode,
        @NotBlank @Size(max=120) String vendorName,
        @NotNull @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal subtotal,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer=3,fraction=2) BigDecimal gstRate
    ) {}
    public record PaymentEntry(
        @NotBlank @Size(max=100) String paymentId,
        @NotBlank @Size(max=80) String vendorCode,
        @NotBlank @Size(max=100) String invoiceNumber,
        @NotNull @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal amount,
        @NotBlank @Pattern(regexp="SETTLED|PENDING|FAILED") String status
    ) {}
    public record PurchaseOrder(String poNumber, String vendorCode, BigDecimal subtotal, BigDecimal gstRate) {}
    public record Payment(String paymentId, BigDecimal amount, String status) {}
    public record Check(String code, String label, boolean passed, String detail) {}
    public record Report(List<Check> checks, List<String> trace, boolean eligibleForApproval, int failedCount) {}
    public record ReconciliationInput(Invoice invoice, PurchaseOrder purchaseOrder, List<Payment> payments, List<String> duplicateIds) {}
    public record Extraction(Invoice invoice, String extractionMode) {}
    public record InvoiceRecord(String id, Invoice invoice, String status, String sourceName, String extractionMode, Report report, String createdAt, String updatedAt) {}
    public record Audit(String action, String note, String occurredAt) {}
    public record Detail(InvoiceRecord record, List<Audit> audit, PurchaseOrder purchaseOrder, List<Payment> payments) {}
    public record Decision(@NotBlank @Size(max=500) String note) {}
}
