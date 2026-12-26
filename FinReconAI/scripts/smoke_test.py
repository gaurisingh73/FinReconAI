"""Integration smoke test. Requires fresh running services; creates test invoices.
Usage: python scripts/smoke_test.py [base_url]
"""
import json, sys, uuid
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.error import HTTPError
base=(sys.argv[1] if len(sys.argv)>1 else "http://localhost:8080").rstrip("/")+"/api"
samples=Path(__file__).resolve().parents[1]/"samples"
def call(path,method="GET",body=None,headers=None,expected=200):
    if isinstance(body,dict):
        body=json.dumps(body).encode()
        headers={"Content-Type":"application/json"}
    try:
        with urlopen(Request(base+path,data=body,headers=headers or {},method=method),timeout=100) as res:
            status=res.status; payload=json.load(res)
    except HTTPError as exc:
        status=exc.code;payload=json.load(exc)
    assert status==expected,(path,status,payload)
    return payload
def upload(name):
    boundary=uuid.uuid4().hex
    pdf=(samples/name).read_bytes()
    body=(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{name}"\r\nContent-Type: application/pdf\r\n\r\n'.encode()+pdf+f'\r\n--{boundary}--\r\n'.encode())
    return call("/invoices/upload","POST",body,{"Content-Type":f"multipart/form-data; boundary={boundary}"},201)
assert call("/health")["status"]=="ok"
assert not call("/invoices"),"Use a fresh database for this smoke test."
good=upload("01-clean-invoice.pdf")
assert good["status"]=="PENDING_REVIEW" and good["report"]["failedCount"]==0
approved=call("/invoices/"+good["id"]+"/approve","POST",{"note":"Verified original invoice and reference records"})
assert approved["status"]=="APPROVED"
for name,code in [("02-gst-mismatch.pdf","GST_AMOUNT"),("03-partial-payment.pdf","PAYMENT"),("04-po-mismatch.pdf","PO_SUBTOTAL"),("05-missing-po.pdf","PO_MISSING"),("01-clean-invoice.pdf","DUPLICATE")]:
    r=upload(name);assert r["status"]=="NEEDS_ATTENTION"
    assert code in [c["code"] for c in r["report"]["checks"] if not c["passed"]],r
    blocked=call("/invoices/"+r["id"]+"/approve","POST",{"note":"Testing approval guard"},expected=409)
    assert blocked["status"]=="NEEDS_ATTENTION"
    if code=="DUPLICATE":
        assert call("/invoices/"+r["id"]+"/reject","POST",{"note":"Duplicate of approved invoice"})["status"]=="REJECTED"
assert call("/invoices/"+good["id"]+"/recheck","POST",expected=409)
assert any(a["action"]=="APPROVED" for a in call("/invoices/"+good["id"])["audit"])
# Verify reference-record creation and correction workflow.
call("/purchase-orders","POST",{"poNumber":"PO-TEST","vendorCode":"SUP-TEST","vendorName":"Test Supplier","subtotal":"1000","gstRate":"18"},expected=201)
call("/payments","POST",{"paymentId":"PAY-TEST","vendorCode":"SUP-TEST","invoiceNumber":"INV-TEST","amount":"1180","status":"SETTLED"},expected=201)
manual={"vendorCode":"SUP-TEST","invoiceNumber":"INV-TEST","poNumber":"PO-TEST","invoiceDate":"2026-12-01","subtotal":"1000","gstRate":"18","gstAmount":"120","total":"1120"}
created=call("/invoices","POST",manual,expected=201)
assert created["status"]=="NEEDS_ATTENTION"
manual.update({"gstAmount":"180","total":"1180"})
corrected=call("/invoices/"+created["id"],"PUT",manual)
assert corrected["status"]=="PENDING_REVIEW"
assert call("/invoices/"+created["id"]+"/approve","POST",{"note":"Verified corrected fields"})["status"]=="APPROVED"
print("PASS: PDF upload, matching, GST, partial payment, missing PO, duplicate, approval, rejection, audit, immutable status, reference creation, correction and approval.")
