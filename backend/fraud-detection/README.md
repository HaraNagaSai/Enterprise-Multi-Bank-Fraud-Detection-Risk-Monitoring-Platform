# Enterprise Multi-Bank Fraud Detection & Risk Monitoring Platform

A production-grade fraud detection platform with ML-powered risk scoring, multi-tenant isolation, full RBAC/MFA security, and two bounded Agentic AI components.

---

## Quick Start

```bash
# 1. Copy and fill in secrets
cp backend/fraud-detection/.env.example backend/fraud-detection/.env

# 2. Start PostgreSQL
docker run -d --name fraud-db \
  -e POSTGRES_DB=fraud_detection \
  -e POSTGRES_USER=fraud_app \
  -e POSTGRES_PASSWORD=your_secret \
  -p 5432:5432 postgres:15

# 3. Train and start the ML service
cd ml-service
pip install -r requirements.txt
python training/train_model.py          # one-time: trains the XGBoost model
uvicorn app.main:app --port 8000

# 4. Start the backend
cd backend/fraud-detection
mvn spring-boot:run

# 5. Start the frontend
cd frontend/bank
npm install
npm run dev
# Open http://localhost:5173
```

---

## Architecture

```
External Transaction
        ↓
  Spring Boot API  (JWT · RBAC · MFA · Multi-tenant)
        ↓
  ML Prediction    (XGBoost · FastAPI)
        ↓
  Rule Engine      (context adjustment · balance rules)
        ↓
  Fraud Decision   (APPROVE · REVIEW · BLOCK)
        ↓  saves FraudCase + Alert synchronously
        ↓  fires @Async agent tasks if AGENT_ENABLED=true
        ↓
  ┌─────────────────────┐      ┌──────────────────────────┐
  │ Risk Assessment      │      │ Alert Prioritization      │
  │ Agent               │      │ Agent                     │
  │ (per suspicious tx) │      │ (per new alert)           │
  └──────────┬──────────┘      └────────────┬─────────────┘
             ↓                               ↓
     agent_assessments              alert_prioritization_results
             ↓                               ↓
     TransactionDetails UI          AlertList · AI Priority Queue
```

The ML + Rule Engine pipeline is the **authoritative safety-critical core**. Agents are async decision-support only — they never modify transaction state and fail safely without affecting fraud detection.

---

## Agentic AI

### Agent 1 — Risk Assessment Agent

**Purpose:** After the rule engine marks a transaction as REVIEW or BLOCK, this agent gathers contextual evidence from 7 bounded tools and produces a structured, explainable risk assessment.

**Tools used (all enforce bankId isolation):**
- `TransactionContextTool` — full transaction context
- `CustomerRiskContextTool` — customer profile and status
- `BeneficiaryContextTool` — beneficiary trust score and history
- `DeviceRiskTool` — device familiarity and related alerts
- `AlertHistoryTool` — previous alerts for this customer (90 days)
- `FraudCaseHistoryTool` — confirmed fraud history
- `TransactionHistoryTool` — transaction patterns (30 days)

**Output (stored in `agent_assessments`):**
```json
{
  "riskLevel": "HIGH",
  "recommendedAction": "BLOCK",
  "confidence": 0.91,
  "reasonCodes": ["NEW_BENEFICIARY", "NEW_DEVICE", "HIGH_VALUE_TRANSACTION"],
  "explanation": "Transaction combines new beneficiary, unrecognised device, and high value outside normal hours.",
  "evidence": ["new device", "new beneficiary", "amount=95000"],
  "requiresHumanReview": true
}
```

**Frontend:** AI Risk Assessment card in `TransactionDetails` page.

---

### Agent 2 — Alert Prioritization Agent

**Purpose:** After a new fraud alert is created, this agent evaluates multiple signals and assigns an explainable priority so analysts work the most critical cases first.

**Signals evaluated:**
- Fraud risk score and ML probability
- Transaction amount and account type
- Alert severity and age
- Open alert count for same customer
- Confirmed fraud case history
- New device / new beneficiary / unusual location / unusual hour

**Output (stored in `alert_prioritization_results`):**
```json
{
  "priority": "CRITICAL",
  "priorityScore": 94,
  "recommendedQueue": "IMMEDIATE_REVIEW",
  "reasonCodes": ["HIGH_RISK_SCORE", "REPEATED_ALERTS", "NEW_DEVICE"],
  "explanation": "Multiple high-risk indicators combined with prior alert history require immediate attention."
}
```

