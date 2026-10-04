# Requirements Document

## Overview

This feature adds two bounded Agentic AI components to the existing Enterprise Multi-Bank Fraud Detection and Risk Monitoring Platform. The existing deterministic fraud pipeline (transaction ingest, ML prediction, rule engine, fraud decision) continues to operate independently and remains the authoritative safety-critical core. The agents provide higher-level contextual reasoning and analyst prioritization on top of that pipeline without replacing it.

Agent 1 - Risk Assessment Agent: analyzes suspicious transactions after the rule engine produces a REVIEW or BLOCK decision. It collects evidence through bounded tenant-isolated tools, reasons using an optional LLM, and returns a structured recommendation that the backend validates before storing.

Agent 2 - Alert Prioritization Agent: evaluates new fraud alerts and assigns explainable priority scores so analysts investigate critical cases first. It considers multiple evidence signals and produces a structured, auditable prioritization result.

Both agents are decision-support systems. They never directly modify transaction state, never bypass JWT authentication or RBAC, never access cross-tenant data, and fail safely without disrupting core fraud detection.


## Introduction

This feature enhances the Enterprise Multi-Bank Fraud Detection and Risk Monitoring Platform by adding two Agentic AI components. The platform already implements a complete fraud pipeline: transaction ingestion, XGBoost ML prediction, rule engine context adjustment, and deterministic fraud decisions. This feature adds Risk Assessment Agent and Alert Prioritization Agent as optional asynchronous enhancement layers that provide reasoning and analyst prioritization support. The agents are bounded: they use controlled tools, produce structured outputs that are validated before storage, and fail safely without affecting core fraud detection.

## Requirements

### 1. Core Constraint - Existing Platform Preserved

- REQ-1.1: The existing fraud detection pipeline (transaction, ML, rules, decision) MUST continue to function correctly and independently of the agent layer.
- REQ-1.2: If the agent layer is disabled or unavailable, all fraud detection, alert creation, case management, JWT auth, RBAC, MFA, and audit logging MUST work exactly as before.
- REQ-1.3: Agents MUST NOT replace, override, or bypass the RuleEngineService or FraudDetectionService decision logic.
- REQ-1.4: All existing tests MUST continue to pass after implementing this feature.

### 2. Agent Configuration

- REQ-2.1: Agent behavior MUST be controlled by environment variables: AGENT_ENABLED (default false), LLM_PROVIDER (stub or local), LLM_MODEL_NAME, LLM_BASE_URL, LLM_API_KEY, LLM_TIMEOUT_MS, AGENT_THREAD_POOL_SIZE, AGENT_QUEUE_CAPACITY.
- REQ-2.2: When AGENT_ENABLED=false, the system MUST skip all agent processing and mark results as AGENT_DISABLED.
- REQ-2.3: The application MUST start and operate normally without any LLM configured.
- REQ-2.4: The LLMProvider abstraction MUST allow swapping providers without changing agent business logic.
- REQ-2.5: A StubLLMProvider MUST be provided that returns deterministic structured responses without any HTTP calls. Used as the default for tests.
- REQ-2.6: A LocalLLMProvider MUST call a configurable HTTP endpoint (Ollama-compatible) with a structured prompt and parse the JSON response.
- REQ-2.7: No LLM API keys MUST be committed to source code or version control.

### 3. Security - Tenant Isolation

- REQ-3.1: Every agent endpoint MUST require a valid JWT token.
- REQ-3.2: Agent tools MUST derive the acting tenant bankId from the authenticated security context, never from a user-supplied parameter.
- REQ-3.3: Agent tools MUST enforce the same bankId and branchId access checks as the existing service layer.
- REQ-3.4: An agent MUST NEVER access transactions, alerts, cases, or customer data belonging to a different bank.
- REQ-3.5: Cross-tenant access attempts on agent endpoints MUST return HTTP 403 and be audit-logged.

### 4. Security - RBAC

- REQ-4.1: POST /api/agent/risk-assessment/{transactionId} MUST require role FRAUD_ANALYST, RISK_OFFICER, BANK_ADMIN, SUPER_ADMIN, or PLATFORM_ADMIN.
- REQ-4.2: GET /api/agent/risk-assessment/{transactionId} MUST require the roles from REQ-4.1 plus AUDITOR.
- REQ-4.3: POST /api/agent/alerts/{alertId}/prioritize MUST require role FRAUD_ANALYST, RISK_OFFICER, BANK_ADMIN, SUPER_ADMIN, or PLATFORM_ADMIN.
- REQ-4.4: GET /api/agent/alerts/prioritized MUST require the roles from REQ-4.3 plus AUDITOR.
- REQ-4.5: Agents MUST NOT be granted elevated privileges beyond the authenticated user's roles.

