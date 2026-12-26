# FinRecon AI
**Agent-assisted invoice reconciliation and human-controlled financial review.**

FinRecon AI reconciles supplier invoices against purchase orders and settled payment records. It uses an LLM for structured document extraction (Gemini mode), LangGraph for an auditable multi-step validation workflow, Spring Boot for the transactional system of record, and React for the review dashboard.

## Demo

The repository includes five synthetic PDFs and matching synthetic PO/payment reference data. No API key is needed for the bundled demo. Demo mode is a deliberately limited deterministic parser, **not an LLM**; enable Gemini mode for model-powered extraction.

### Quick start (Docker Compose, recommended)

Install Docker Desktop with Compose V2. From the project root:

```bash
cp .env.example .env
docker compose up --build
```

Open **http://localhost:3000**. Wait for the services to start. Upload `samples/01-clean-invoice.pdf`; the agent should report all checks passed. Open the invoice, verify the extracted fields against the original PDF, write a reviewer note, and select **Approve**. The status changes to Reconciled. The dashboard uses persisted PostgreSQL data.

Use the Purchase orders and Payments tabs to add your own local reference records; these actions do not submit any real purchase orders or initiate payments. For other scenarios, upload the remaining PDFs and check the discrepancy report. Upload the clean PDF again to trigger duplicate detection. You can correct extracted fields, rerun checks, reject an invoice, and export the discrepancy report to CSV. Uploading creates a new record; approved/rejected invoices are immutable.

### Enable real Gemini extraction

Edit the local `.env` (never commit it):

```dotenv
AI_PROVIDER=gemini
GEMINI_API_KEY=your_key_here
GEMINI_MODEL=gemini-2.5-flash
```

Use an available Gemini model that accepts PDF input and JSON output; model access varies by account. Restart with `docker compose up -d --build`. Gemini mode sends the PDF to Google's API; use only documents you are authorized to send. It returns typed fields, not financial decisions. Invalid/missing fields fail closed; use manual input as a fallback. The original PDF is not stored by the application.

### Run locally without Docker

Requirements: JDK 21, Maven 3.9+, Python 3.11/3.12, Node.js 20.19+ or 22+, PostgreSQL 16 (optional demo H2 profile).

Terminal 1:
```bash
cd ai
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
AI_PROVIDER=demo uvicorn main:app --host 127.0.0.1 --port 8000
```

Terminal 2 (H2 file database for local demos; not production):
```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=demo -Dspring-boot.run.arguments=--server.address=127.0.0.1
```

For PostgreSQL instead, create a database and account; supply `DB_URL`, `DB_USER`, `DB_PASSWORD` and run without the demo profile. The SQL schema and synthetic reference records initialize on startup. A different AI host can be provided via `AI_URL`.

Terminal 3:
```bash
cd frontend
npm ci
npm run dev -- --host 127.0.0.1
```
Open **http://localhost:5173** (Vite proxies `/api` to Spring Boot).

## Architecture

```mermaid
flowchart TD
  R[React review dashboard] -->|REST / multipart upload| J[Spring Boot API]
  J -->|Read trusted reference records| DB[(PostgreSQL)]
  J -->|PDF or validation context| P[FastAPI AI service]
  P -->|Optional PDF extraction| G[Gemini LLM]
  P --> L[LangGraph]
  L --> GST[GST arithmetic]
  GST --> PO[Purchase order match]
  PO --> DUP[Duplicate detection]
  DUP --> PAY[Settled payment match]
  PAY --> D{Any failure?}
  D -->|Yes| E[Flag discrepancies]
  D -->|No| H[Await human approval]
  E --> J
  H --> J
  J -->|Persist report and audit| DB
  R -->|Reviewer approves or rejects| J
```

**Important design choices**
- Spring Boot is the only writer of invoice status. It fetches trusted reference data from the relational DB, invokes Python via REST, and persists structured reports and audit events.
- Python uses exact Decimal arithmetic, not the LLM, to verify monetary values. The graph has a conditional branch for clean vs flagged documents. This is a bounded agent-assisted workflow, not an autonomous financial decision-maker.
- Every invoice requires a human decision. Approval reruns checks against current data under a database row lock, closing the check/approve race between concurrent invoice operations. Rejected duplicates are excluded from duplicate checks. If another active duplicate blocks approval, reject that duplicate and recheck the original.
- Payment matching sums settled payments scoped to supplier and invoice number; pending or failed payments do not count.
- PostgreSQL stores the PO/payment registers, invoice fields/status, serialized check evidence, audit events. The H2 profile is only a local convenience.
- The LLM output is validated with Pydantic and Java Bean Validation. Provider output cannot directly change financial status.

