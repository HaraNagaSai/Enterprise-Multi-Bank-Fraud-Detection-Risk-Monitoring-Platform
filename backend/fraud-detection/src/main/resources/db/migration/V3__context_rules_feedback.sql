-- ═══════════════════════════════════════════════════════════════
-- V3 — Context Risk Analysis | Rule Policies | Feedback Loop
-- Closes architecture gaps 2, 4, and 5 from the system diagram
-- ═══════════════════════════════════════════════════════════════

-- ─── Layer 5: Context Risk Analysis results ──────────────────
CREATE TABLE IF NOT EXISTS context_risk_results (
    id                        BIGSERIAL PRIMARY KEY,
    transaction_id            BIGINT NOT NULL REFERENCES bank_transactions(id),
    bank_id                   BIGINT REFERENCES banks(id),
    transaction_history_score INT NOT NULL DEFAULT 0,
    customer_behaviour_score  INT NOT NULL DEFAULT 0,
    beneficiary_history_score INT NOT NULL DEFAULT 0,
    device_location_score     INT NOT NULL DEFAULT 0,
    time_analysis_score       INT NOT NULL DEFAULT 0,
    context_risk_score        INT NOT NULL DEFAULT 0,
    context_flags             TEXT,
    created_at                TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_ctx_risk_tx   ON context_risk_results (transaction_id);
CREATE INDEX IF NOT EXISTS ix_ctx_risk_bank ON context_risk_results (bank_id);

-- ─── Layer 4: Rule Policies (externalized configurable rules) ─
CREATE TABLE IF NOT EXISTS rule_policies (
    id           BIGSERIAL PRIMARY KEY,
    bank_id      BIGINT REFERENCES banks(id),          -- NULL = platform-wide default
    rule_key     VARCHAR(80)  NOT NULL,
    description  VARCHAR(240) NOT NULL,
    score_delta  INT          NOT NULL DEFAULT 0,
    enabled      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by   BIGINT       REFERENCES app_users(id),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_rule_bank_key UNIQUE (bank_id, rule_key)
);
CREATE INDEX IF NOT EXISTS ix_rule_policies_bank ON rule_policies (bank_id, enabled);

-- Seed platform-wide defaults (bank_id = NULL)
INSERT INTO rule_policies (bank_id, rule_key, description, score_delta, enabled) VALUES
  (NULL, 'NEW_BENEFICIARY',                   'Unknown beneficiary account',                     10, TRUE),
  (NULL, 'TRUSTED_BENEFICIARY',               'Beneficiary with high trust score',              -15, TRUE),
  (NULL, 'NEW_DEVICE',                         'Transaction from unrecognised device',            10, TRUE),
  (NULL, 'KNOWN_DEVICE',                       'Transaction from known device',                 -10, TRUE),
  (NULL, 'NEW_LOCATION',                       'Transaction from new geographic area',            10, TRUE),
  (NULL, 'KNOWN_LOCATION',                     'Transaction from known location',               -10, TRUE),
  (NULL, 'MIDNIGHT_TRANSACTION',               'Transaction between 00:00 and 05:59',            10, TRUE),
  (NULL, 'REGULAR_BUSINESS_HOURS',             'Transaction during regular business hours',       -5, TRUE),
  (NULL, 'INDIVIDUAL_HIGH_AMOUNT',             'High-value transfer from individual account',    20, TRUE),
  (NULL, 'UNUSUAL_DAILY_TRANSACTION_PATTERN',  'Daily pattern flagged as unusual',               15, TRUE),
  (NULL, 'NORMAL_DAILY_TRANSACTION_PATTERN',   'Daily pattern within normal range',               -5, TRUE),
  (NULL, 'ORIGIN_BALANCE_MISMATCH',            'Source account balance inconsistency',           20, TRUE),
  (NULL, 'DESTINATION_BALANCE_MISMATCH',       'Destination account balance inconsistency',      10, TRUE),
  (NULL, 'NEW_CUSTOMER',                       'Customer recently onboarded',                    10, TRUE),
  (NULL, 'CORPORATE_ACCOUNT',                  'Corporate account — lower base risk',           -20, TRUE),
  (NULL, 'CORPORATE_PORTAL_CHANNEL',           'Corporate account using expected portal',         -5, TRUE),
  (NULL, 'UNUSUAL_CORPORATE_UPI_CHANNEL',      'Corporate account using UPI — unusual',          15, TRUE),
  (NULL, 'ML_SCORE_THRESHOLD',                 'ML model fraud probability baseline',             0, TRUE)
ON CONFLICT (bank_id, rule_key) DO NOTHING;

-- ─── Layer 11: Feedback Loop ──────────────────────────────────
CREATE TABLE IF NOT EXISTS feedback_entries (
    id                BIGSERIAL PRIMARY KEY,
    transaction_id    BIGINT NOT NULL REFERENCES bank_transactions(id),
    fraud_case_id     BIGINT REFERENCES fraud_cases(id),
    bank_id           BIGINT REFERENCES banks(id),
    analyst_user_id   BIGINT REFERENCES app_users(id),
    original_decision VARCHAR(30) NOT NULL,
    analyst_verdict   VARCHAR(30) NOT NULL,
    confidence        NUMERIC(5,4),
    notes             TEXT,
    ml_risk_score     INT,
    final_risk_level  VARCHAR(30),
    agent_risk_level  VARCHAR(30),
    submitted_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_feedback_verdict CHECK (
        analyst_verdict IN ('TRUE_POSITIVE','FALSE_POSITIVE','TRUE_NEGATIVE','FALSE_NEGATIVE','ESCALATED')
    )
);
CREATE INDEX IF NOT EXISTS ix_feedback_tx          ON feedback_entries (transaction_id);
CREATE INDEX IF NOT EXISTS ix_feedback_bank_date   ON feedback_entries (bank_id, submitted_at DESC);
CREATE INDEX IF NOT EXISTS ix_feedback_verdict     ON feedback_entries (analyst_verdict, submitted_at DESC);
