# Implementation Plan: Agentic AI Fraud Agents

## Overview

23 top-level tasks implementing two bounded Agentic AI components. Tasks are ordered from infrastructure through agent core to integration and tests.

## Tasks

- [ ] 1. Create Flyway migration V2__agent_tables.sql in src/main/resources/db/migration/. Table agent_assessments: id BIGSERIAL PK, bank_id BIGINT FK banks, transaction_id BIGINT NOT NULL FK bank_transactions, agent_type VARCHAR(40) NOT NULL, llm_provider VARCHAR(80), model_name VARCHAR(120), prompt_version VARCHAR(20), risk_level VARCHAR(30) NOT NULL, recommended_action VARCHAR(30) NOT NULL, confidence NUMERIC(5,4), reason_codes TEXT NOT NULL, explanation TEXT NOT NULL, evidence TEXT, requires_human_review BOOLEAN NOT NULL DEFAULT TRUE, execution_status VARCHAR(40) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now(). Indexes on transaction_id and bank_id. Table alert_prioritization_results: id BIGSERIAL PK, bank_id BIGINT FK banks, alert_id BIGINT NOT NULL FK fraud_alerts, agent_type VARCHAR(40) NOT NULL, llm_provider VARCHAR(80), model_name VARCHAR(120), prompt_version VARCHAR(20), priority VARCHAR(30) NOT NULL, priority_score INT NOT NULL, recommended_queue VARCHAR(40) NOT NULL, reason_codes TEXT NOT NULL, explanation TEXT NOT NULL, execution_status VARCHAR(40) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now(). Indexes on alert_id and bank_id.

- [ ] 2. Add new enums. Add AGENT_ASSESSMENT_REQUESTED, AGENT_ASSESSMENT_COMPLETED, AGENT_ASSESSMENT_FAILED, AGENT_PRIORITIZATION_COMPLETED, AGENT_PRIORITIZATION_FAILED to AuditEventType. Create agent/enums/AgentType, AgentExecutionStatus, AgentRecommendedAction, AlertPriority, RecommendedQueue with appropriate values.

- [ ] 3. Create LLM abstraction. LLMProvider interface with complete, providerName, modelName methods. StubLLMProvider returning hardcoded JSON with no HTTP calls. LocalLLMProvider POSTing to Ollama endpoint with configurable timeout and fence stripping. LLMProviderFactory @Configuration @Bean selecting implementation from agent.llm.provider property.

- [ ] 4. Configure agent infrastructure. Add agent.enabled, agent.llm.provider, agent.llm.model-name, agent.llm.base-url, agent.llm.api-key, agent.llm.timeout-ms, agent.thread-pool.size, agent.thread-pool.queue-capacity, and prompt version properties to application.properties with safe defaults via environment variables. Create AgentConfig @Configuration @EnableAsync with agentTaskExecutor bean using DiscardPolicy.

- [ ] 5. Create ToolContext record with bankId, branchId, transactionId, actorUsername and fromSecurity factory reading bankId from authenticated principal. Create ToolResult record with toolName, success, data Map and unknown/failure/success factories. Create AgentTool interface with execute(ToolContext) method.

- [ ] 6. Create seven agent tools: TransactionContextTool, CustomerRiskContextTool, BeneficiaryContextTool, DeviceRiskTool, AlertHistoryTool, FraudCaseHistoryTool, TransactionHistoryTool. All enforce bankId on every query, return ToolResult.failure on exception, log WARN, return UNKNOWN for missing data, strip secrets.

- [ ] 7. Create prompts and PromptBuilder. RiskAssessmentPrompts.systemPrompt(version) with v1 including role, JSON schema, prohibitions, injection warning. AlertPrioritizationPrompts.systemPrompt(version) similarly. PromptBuilder wraps ToolResults in XML tool tags, detects injection patterns, replaces with REDACTED_INJECTION_ATTEMPT, logs WARN.

- [ ] 8. Create output validation. InvalidAgentOutputException unchecked. AgentOutputValidator with validateRiskAssessment and validatePrioritization stripping fences, parsing JSON, validating all required fields and enum values, validating confidence 0.0-1.0 and priorityScore 0-100, throwing on violation.

- [ ] 9. Create agent entities and repositories. AgentAssessment JPA entity for agent_assessments with getReasonCodesList helper. AlertPrioritizationResult JPA entity. AgentAssessmentRepository with findTopByTransactionIdOrderByCreatedAtDesc. AlertPrioritizationResultRepository with findTopByAlertIdOrderByCreatedAtDesc and bankId-filtered query ordered by priority_score.

- [ ] 10. Create agent DTOs: AgentRiskAssessmentResponse with fromEntity, TriggerAgentResponse, AlertPrioritizationResponse with fromEntity, PrioritizedAlertResponse wrapping AlertResponse plus optional AlertPrioritizationResponse.

