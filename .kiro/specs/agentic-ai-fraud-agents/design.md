# Design Document

## Overview

Two bounded Agentic AI components are added to the existing Enterprise Multi-Bank Fraud Detection and Risk Monitoring Platform as an optional async enhancement layer. The deterministic fraud pipeline (ML prediction, rule engine, fraud decision) remains unchanged and authoritative. The agents plug in after the pipeline completes via Spring @Async, collect evidence from the existing data model through controlled tools, call an optional LLM, validate the output, persist the result, and surface it through new REST endpoints and frontend panels.

## Architecture

The overall flow after adding the agents:

Transaction -> ML Prediction (XGBoost / MlServiceClient) -> RuleEngineService -> FraudDetectionService.analyze() -> [synchronous] saves decision, creates FraudCase and Alert, returns response to caller. After save, if agent.enabled=true and decision is REVIEW or BLOCK, @Async call to RiskAssessmentAgentService.assessAsync(). In parallel, AlertService.createAlert() saves alert, then @Async call to AlertPrioritizationAgentService.prioritizeAsync().

The async agent tasks run on a dedicated ThreadPoolTaskExecutor named agentTaskExecutor. If the thread pool queue is full, tasks are silently discarded (DiscardPolicy) to protect the main path. The main transaction response is returned before any agent work begins.

New backend package: com.bank.frauddetection.agent with sub-packages config, llm, tools, service, prompt, validation, entity, repository, dto, controller, and enums.

## Components and Interfaces

### LLMProvider Interface

Located at agent/llm/LLMProvider.java. Methods: String complete(String systemPrompt, String userPrompt), String providerName(), String modelName(). This is the only abstraction boundary between agent business logic and the language model.

StubLLMProvider: returns hardcoded valid JSON for both agent types. Selects response based on system prompt content. No HTTP calls. Thread-safe singleton. Used when agent.llm.provider=stub (the default) or when agent.enabled=false.

LocalLLMProvider: POSTs to {agent.llm.base-url}/api/generate with body {model, prompt, stream:false}. Timeout from agent.llm.timeout-ms (default 30000ms). Extracts the .response field from the Ollama JSON reply. Strips markdown code fences before returning.

LLMProviderFactory: @Configuration bean factory that reads agent.llm.provider and instantiates the correct implementation.

### Agent Tools

All tools implement AgentTool interface with execute(ToolContext ctx) returning ToolResult.

ToolContext record: Long bankId, Long branchId, Long transactionId, String actorUsername. Created from authenticated Spring Security context — bankId is NEVER accepted from user input.

ToolResult record: String toolName, boolean success, Map data. Static factories: unknown(toolName), failure(toolName, reason).

Tool implementations (all in agent/tools/):
- TransactionContextTool: fetches full transaction fields, validates bankId equals transaction.bank.id
- CustomerRiskContextTool: fetches customer profile by customerId filtered by bankId
- BeneficiaryContextTool: fetches beneficiary trust for destinationAccount within bank
- DeviceRiskTool: counts transactions with same deviceId in bank (last 30 days) and related alerts
- AlertHistoryTool: counts alerts for same customerId in bank (last 90 days), returns total/open/critical counts
- FraudCaseHistoryTool: counts CONFIRMED_FRAUD cases for same customerId in bank
- TransactionHistoryTool: aggregate statistics (count, total, average) for same customerId in bank (last 30 days)

All tools: catch all exceptions and return ToolResult.failure(), log WARN on failure, enforce bankId on every query, strip secrets from output.

### Agent Services

RiskAssessmentAgentService: orchestrates Agent 1. assessAsync is @Async on agentTaskExecutor. Execution cycle: load transaction + verify bankId, collect 7 ToolResults, build prompts via PromptBuilder, call llmProvider.complete(), validate via AgentOutputValidator, persist to agent_assessments, audit log. On any failure: persist with failure status, audit log failure, never propagate exception. triggerManual: validates RBAC and bankId, calls assessAsync, returns TriggerAgentResponse, logs AGENT_ASSESSMENT_REQUESTED.

