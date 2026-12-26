# Verification

The following checks were run on the delivered implementation:

- Python unit tests: 7 passed (reconciliation rules, split settled payments, duplicate, partial/overpayments, bundled PDF extraction).
- Java Spring Boot service integration tests: 2 passed using H2 and a deterministic AI-service test stub.
- Maven Java 21 package: successful.
- React/Vite production build: successful.
- Full HTTP integration smoke test using the real Spring Boot backend, real FastAPI/LangGraph service, H2 database and all five PDF samples: passed. It exercised PDF extraction, successful matching, tax discrepancies, missing and mismatched purchase orders, partial payments, duplicate detection, approval blocking, approval and rejection, audit history, finalized invoice immutability, reference record creation, manual entry and correction.
- PostgreSQL/Docker Compose and live Gemini extraction are configured but not run in this environment (Docker/PostgreSQL and an API key were not available).
- Browser end-to-end checks could not execute because the installed Chromium launcher was missing its actual browser executable and the browser download was unavailable. The frontend production build passed; interactive browser testing is still recommended locally.

See README.md for setup and test commands. All data and documents are synthetic. This is a local portfolio MVP.
