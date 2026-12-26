import unittest
from main import Invoice, PurchaseOrder, Payment, ReconciliationInput, reconcile
from decimal import Decimal

class ReconcileTests(unittest.TestCase):
    def setUp(self):
        self.i = Invoice(vendorCode="SUP-001", invoiceNumber="INV-001", poNumber="PO-001",
                         invoiceDate="2026-12-01", subtotal="1000", gstRate="18", gstAmount="180", total="1180")
        self.po = PurchaseOrder(poNumber="PO-001", vendorCode="SUP-001", subtotal="1000", gstRate="18")
        self.p = Payment(paymentId="PAY-1", amount="1180", status="SETTLED")

    def test_clean(self):
        r = reconcile(ReconciliationInput(invoice=self.i, purchaseOrder=self.po, payments=[self.p]))
        self.assertTrue(r["eligibleForApproval"])
        self.assertEqual(r["trace"][-1], "await_human_approval")

    def test_duplicate(self):
        r = reconcile(ReconciliationInput(invoice=self.i, purchaseOrder=self.po, payments=[self.p], duplicateIds=["prior"]))
        self.assertFalse(r["eligibleForApproval"])
        self.assertIn("DUPLICATE", [x["code"] for x in r["checks"] if not x["passed"]])

    def test_bad_gst_missing_po_pending_payment(self):
        i = self.i.model_copy(update={"gstAmount": Decimal("100")})
        r = reconcile(ReconciliationInput(invoice=i, payments=[self.p.model_copy(update={"status":"PENDING"})]))
        self.assertFalse(r["eligibleForApproval"])
        self.assertEqual({x["code"] for x in r["checks"] if not x["passed"]}, {"GST_AMOUNT", "PO_MISSING", "PAYMENT"})

    def test_partial_and_overpayment(self):
        for amt in ("1000", "1200"):
            r = reconcile(ReconciliationInput(invoice=self.i, purchaseOrder=self.po, payments=[self.p.model_copy(update={"amount": Decimal(amt)})]))
            self.assertFalse(r["eligibleForApproval"])

    def test_multiple_settled_payments(self):
        payments = [Payment(paymentId="a", amount="1000", status="SETTLED"), Payment(paymentId="b", amount="180", status="SETTLED")]
        self.assertTrue(reconcile(ReconciliationInput(invoice=self.i, purchaseOrder=self.po, payments=payments))["eligibleForApproval"])
if __name__ == "__main__":
    unittest.main()