**Frontend:** AI Priority Queue tab in `AlertList` page.

---

### Enabling Agents

Add to `backend/fraud-detection/.env`:

```env
AGENT_ENABLED=true
LLM_PROVIDER=local
LLM_BASE_URL=http://localhost:11434
LLM_MODEL_NAME=llama3.2
LLM_TIMEOUT_MS=30000
```

**Install Ollama (local LLM, no GPU required for small models):**
```bash
# https://ollama.com/download
ollama pull llama3.2
ollama serve
```

Leave `AGENT_ENABLED=false` (the default) to run the full platform without any LLM. The `StubLLMProvider` is used automatically — it returns deterministic valid responses and makes zero HTTP calls. Safe for development and all tests.

---

### LLM Providers

| Value | Description |
|-------|-------------|
| `stub` | Hardcoded valid JSON — no HTTP calls. Default. Used in all tests. |
| `local` | Calls an Ollama-compatible endpoint at `LLM_BASE_URL`. |

The `LLMProvider` interface makes it trivial to add OpenAI, Anthropic, or any other provider later without changing agent logic.

---

### Failure Safety

If the LLM times out, returns invalid JSON, or is unreachable:
- The agent saves a record with `executionStatus = LLM_FAILURE` or `INVALID_OUTPUT`
- Fraud detection continues **completely unchanged**
- No transaction is blocked or unblocked by agent failure
- The frontend shows a tasteful "assessment unavailable" state

The agent thread pool uses `DiscardPolicy` — under high load, excess agent tasks are silently dropped rather than blocking the main transaction path.

---

## New API Endpoints

All require JWT Bearer token. Tenant isolation enforced server-side.

| Method | Path | Roles | Description |
|--------|------|-------|-------------|
| `POST` | `/api/agent/risk-assessment/{transactionId}` | FRAUD_ANALYST+ | Trigger risk assessment |
| `GET` | `/api/agent/risk-assessment/{transactionId}` | FRAUD_ANALYST+ / AUDITOR | Fetch latest assessment |
| `POST` | `/api/agent/alerts/{alertId}/prioritize` | FRAUD_ANALYST+ | Trigger prioritization |
| `GET` | `/api/agent/alerts/prioritized` | FRAUD_ANALYST+ / AUDITOR | Fetch sorted priority queue |

---

## New Database Tables

Created by Flyway migration `V2__agent_tables.sql`:

**`agent_assessments`** — one row per risk assessment execution per transaction  
**`alert_prioritization_results`** — one row per prioritization execution per alert

Both tables store: agent type, LLM provider, model name, prompt version, structured result fields, execution status, bank ID, and timestamp. No sensitive personal data is stored.

---

## Security

- **Tenant isolation:** Every agent tool derives `bankId` from the server-side `SecurityContext` — never from user input
- **Prompt injection protection:** `PromptBuilder` detects and redacts injection patterns in transaction data before building prompts
- **Output validation:** `AgentOutputValidator` rejects any LLM response that doesn't conform to the strict schema — malformed output is stored as `INVALID_OUTPUT`, never silently accepted
- **No secrets in logs:** Tool outputs strip passwords, tokens, and credentials before building prompts
- **RBAC:** All agent endpoints enforce the existing role hierarchy via `SecurityConfig`

---

## Running Tests

```bash
# Backend — all tests including agent unit tests
cd backend/fraud-detection
mvn test

# Frontend — TypeScript compilation check
cd frontend/bank
npm run build
```

All agent tests use `StubLLMProvider`. No real LLM or network connection is required to run the test suite.

---

## Environment Variables Reference

| Variable | Default | Description |
|----------|---------|-------------|
| `AGENT_ENABLED` | `false` | Master switch for both agents |
| `LLM_PROVIDER` | `stub` | `stub` or `local` (Ollama) |
| `LLM_MODEL_NAME` | `llama3.2` | Model passed to Ollama |
| `LLM_BASE_URL` | `http://localhost:11434` | Ollama base URL |
| `LLM_API_KEY` | *(empty)* | Optional API key for hosted providers |
| `LLM_TIMEOUT_MS` | `30000` | LLM call timeout in milliseconds |
| `AGENT_THREAD_POOL_SIZE` | `4` | Agent async thread pool size |
| `AGENT_QUEUE_CAPACITY` | `100` | Max queued agent tasks before discard |