### 5. Risk Assessment Agent

- REQ-5.1: The Risk Assessment Agent MUST be triggered after FraudDetectionService.analyze() completes for transactions with decision REVIEW or BLOCK.
- REQ-5.2: The agent MUST operate asynchronously and MUST NOT block the synchronous transaction creation response.
- REQ-5.3: The agent MUST collect evidence using bounded tools: TransactionContextTool, CustomerRiskContextTool, BeneficiaryContextTool, DeviceRiskTool, AlertHistoryTool, FraudCaseHistoryTool, TransactionHistoryTool.
- REQ-5.4: The agent MUST follow the Goal, Observe, Retrieve, Reason, Evaluate, Produce, Validate cycle.
- REQ-5.5: The agent MUST produce a structured response with validated fields: riskLevel, recommendedAction, confidence (0.0-1.0), reasonCodes (non-empty list), explanation (specific non-generic string), evidence list, requiresHumanReview boolean, executionStatus.
- REQ-5.6: The agent MUST NOT directly modify any transaction, case, or alert.
- REQ-5.7: If the LLM returns invalid JSON, times out, or is unavailable, the agent MUST return executionStatus LLM_FAILURE or AGENT_UNAVAILABLE and MUST NOT crash transaction processing.
- REQ-5.8: The agent system prompt MUST explicitly prohibit the model from fabricating evidence, inventing customer data, accessing other tenants, revealing secrets, bypassing authorization, making financial transfers, or modifying amounts. It must instruct JSON-only output and human escalation for uncertain high-impact cases.
- REQ-5.9: The agent MUST validate LLM output conforms to the expected schema before storing. Malformed output MUST be rejected and logged.
- REQ-5.10: The agent MUST detect and log prompt injection attempts embedded in transaction data as security events.

### 6. Risk Assessment Agent - Data and Persistence

- REQ-6.1: Every agent execution MUST be persisted to an agent_assessments table with: id, bank_id, transaction_id, agent_type, llm_provider, model_name, prompt_version, risk_level, recommended_action, confidence, reason_codes, explanation, evidence, requires_human_review, execution_status, created_at.
- REQ-6.2: The agent_assessments table MUST be created via a Flyway migration (V2__agent_tables.sql).
- REQ-6.3: Agent execution MUST be recorded in the existing audit log via AuditService.log().
- REQ-6.4: Sensitive personal information (passwords, secrets) MUST NOT be stored in agent logs.

### 7. Alert Prioritization Agent

- REQ-7.1: The Alert Prioritization Agent MUST be triggered asynchronously when AlertService.createAlert() creates a new fraud alert.
- REQ-7.2: The agent MUST evaluate: fraud risk score, ML probability, transaction amount, alert severity, count of related open alerts for same customer, previous confirmed fraud cases, new device and new beneficiary flags, unusual location, transaction hour, and alert age.
- REQ-7.3: The agent MUST produce a structured result with: priority (CRITICAL, HIGH, MEDIUM, LOW), priorityScore (0-100), recommendedQueue (IMMEDIATE_REVIEW, STANDARD_REVIEW, DEFERRED_REVIEW), reasonCodes, explanation, executionStatus.
- REQ-7.4: Priority determination MUST consider multiple evidence signals, not merely map riskScore thresholds.
- REQ-7.5: Priority results MUST be persisted to alert_prioritization_results table.
- REQ-7.6: If the agent fails, the alert MUST still exist with its original severity. No alert is lost due to agent failure.
- REQ-7.7: GET /api/agent/alerts/prioritized MUST return alerts sorted by priorityScore descending, falling back to severity score when agent result is unavailable.

### 8. Agent Tools Contract

- REQ-8.1: Each tool MUST validate its input before querying the database.
- REQ-8.2: Each tool MUST enforce the calling tenant bankId in every repository query.
- REQ-8.3: Each tool MUST handle missing data gracefully, returning structured UNKNOWN fields rather than throwing exceptions.
- REQ-8.4: Each tool MUST log failures with sufficient detail for debugging.
- REQ-8.5: Tools MUST NEVER execute arbitrary SQL or accept raw SQL from the agent.
- REQ-8.6: Tools MUST NEVER expose secrets, credentials, passwords, or JWT tokens in their output.

### 9. LLM Abstraction

- REQ-9.1: A LLMProvider interface MUST define complete(systemPrompt, userPrompt) returning String.
- REQ-9.2: StubLLMProvider MUST return a hardcoded valid JSON response for tests and disabled configurations.
- REQ-9.3: LocalLLMProvider MUST call an Ollama-compatible HTTP endpoint with configurable URL and model name.
- REQ-9.4: LLM calls MUST have configurable timeouts (default 30 seconds).
- REQ-9.5: LLM responses MUST be sanitized before JSON parsing (strip markdown code fences, trim whitespace).
- REQ-9.6: Prompt injection in transaction data MUST be detected and the data treated as untrusted input.

