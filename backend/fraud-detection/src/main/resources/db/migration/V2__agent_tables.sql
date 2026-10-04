-- Agent tables for Agentic AI Fraud Agents feature

create table if not exists agent_assessments (
    id bigserial primary key,
    bank_id bigint references banks(id),
    transaction_id bigint not null references bank_transactions(id),
    agent_type varchar(40) not null,
    llm_provider varchar(80),
    model_name varchar(120),
    prompt_version varchar(20),
    risk_level varchar(30) not null,
    recommended_action varchar(30) not null,
    confidence numeric(5,4),
    reason_codes text not null,
    explanation text not null,
    evidence text,
    requires_human_review boolean not null default true,
    execution_status varchar(40) not null,
    created_at timestamptz not null default now()
);

create index if not exists ix_agent_assessments_transaction on agent_assessments (transaction_id);
create index if not exists ix_agent_assessments_bank on agent_assessments (bank_id);

create table if not exists alert_prioritization_results (
    id bigserial primary key,
    bank_id bigint references banks(id),
    alert_id bigint not null references fraud_alerts(id),
    agent_type varchar(40) not null,
    llm_provider varchar(80),
    model_name varchar(120),
    prompt_version varchar(20),
    priority varchar(30) not null,
    priority_score int not null,
    recommended_queue varchar(40) not null,
    reason_codes text not null,
    explanation text not null,
    execution_status varchar(40) not null,
    created_at timestamptz not null default now()
);

create index if not exists ix_alert_prioritization_alert on alert_prioritization_results (alert_id);
create index if not exists ix_alert_prioritization_bank on alert_prioritization_results (bank_id);