## Sample cases

| Sample | Expected result on a fresh database |
| --- | --- |
| 01-clean-invoice.pdf | All checks pass; pending human approval |
| 02-gst-mismatch.pdf | Wrong GST amount, total and payment mismatch |
| 03-partial-payment.pdf | Payment mismatch; pending payment excluded |
| 04-po-mismatch.pdf | Purchase order amount and payment mismatch |
| 05-missing-po.pdf | PO missing and payment mismatch |
| Upload 01 again | Duplicate invoice detection |

These are intentionally simplified, single-currency, single-GST-rate examples. Real GST compliance requires line tax classifications, effective dates, tax jurisdiction and CGST/SGST/IGST rules; the MVP verifies configured rate and arithmetic only, not statutory eligibility or filings.

## API

| Method | Route | Purpose |
| --- | --- | --- |
| GET | /api/health | AI service health and extraction mode |
| GET | /api/invoices | Invoice queue |
| POST | /api/invoices/upload | Multipart PDF extraction + checks |
| POST | /api/invoices | Manual invoice entry + checks |
| GET | /api/invoices/{id} | Detail, audit, trusted references |
| PUT | /api/invoices/{id} | Correct fields and reevaluate |
| POST | /api/invoices/{id}/recheck | Rerun validation |
| POST | /api/invoices/{id}/approve | Revalidate and approve with note |
| POST | /api/invoices/{id}/reject | Reject with note |
| GET | /api/purchase-orders | Reference purchase order register |
| POST | /api/purchase-orders | Add a local purchase order reference |
| GET | /api/payments | Reference payment register |
| POST | /api/payments | Add a local payment reference |

Approve/reject body: `{"note":"Reviewed against original invoice and PO"}`. An approval that fails newly rerun checks returns HTTP 409 with the updated invoice.

Example manual entry:
```json
{
  "vendorCode": "SUP-001",
  "invoiceNumber": "INV-1001",
  "poNumber": "PO-1001",
  "invoiceDate": "2026-12-01",
  "subtotal": "50000.00",
  "gstRate": "18",
  "gstAmount": "9000.00",
  "total": "59000.00"
}
```

## Tests

```bash
cd ai
python -m unittest discover -s tests -v
cd ../backend
mvn test
cd ../frontend
npm run build
```

With a fresh running instance, from the project root run the integration smoke test:
```bash
python scripts/smoke_test.py http://localhost:3000
# or direct Spring Boot on http://localhost:8080
```
The script deliberately creates demo records and approves/rejects some. Don't run it against a real financial dataset.

## Project structure

```
FinReconAI/
  frontend/       React + Vite dashboard, invoice review, CSV export
  backend/        Java 21 + Spring Boot, JDBC transactions, REST API
  ai/             FastAPI, Gemini PDF extraction, LangGraph checks
  samples/        Synthetic invoice PDFs
  scripts/        Sample generator and integration test
  compose.yaml    PostgreSQL + the three app services
```

## Scope and production hardening

This is a portfolio MVP, not an accounting or tax-compliance product. It is intentionally local and single-reviewer, with synthetic reference data; no login/RBAC, live ERP integration, actual payment initiation, OCR fallback in demo mode, invoice line matching or production deployment. Add authenticated reviewers, per-tenant authorization, immutable audit identity and retention policy, idempotent ingestion, proper secrets management, document storage with access controls, external ERP sync, more robust invoice matching, monitoring, rate limits and comprehensive security tests before deploying to other people. All financial amounts and reports must be checked by authorized reviewers. Do not expose the API publicly.

## Interview discussion

Why use Python and Spring Boot together? Python exposes the AI orchestration and document extraction as an independently deployable REST service. Java handles business rules, transaction boundaries, persistence and approval. The LLM extracts information; deterministic tools verify calculations. Approval is deliberately human-controlled, preserving auditability.