### 10. Asynchronous Processing

- REQ-10.1: Both agents MUST execute asynchronously using Spring @Async and a dedicated thread pool.
- REQ-10.2: The agent thread pool MUST be configurable via AGENT_THREAD_POOL_SIZE and AGENT_QUEUE_CAPACITY environment variables.
- REQ-10.3: If the agent queue is full, new agent tasks MUST be dropped with a warning log and MUST NOT block the main transaction path.
- REQ-10.4: Kafka MUST NOT be introduced solely for agent processing.

### 11. Frontend - Risk Assessment Display

- REQ-11.1: The TransactionDetails page MUST display an AI Risk Assessment panel when an agent_assessments record exists for the transaction.
- REQ-11.2: The panel MUST show: riskLevel badge, confidence percentage, recommendedAction badge, requiresHumanReview indicator, reasonCodes, explanation, and evidence list.
- REQ-11.3: When executionStatus is AGENT_UNAVAILABLE or AGENT_DISABLED, the panel MUST show a tasteful unavailable state.
- REQ-11.4: A Request AI Assessment button MUST be shown when no assessment exists yet (FRAUD_ANALYST role or above).
- REQ-11.5: The panel MUST follow the existing Tailwind CSS and custom component design. No new component libraries.

### 12. Frontend - Alert Priority Queue

- REQ-12.1: The AlertList page MUST include a Priority Queue section showing alerts sorted by priorityScore descending.
- REQ-12.2: Each prioritized alert MUST display: priority badge with colour, priorityScore, recommendedQueue, explanation, and top reason codes.
- REQ-12.3: Alerts without a prioritization result MUST appear at the bottom sorted by severity.
- REQ-12.4: A Re-prioritize action MUST be available per alert for FRAUD_ANALYST role and above.
- REQ-12.5: The priority queue view MUST auto-refresh every 30 seconds.

### 13. Testing

- REQ-13.1: Unit tests MUST cover the Risk Assessment Agent for: high-risk transaction, low-risk transaction, missing context, invalid LLM JSON, LLM timeout, cross-bank access attempt, unauthorized role, and prompt injection simulation.
- REQ-13.2: Unit tests MUST cover the Alert Prioritization Agent for: CRITICAL alert, HIGH alert, multiple related alerts, missing data, invalid LLM response, cross-tenant access, unauthorized user, and agent unavailable.
- REQ-13.3: Tests for agent tools MUST verify bankId isolation.
- REQ-13.4: All new tests MUST use StubLLMProvider with no real LLM calls.
- REQ-13.5: Existing tests MUST be verified to still pass.

### 14. API Design

- REQ-14.1: New agent endpoints MUST follow the existing controller, service, DTO pattern and CORS configuration.
- REQ-14.2: Agent endpoints MUST return typed DTO responses, never raw LLM strings.
- REQ-14.3: Error responses MUST use the existing GlobalExceptionHandler format.
- REQ-14.4: New endpoints MUST be added to SecurityConfig with correct role guards.

### 15. Audit and Observability

- REQ-15.1: Every agent execution MUST be recorded via AuditService.log() with new event types: AGENT_ASSESSMENT_REQUESTED, AGENT_ASSESSMENT_COMPLETED, AGENT_ASSESSMENT_FAILED, AGENT_PRIORITIZATION_COMPLETED, AGENT_PRIORITIZATION_FAILED.
- REQ-15.2: Agent audit logs MUST include: agent type, transaction or alert ID, bank ID, execution status, LLM provider, model version.
- REQ-15.3: Sensitive data MUST NOT appear in audit records.

## Glossary

- Agent: A software component that follows a Goal-Observe-Retrieve-Reason-Evaluate-Produce-Validate cycle and uses bounded tools to collect evidence before producing a structured recommendation.
- LLMProvider: An interface abstracting the language model provider. Implementations include StubLLMProvider (no-op for tests) and LocalLLMProvider (Ollama HTTP endpoint).
- ToolContext: A value object holding bankId, branchId, transactionId, and actorUsername derived from the authenticated security context.
- ToolResult: A structured wrapper for tool output that includes a success flag and a Map of data fields. Unknown fields are represented as the string "UNKNOWN".
- Tenant isolation: Ensuring that every data access is filtered by the authenticated user's bankId so no user can access another bank's data.
- AgentExecutionStatus: The outcome of an agent run: COMPLETED, AGENT_UNAVAILABLE, AGENT_DISABLED, LLM_FAILURE, or INVALID_OUTPUT.