AlertPrioritizationAgentService: orchestrates Agent 2. prioritizeAsync is @Async on agentTaskExecutor. Collects alert signals: riskScore, amount, severity, open alert count for customer, confirmed fraud case count, device and beneficiary flags, hour, alert age. Builds prompts, calls LLM, validates, persists to alert_prioritization_results, audit logs. triggerManual for on-demand re-prioritization.

### Prompt Components

RiskAssessmentPrompts.java: static systemPrompt(version) returning the v1 system prompt. Includes role definition, JSON-only output requirement, full schema specification, explicit prohibitions (no fabrication, no cross-tenant, no financial actions, no secrets), UNKNOWN instruction, human escalation rule, and prompt injection warning.

AlertPrioritizationPrompts.java: same structure for Agent 2 with priority/priorityScore/recommendedQueue schema.

PromptBuilder.java: builds user prompt from ToolResult collection. Each tool result is wrapped in XML tool tags. Detects prompt injection patterns in data fields (ignore previous instructions, system:, you are now) and replaces them with [REDACTED_INJECTION_ATTEMPT]. Logs WARN on detection.

### Output Validation

AgentOutputValidator.java: validateRiskAssessment(rawJson) and validatePrioritization(rawJson). Both strip markdown fences, parse with Jackson, validate required fields, validate enum membership, validate confidence range 0.0-1.0 and priorityScore range 0-100. Throw InvalidAgentOutputException on any failure.

### Agent Controller

AgentController at /api/agent. Endpoints: POST /risk-assessment/{transactionId} (202), GET /risk-assessment/{transactionId} (200/404), POST /alerts/{alertId}/prioritize (202), GET /alerts/prioritized (200). All require JWT. RBAC enforced via SecurityConfig.

### Frontend Components

AiRiskAssessmentPanel.tsx: shows risk assessment result card integrated into TransactionDetails page. Handles all executionStatus states. Request button polls via agentService for up to 60 seconds.

AlertPriorityQueue.tsx: shows prioritized alert list integrated into AlertList page. Auto-refreshes every 30 seconds. Re-prioritize action for FRAUD_ANALYST+.

agentService.ts: new frontend service using the existing Axios api instance.

## Data Models

### agent_assessments table

Columns: id BIGSERIAL PK, bank_id BIGINT FK banks, transaction_id BIGINT NOT NULL FK bank_transactions, agent_type VARCHAR(40) NOT NULL, llm_provider VARCHAR(80), model_name VARCHAR(120), prompt_version VARCHAR(20), risk_level VARCHAR(30) NOT NULL, recommended_action VARCHAR(30) NOT NULL, confidence NUMERIC(5,4), reason_codes TEXT NOT NULL (comma-delimited), explanation TEXT NOT NULL, evidence TEXT, requires_human_review BOOLEAN NOT NULL DEFAULT TRUE, execution_status VARCHAR(40) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now(). Indexes on transaction_id and bank_id.

### alert_prioritization_results table

Columns: id BIGSERIAL PK, bank_id BIGINT FK banks, alert_id BIGINT NOT NULL FK fraud_alerts, agent_type VARCHAR(40) NOT NULL, llm_provider VARCHAR(80), model_name VARCHAR(120), prompt_version VARCHAR(20), priority VARCHAR(30) NOT NULL, priority_score INT NOT NULL, recommended_queue VARCHAR(40) NOT NULL, reason_codes TEXT NOT NULL (comma-delimited), explanation TEXT NOT NULL, execution_status VARCHAR(40) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now(). Indexes on alert_id and bank_id.

### New AuditEventType values

AGENT_ASSESSMENT_REQUESTED, AGENT_ASSESSMENT_COMPLETED, AGENT_ASSESSMENT_FAILED, AGENT_PRIORITIZATION_COMPLETED, AGENT_PRIORITIZATION_FAILED added to the existing enum.

### New agent enums

