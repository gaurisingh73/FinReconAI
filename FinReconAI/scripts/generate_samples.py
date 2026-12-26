"""Regenerate synthetic invoices with: pip install reportlab; python scripts/generate_samples.py."""
from pathlib import Path
from reportlab.pdfgen import canvas
from reportlab.lib.colors import HexColor
from reportlab.lib.pagesizes import A4

samples = Path(__file__).resolve().parents[1] / "samples"
samples.mkdir(exist_ok=True)
invoices = [
    ("01-clean-invoice.pdf","Aster Office Supplies","SUP-001","INV-1001","PO-1001","50000.00","18","9000.00","59000.00"),
    ("02-gst-mismatch.pdf","Meridian Logistics","SUP-002","INV-1002","PO-1002","24000.00","18","4000.00","28000.00"),
    ("03-partial-payment.pdf","Harbor Technologies","SUP-003","INV-1003","PO-1003","32000.00","18","5760.00","37760.00"),
    ("04-po-mismatch.pdf","Northstar Services","SUP-004","INV-1004","PO-1004","17000.00","18","3060.00","20060.00"),
    ("05-missing-po.pdf","Aster Office Supplies","SUP-001","INV-1005","PO-9999","12000.00","18","2160.00","14160.00"),
]
for filename,vendor,code,inv,po,subtotal,rate,gst,total in invoices:
    c=canvas.Canvas(str(samples/filename),pagesize=A4)
    w,h=A4
    c.setFillColor(HexColor("#173c38"));c.rect(0,h-140,w,140,fill=1,stroke=0)
    c.setFillColor(HexColor("#ffffff"));c.setFont("Helvetica-Bold",27);c.drawString(48,h-64,"TAX INVOICE")
    c.setFont("Helvetica",14);c.drawString(48,h-93,vendor)
    c.setFillColor(HexColor("#d1eee4"));c.setFont("Helvetica",10);c.drawString(48,h-115,"SYNTHETIC FINRECON AI DEMO DOCUMENT")
    y=h-185
    for label,value in [("Supplier code",code),("Invoice number",inv),("Purchase order",po),("Invoice date","2026-12-01"),("Subtotal",subtotal),("GST rate",rate),("GST amount",gst),("Grand total",total)]:
        c.setFillColor(HexColor("#193a31"));c.setFont("Helvetica-Bold" if label=="Grand total" else "Helvetica",14)
        c.drawString(48,y,f"{label}: {value}")
        c.setStrokeColor(HexColor("#dce6e0"));c.line(48,y-12,w-48,y-12)
        y-=53
    c.setFont("Helvetica",10);c.setFillColor(HexColor("#657e74"));c.drawString(48,64,"Currency: INR. For demonstration only. Not a valid tax invoice.")
    c.save()
print("Generated",len(invoices),"sample invoices.")