- [ ] 11. Create RiskAssessmentAgentService @Service with @Async assessAsync(transactionId, bankId) following Goal-Observe-Retrieve-Reason-Evaluate-Produce-Validate cycle. Checks enabled, verifies bankId, calls all 7 tools, builds prompts, calls LLM, validates output, persists AgentAssessment, audit logs. All failures save failure record without re-throwing. triggerManual validates RBAC and bankId.

- [ ] 12. Create AlertPrioritizationAgentService @Service with @Async prioritizeAsync(alertId, bankId). Checks enabled, verifies bankId, collects signals, builds prompts, calls LLM, validates, persists AlertPrioritizationResult, audit logs. Same failure handling. triggerManual validates RBAC and bankId.

- [ ] 13. Create AgentController @RestController at /api/agent. POST /risk-assessment/{transactionId} returns 202. GET /risk-assessment/{transactionId} returns latest assessment or 404. POST /alerts/{alertId}/prioritize returns 202. GET /alerts/prioritized returns PrioritizedAlertResponse sorted by priorityScore desc.

- [ ] 14. Update SecurityConfig with POST /api/agent/** for FRAUD_ANALYST+ and GET /api/agent/** for FRAUD_ANALYST+ plus AUDITOR before anyRequest. Modify FraudDetectionService to call riskAssessmentAgentService.assessAsync when enabled and decision is not APPROVE. Modify AlertService to call alertPrioritizationAgentService.prioritizeAsync when enabled after alert save.

- [ ] 15. Add to frontend/bank/src/types/api.ts: AgentExecutionStatus, AgentRecommendedAction, AlertPriority, RecommendedQueue type aliases and AgentRiskAssessmentResponse, AlertPrioritizationResponse, PrioritizedAlertResponse interfaces.

- [ ] 16. Create frontend/bank/src/services/agentService.ts using existing api Axios instance with triggerRiskAssessment, getRiskAssessment, triggerPrioritization, getPrioritizedAlerts methods.

- [ ] 17. Create frontend/bank/src/components/agent/AiRiskAssessmentPanel.tsx showing riskLevel badge, confidence, recommendedAction, requiresHumanReview warning, reasonCodes chips, explanation, evidence list, provider footer. Handles all executionStatus states. Request button polls every 5s for 60s on 404. Existing Tailwind only, no new dependencies.

- [ ] 18. Integrate AiRiskAssessmentPanel into features/transactions/TransactionDetails.tsx after existing Risk Assessment card. Show Request button only for FRAUD_ANALYST and above.

- [ ] 19. Create frontend/bank/src/components/agent/AlertPriorityQueue.tsx fetching prioritized alerts on mount and every 30s. Sorted list with priority badge, score, queue badge, explanation, reason chips, Re-prioritize button for FRAUD_ANALYST+. Existing Tailwind only.

- [ ] 20. Integrate AlertPriorityQueue into pages/Alerts/AlertList.tsx as tab or collapsible section labelled AI Priority Queue.

- [ ] 21. Write RiskAssessmentAgentServiceTest.java: highRisk completes COMPLETED, lowRisk completes, missingContext graceful, invalidLlmJson saves INVALID_OUTPUT, llmTimeout saves LLM_FAILURE, crossBankAccess saves failure, agentDisabled saves AGENT_DISABLED and LLM not called, promptInjection logs WARN.

- [ ] 22. Write AlertPrioritizationAgentServiceTest (CRITICAL, HIGH, multipleAlerts, missingData, invalidResponse, crossTenant, agentUnavailable), ToolBankIdIsolationTest (each tool fails for wrong bankId), AgentOutputValidatorTest (valid, missing field, invalid enum, out-of-range confidence, fences, valid prioritization, out-of-range score).

- [ ] 23. Regression and docs. Run mvn test verifying existing tests pass. Run npm run build with zero TypeScript errors. Add agent env vars to .env.example with AGENT_ENABLED=false default. Add Agentic AI section to README.md.

## Task Dependency Graph

```json
{
  "waves": [
    { "wave": 1, "tasks": [1, 2, 3, 5] },
    { "wave": 2, "tasks": [4, 6, 7, 8, 9] },
    { "wave": 3, "tasks": [10, 11, 12] },
    { "wave": 4, "tasks": [13, 14, 15, 16, 21, 22] },
    { "wave": 5, "tasks": [17, 18, 19, 20] },
    { "wave": 6, "tasks": [23] }
  ]
}
```

## Notes

StubLLMProvider is the default and used in all tests. No test calls a real LLM. FraudDetectionService and AlertService are the only existing files modified. Flyway migration is V2. Frontend uses existing api.ts unchanged. DiscardPolicy protects the main transaction path under high load.