AgentType (RISK_ASSESSMENT, ALERT_PRIORITIZATION), AgentExecutionStatus (COMPLETED, AGENT_UNAVAILABLE, AGENT_DISABLED, LLM_FAILURE, INVALID_OUTPUT), AgentRecommendedAction (APPROVE, REVIEW, BLOCK), AlertPriority (CRITICAL, HIGH, MEDIUM, LOW), RecommendedQueue (IMMEDIATE_REVIEW, STANDARD_REVIEW, DEFERRED_REVIEW).

### New application.properties keys

agent.enabled defaults to false. agent.llm.provider defaults to stub. agent.llm.model-name defaults to llama3.2. agent.llm.base-url defaults to http://localhost:11434. agent.llm.api-key defaults to empty. agent.llm.timeout-ms defaults to 30000. agent.thread-pool.size defaults to 4. agent.thread-pool.queue-capacity defaults to 100. agent.prompt.risk-assessment-version=v1. agent.prompt.alert-prioritization-version=v1.

## Correctness Properties

Property 1: Tenant isolation. No tool can return data for a bankId different from the ToolContext.bankId. Enforced in each tool by comparing bankId before any repository access.

**Validates: Requirements 3.2, 3.3, 3.4, 8.2**

Property 2: No state mutation by agents. RiskAssessmentAgentService and AlertPrioritizationAgentService only read existing data and write to agent_assessments and alert_prioritization_results. They never modify Transaction, FraudCase, or Alert entities.

**Validates: Requirements 5.6, 1.1, 1.3**

Property 3: Failure containment. All agent execution is inside a try-catch that persists a failure record and logs but never re-throws to the @Async thread boundary. The main transaction path is never blocked.

**Validates: Requirements 5.7, 7.6, 1.2, 10.3**

Property 4: LLM output integrity. AgentOutputValidator rejects any output that does not conform to the strict schema. Only COMPLETED records have valid structured agent data. Invalid output is stored as INVALID_OUTPUT status.

**Validates: Requirements 5.9, 9.1**

Property 5: Prompt injection resistance. PromptBuilder detects and redacts known injection patterns before assembling the user prompt. Transaction data is wrapped in XML delimiters so embedded instructions cannot escape the data context.

**Validates: Requirements 5.10, 9.6**

Property 6: Idempotency. Multiple calls to assessAsync for the same transactionId create multiple timestamped records. The GET endpoint returns the latest via findTopByTransactionIdOrderByCreatedAtDesc.

**Validates: Requirements 6.1, 7.5**

## Error Handling

LLM unavailable: LocalLLMProvider catches RestClientException, AgentService catches the exception and sets executionStatus=LLM_FAILURE. Persists record. Logs WARN. Never propagates.

LLM timeout: HttpClient read timeout from agent.llm.timeout-ms. Same handling as LLM unavailable.

Invalid LLM JSON: AgentOutputValidator throws InvalidAgentOutputException. AgentService catches it, sets executionStatus=INVALID_OUTPUT. Same outcome as above.

Agent disabled: checked before any tool calls or LLM calls. Immediately persists with executionStatus=AGENT_DISABLED. No LLM call made.

Thread pool full: DiscardPolicy silently drops the task. The main transaction/alert path is unaffected. A WARN log is emitted by the custom RejectedExecutionHandler wrapping the discard.

Cross-tenant access: caught by each tool's bankId validation and by service-level verify before calling tools. Throws BusinessException, which is caught by the agent service and logged as AGENT_ASSESSMENT_FAILED or AGENT_PRIORITIZATION_FAILED.

## Testing Strategy

Unit tests use JUnit 5 and Mockito. LLMProvider is mocked or replaced with StubLLMProvider. No real LLM calls in tests.

Test classes: RiskAssessmentAgentServiceTest (8 scenarios), AlertPrioritizationAgentServiceTest (8 scenarios), ToolBankIdIsolationTest (one test per tool), AgentOutputValidatorTest (7 scenarios).

Tests verify: correct executionStatus saved for each scenario, audit events published, no exceptions propagated, cross-tenant access rejected, prompt injection detected and logged.

Regression: run mvn test to verify all existing tests still pass. Run npm run build to verify TypeScript compiles without errors.