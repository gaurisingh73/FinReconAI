# FinRecon AI

**An AI-assisted invoice reconciliation platform with human-in-the-loop financial approval.**

FinRecon AI automates the verification of supplier invoices against purchase orders and payment records. It combines an intelligent document extraction service with deterministic financial validation, discrepancy reporting, and a human-controlled approval workflow.

The platform uses **Spring Boot** as the transactional backend and **Python, FastAPI, and LangGraph** for AI orchestration, while providing a React dashboard for finance reviewers.

## Features

- **AI-powered invoice extraction:** Extract structured invoice fields from PDF documents using Google Gemini.
- **Purchase order reconciliation:** Compare invoice supplier, purchase order number, amount, and GST rate with reference records.
- **Duplicate detection:** Identify repeated invoices using supplier and invoice identifiers.
- **GST validation:** Verify configured tax rates, calculated tax amounts, and invoice totals using exact decimal arithmetic.
- **Payment reconciliation:** Detect missing, partial, and excess payments using settled payment records.
- **Discrepancy reporting:** Display validation results and export reports as CSV.
- **Human-in-the-loop approval:** Require a reviewer decision before an invoice is marked as reconciled.
- **Audit trail:** Record invoice creation, corrections, validation results, and approval decisions.
- **Finance dashboard:** Manage invoices, purchase orders, payments, and reconciliation statuses.

## Technology Stack

| Layer | Technologies |
| --- | --- |
| Frontend | React.js, Vite |
| Backend | Java 21, Spring Boot, JDBC |
| AI service | Python, FastAPI |
| AI orchestration | LangGraph |
| Large language model | Google Gemini |
| Database | PostgreSQL, H2 (local demo) |
| Communication | REST APIs, JSON |
| Containerization | Docker, Docker Compose |

## System Architecture

```mermaid
flowchart TD
    U[Finance Reviewer] --> R[React Dashboard]
    R -->|REST API| S[Spring Boot Backend]
    S <-->|Financial records and audit events| DB[(PostgreSQL)]
    S -->|PDF or validation context| P[FastAPI AI Service]
    P -->|Document extraction| L[Gemini LLM]
    P --> G[LangGraph Validation Workflow]
    G --> V[GST Validation]
    V --> O[Purchase Order Matching]
    O --> D[Duplicate Detection]
    D --> M[Payment Verification]
    M --> C{All checks passed?}
    C -->|Yes| H[Pending Human Approval]
    C -->|No| F[Flag Discrepancies]
    H --> S
    F --> S
    S -->|Persist reconciliation report| DB
```

### Design Decisions

- **Separation of concerns:** Spring Boot manages financial records, REST APIs, transactions, and approval state. FastAPI independently handles document extraction and AI workflows.
- **Deterministic financial validation:** The LLM extracts information rather than calculating or approving financial transactions. Decimal arithmetic and trusted database records verify the extracted data.
- **Human control:** All invoices require reviewer approval. The backend reruns validation under a database row lock before approval to prevent concurrent reconciliation inconsistencies.
- **Traceability:** Structured check results and audit events provide evidence for reconciliation decisions.
- **Failure handling:** Missing or invalid extraction results do not trigger automatic approval. Reviewers can manually correct invoice fields and rerun checks.

## Getting Started

### Prerequisites

- Docker Desktop with Docker Compose V2, or the local development tools listed below
- A Gemini API key (optional; the bundled demo does not require one)

### Option 1: Docker Compose

From the repository root:

```bash
cp .env.example .env
docker compose up --build
```

