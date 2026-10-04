# Enterprise Multi-Bank Fraud Detection Platform

A multi-tenant fraud monitoring platform built with React, Spring Boot, PostgreSQL, and FastAPI/XGBoost. PostgreSQL is the only supported database in development, tests, and production.

## Architecture

```text
React dashboard -> Spring Boot API -> FastAPI model
                         |
                    PostgreSQL
```

The backend owns authentication, tenant authorization, transaction persistence, business rules, final risk decisions, alerts, cases, notifications, and audit records. The ML service returns a fraud probability; it does not make the final banking decision.

## Security model

- JWT access tokens with signed token-purpose claims and server-side session validation
- Opaque, hashed, rotating refresh tokens
- One-time, short-lived MFA challenges and TOTP verification
- BCrypt passwords, password history, 24-hour temporary credentials, forced first-login password changes, and account lockout
- Role-based access plus bank and branch isolation in service and repository queries
- Strict production secrets, constrained CORS, JSON security errors, security headers, and no stack traces in API responses

## Local startup

1. Create PostgreSQL databases named `fraud_detection` and `fraud_detection_test`.
2. Copy each component's `.env.example` values into your process environment and replace every placeholder secret.
3. Start the ML service:

   ```powershell
   cd ml-service
   .\venv\Scripts\python.exe -m pip install -r requirements.txt
   $env:ML_API_KEY='replace-with-at-least-32-random-characters'
   .\venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8000
   ```

4. Start the backend (Flyway applies the PostgreSQL migration automatically):

   ```powershell
   cd backend\fraud-detection
   .\mvnw.cmd spring-boot:run
   ```

5. Start the frontend:

   ```powershell
   cd frontend\bank
   npm install
   npm run dev
   ```

## Verification

```powershell
# Frontend
cd frontend\bank
npm run lint
npm run build

# Backend unit tests
cd ..\..\backend\fraud-detection
.\mvnw.cmd clean verify

# PostgreSQL integration tests
$env:TEST_DB_PASSWORD='your-test-database-password'
$env:RUN_POSTGRES_INTEGRATION_TESTS='true'
.\mvnw.cmd clean verify

# ML
cd ..\..\ml-service
$env:ML_API_KEY='test-ml-api-key-that-is-at-least-32-chars'
.\venv\Scripts\python.exe -m unittest discover -s tests -v
.\venv\Scripts\python.exe training\validate_model_behavior.py
```

Component-specific operational notes are in `frontend/bank/README.md`, `backend/fraud-detection/README.md`, and `ml-service/README.md`.