Open [http://localhost:3000](http://localhost:3000).

The application starts with synthetic financial reference data and a deterministic demo PDF parser.

#### Enable Gemini Extraction

Update the `.env` file:

```env
AI_PROVIDER=gemini
GEMINI_API_KEY=your_api_key
GEMINI_MODEL=gemini-2.5-flash
```

Choose a Gemini model available to your account that supports PDF input and JSON output. Restart the services:

```bash
docker compose up -d --build
```

Never commit your API key. Gemini mode sends invoice PDFs to the external provider; use only authorized documents.

### Option 2: Run Locally Without Docker

Install JDK 21, Maven 3.9+, Python 3.11/3.12, and Node.js 20.19+ or 22+.

**Terminal 1 — AI service**

```bash
cd ai
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
AI_PROVIDER=demo uvicorn main:app --host 127.0.0.1 --port 8000
```

**Terminal 2 — Spring Boot backend (H2 demo profile)**

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=demo -Dspring-boot.run.arguments=--server.address=127.0.0.1
```

To use PostgreSQL instead, configure `DB_URL`, `DB_USER`, and `DB_PASSWORD` and start without the demo profile.

**Terminal 3 — React frontend**

```bash
cd frontend
npm ci
npm run dev -- --host 127.0.0.1
```

Open [http://localhost:5173](http://localhost:5173).

## Demo Scenarios

The `samples/` directory contains five synthetic PDF invoices.

| Sample | Expected Outcome on a Fresh Database |
| --- | --- |
| `01-clean-invoice.pdf` | All checks pass; pending approval |
| `02-gst-mismatch.pdf` | GST and invoice amount discrepancies |
| `03-partial-payment.pdf` | Payment mismatch |
| `04-po-mismatch.pdf` | Purchase order mismatch |
| `05-missing-po.pdf` | Missing purchase order |
| Upload the clean invoice twice | Duplicate invoice detected |

For a quick demonstration, upload the clean invoice, review its extracted fields and reconciliation report, enter a reviewer note, and approve it. Upload the other samples to demonstrate exception handling.

## API Endpoints

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | `/api/health` | AI service status |
| POST | `/api/invoices/upload` | Extract and validate PDF invoice |
| POST | `/api/invoices` | Create invoice manually |
| GET | `/api/invoices` | List invoices |
| GET | `/api/invoices/{id}` | Retrieve invoice details and audit history |
| PUT | `/api/invoices/{id}` | Correct invoice fields and reevaluate |
| POST | `/api/invoices/{id}/recheck` | Rerun reconciliation checks |
| POST | `/api/invoices/{id}/approve` | Revalidate and approve invoice |
| POST | `/api/invoices/{id}/reject` | Reject invoice |
| GET / POST | `/api/purchase-orders` | List or create purchase order references |
| GET / POST | `/api/payments` | List or create payment references |

Approval and rejection require a reviewer note:

```json
{
  "note": "Reviewed against the original invoice and purchase order."
}
```

## Project Structure

```text
FinReconAI/
├── frontend/          # React dashboard and invoice review
├── backend/           # Spring Boot REST APIs and transactions
├── ai/                # FastAPI, Gemini extraction, LangGraph
│   └── tests/         # Python validation and extraction tests
├── samples/           # Synthetic PDF invoices
├── scripts/           # Sample generation and API smoke tests
├── compose.yaml       # Container orchestration
├── .env.example       # Environment configuration template
├── TESTING.md         # Verification results and limitations
└── README.md
```

## Testing

| Verification | Result |
| --- | --- |
| Python unit tests | 7 passed |
| Spring Boot service tests | 2 passed |
| Maven package | Successful |
| React production build | Successful |
| End-to-end HTTP integration smoke test (H2 + FastAPI/LangGraph) | Passed |

Run the automated checks:

```bash
cd ai
python -m unittest discover -s tests -v
cd ../backend
mvn test
cd ../frontend
npm run build
```

With a fresh running Docker Compose instance, run the integration smoke test from the repository root:

```bash
python scripts/smoke_test.py http://localhost:3000
```

For non-Docker operation, use `http://localhost:8080` instead. The smoke test creates and changes demo financial records; run it only against synthetic data.

Live Gemini extraction, PostgreSQL/Docker Compose execution, and interactive browser end-to-end testing remain unverified. See [TESTING.md](TESTING.md) for details.

## Future Enhancements

- Spring Security-based authentication and role-based authorization
- ERP and accounting system integrations
- Line-item reconciliation and more comprehensive GST rules
- OCR fallback for scanned documents in demo mode
- Multi-tenant support and asynchronous invoice processing
- Centralized monitoring and production-grade audit retention

## Project Scope

FinRecon AI is a local portfolio MVP using synthetic financial data. It implements simplified GST arithmetic checks, not statutory tax compliance or real payment processing. Production deployment requires authentication, authorization, secure document handling, and additional financial and security validation.
