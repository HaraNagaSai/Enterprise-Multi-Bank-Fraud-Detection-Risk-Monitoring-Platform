set client_min_messages = warning;

create table if not exists banks (
    id bigserial primary key,
    code varchar(80) not null unique,
    name varchar(160) not null,
    head_office varchar(160),
    head_office_city varchar(120),
    head_office_state varchar(120),
    head_office_country varchar(120),
    swift_code varchar(40) unique,
    license_number varchar(80) unique,
    contact_email varchar(160),
    contact_phone varchar(40),
    status varchar(30) not null default 'ACTIVE',
    created_at timestamp with time zone not null default current_timestamp,
    updated_at timestamp with time zone not null default current_timestamp
);

create table if not exists branches (
    id bigserial primary key,
    bank_id bigint not null references banks(id),
    code varchar(80) not null,
    name varchar(160) not null,
    ifsc_code varchar(40) unique,
    city varchar(160),
    state varchar(160),
    address varchar(240),
    manager_name varchar(160),
    status varchar(30) not null default 'ACTIVE',
    created_at timestamp with time zone not null default current_timestamp,
    updated_at timestamp with time zone not null default current_timestamp,
    constraint uk_branch_bank_code unique (bank_id, code)
);

create table if not exists roles (
    id bigserial primary key,
    name varchar(40) not null unique
);

create table if not exists app_users (
    id bigserial primary key,
    username varchar(80) not null unique,
    email varchar(160) not null unique,
    password_hash varchar(255) not null,
    full_name varchar(140) not null,
    enabled boolean not null default true,
    bank_id bigint references banks(id),
    branch_id bigint references branches(id),
    employee_id varchar(80),
    created_by bigint references app_users(id),
    status varchar(30) default 'ACTIVE',
    password_status varchar(30) default 'PERMANENT',
    must_change_password boolean not null default false,
    temporary_password_expires_at timestamp with time zone,
    last_login_at timestamp with time zone,
    failed_login_attempts integer not null default 0,
    account_locked_until timestamp with time zone,
    mfa_enabled boolean default false,
    mfa_secret varchar(80),
    mfa_enabled_at timestamp with time zone,
    mfa_challenge_hash varchar(64),
    mfa_challenge_expires_at timestamp with time zone,
    profile_photo_data_url text,
    critical_alert_emails boolean default true,
    daily_summary_report boolean default false,
    session_timeout_minutes integer default 30,
    created_at timestamp with time zone not null default current_timestamp,
    constraint ck_user_session_timeout check (session_timeout_minutes between 15 and 60)
);

create table if not exists user_roles (
    user_id bigint not null references app_users(id) on delete cascade,
    role_id bigint not null references roles(id),
    primary key (user_id, role_id)
);

create table if not exists bank_customers (
    id bigserial primary key,
    customer_id varchar(80) not null unique,
    bank_id bigint not null references banks(id),
    branch_id bigint references branches(id),
    customer_type varchar(30) not null default 'RETAIL',
    full_name varchar(160) not null,
    email varchar(160),
    phone varchar(40),
    status varchar(30) not null default 'ACTIVE',
    created_at timestamp with time zone not null default current_timestamp,
    updated_at timestamp with time zone not null default current_timestamp
);

create table if not exists bank_accounts (
    id bigserial primary key,
    customer_id bigint not null references bank_customers(id),
    bank_id bigint not null references banks(id),
    branch_id bigint references branches(id),
    account_number varchar(80) not null unique,
    account_type varchar(30) not null default 'INDIVIDUAL',
    balance numeric(19,2) not null default 0,
    currency varchar(3) not null default 'INR',
    status varchar(30) not null default 'ACTIVE',
    created_at timestamp with time zone not null default current_timestamp,
    updated_at timestamp with time zone not null default current_timestamp,
    constraint ck_account_balance check (balance >= 0)
);

create table if not exists beneficiaries (
    id bigserial primary key,
    account_id bigint not null references bank_accounts(id),
    beneficiary_account varchar(80) not null,
    trust_score integer not null default 0,
    usage_count integer not null default 0,
    created_at timestamp with time zone not null default current_timestamp,
    updated_at timestamp with time zone not null default current_timestamp,
    constraint uk_beneficiary_account unique (account_id, beneficiary_account),
    constraint ck_beneficiary_trust_score check (trust_score between 0 and 100),
    constraint ck_beneficiary_usage_count check (usage_count >= 0)
);

create table if not exists bank_transactions (
    id bigserial primary key,
    reference varchar(80) not null unique,
    customer_id varchar(80) not null,
    source_account varchar(80) not null,
    destination_account varchar(80) not null,
    amount numeric(19,2) not null,
    currency varchar(3) not null,
    channel varchar(50) not null,
    merchant_category varchar(80),
    country varchar(80),
    ip_address varchar(80),
    device_id varchar(120),
    account_type varchar(30) not null default 'INDIVIDUAL',
    customer_type varchar(30) not null default 'RETAIL',
    beneficiary_trusted boolean not null default false,
    known_device boolean not null default false,
    known_location boolean not null default false,
    transaction_hour integer,
    daily_transaction_pattern varchar(30) not null default 'NORMAL',
    transaction_type varchar(40),
    step integer,
    oldbalance_org numeric(19,2),
    newbalance_orig numeric(19,2),
    oldbalance_dest numeric(19,2),
    newbalance_dest numeric(19,2),
    bank_id bigint references banks(id),
    branch_id bigint references branches(id),
    status varchar(30) not null default 'PENDING',
    risk_level varchar(30) not null default 'LOW',
    fraud_decision varchar(30) not null default 'APPROVE',
    risk_score integer not null default 0,
    risk_summary varchar(1000),
    created_at timestamp with time zone not null default current_timestamp,
    processed_at timestamp with time zone,
    updated_at timestamp with time zone not null default current_timestamp,
    constraint ck_transaction_amount check (amount > 0),
    constraint ck_transaction_hour check (transaction_hour is null or transaction_hour between 0 and 23),
    constraint ck_transaction_risk_score check (risk_score between 0 and 100)
);

create table if not exists fraud_cases (
    id bigserial primary key,
    transaction_id bigint not null unique references bank_transactions(id),
    risk_score integer not null,
    risk_level varchar(30) not null,
    decision varchar(30) not null,
    status varchar(30) not null default 'OPEN',
    priority varchar(30) not null default 'MEDIUM',
    reason varchar(1000) not null,
    investigation_notes varchar(4000),
    reviewed_by varchar(120),
    reviewed_at timestamp with time zone,
    assigned_to bigint references app_users(id),
    assigned_by bigint references app_users(id),
    assigned_at timestamp with time zone,
    created_at timestamp with time zone not null default current_timestamp,
    closed_at timestamp with time zone,
    constraint ck_fraud_case_risk_score check (risk_score between 0 and 100)
);

create table if not exists fraud_alerts (
    id bigserial primary key,
    fraud_case_id bigint not null references fraud_cases(id),
    transaction_id bigint not null references bank_transactions(id),
    title varchar(160) not null,
    message varchar(1000) not null,
    severity varchar(30) not null,
    status varchar(30) not null default 'OPEN',
    assigned_to varchar(120),
    created_at timestamp with time zone not null default current_timestamp,
    resolved_at timestamp with time zone
);

create table if not exists audit_logs (
    id bigserial primary key,
    event_type varchar(80) not null,
    performed_by_user_id bigint,
    target_user_id bigint,
    bank_id bigint,
    ip_address varchar(80),
    user_agent varchar(240),
    description varchar(1000) not null,
    timestamp timestamp with time zone not null default current_timestamp,
    status varchar(30) not null
);

create table if not exists notifications (
    id bigserial primary key,
    user_id bigint not null references app_users(id),
    type varchar(50) not null,
    message varchar(1000) not null,
    read_flag boolean not null default false,
    created_at timestamp with time zone not null default current_timestamp,
    read_at timestamp with time zone
);

create table if not exists security_alerts (
    id bigserial primary key,
    event_type varchar(50) not null,
    severity varchar(30) not null default 'MEDIUM',
    description varchar(1000) not null,
    status varchar(30) not null default 'OPEN',
    user_id bigint references app_users(id),
    bank_id bigint references banks(id),
    branch_id bigint references branches(id),
    created_at timestamp with time zone not null default current_timestamp,
    resolved_at timestamp with time zone
);

create table if not exists user_password_history (
    id bigserial primary key,
    user_id bigint not null references app_users(id) on delete cascade,
    password_hash varchar(255) not null,
    created_at timestamp with time zone not null default current_timestamp
);

create table if not exists user_sessions (
    id bigserial primary key,
    user_id bigint not null references app_users(id) on delete cascade,
    refresh_token_hash varchar(128) not null unique,
    device_id varchar(120),
    browser varchar(120),
    operating_system varchar(120),
    ip_address varchar(80),
    user_agent varchar(600),
    created_at timestamp with time zone not null default current_timestamp,
    last_seen_at timestamp with time zone not null default current_timestamp,
    expires_at timestamp with time zone not null,
    revoked_at timestamp with time zone
);

alter table roles drop constraint if exists roles_name_check;
alter table audit_logs drop constraint if exists audit_logs_event_type_check;
alter table fraud_cases drop constraint if exists fraud_cases_status_check;

alter table app_users add column if not exists bank_id bigint;
alter table app_users add column if not exists branch_id bigint;
alter table app_users add column if not exists employee_id varchar(80);
alter table app_users add column if not exists created_by bigint;
alter table app_users add column if not exists status varchar(30);
alter table app_users add column if not exists password_status varchar(30);
alter table app_users add column if not exists must_change_password boolean default false;
alter table app_users add column if not exists temporary_password_expires_at timestamp with time zone;
alter table app_users add column if not exists last_login_at timestamp with time zone;
alter table app_users add column if not exists failed_login_attempts integer default 0;
alter table app_users add column if not exists account_locked_until timestamp with time zone;
alter table app_users add column if not exists mfa_enabled boolean default false;
alter table app_users add column if not exists mfa_secret varchar(80);
alter table app_users add column if not exists mfa_enabled_at timestamp with time zone;
alter table app_users add column if not exists mfa_challenge_hash varchar(64);
alter table app_users add column if not exists mfa_challenge_expires_at timestamp with time zone;
alter table app_users add column if not exists profile_photo_data_url text;
alter table app_users add column if not exists critical_alert_emails boolean default true;
alter table app_users add column if not exists daily_summary_report boolean default false;
alter table app_users add column if not exists session_timeout_minutes integer default 30;
alter table app_users drop column if exists visible_temporary_password;

update app_users set status = 'ACTIVE' where status is null;
update app_users set password_status = 'PERMANENT' where password_status is null;
update app_users set must_change_password = false where must_change_password is null;
update app_users set failed_login_attempts = 0 where failed_login_attempts is null;
update app_users set mfa_enabled = false where mfa_enabled is null;
update app_users set critical_alert_emails = true where critical_alert_emails is null;
update app_users set daily_summary_report = false where daily_summary_report is null;
update app_users set session_timeout_minutes = 30 where session_timeout_minutes is null;

alter table bank_transactions add column if not exists bank_id bigint;
alter table bank_transactions add column if not exists branch_id bigint;
alter table bank_transactions add column if not exists transaction_type varchar(40);
alter table bank_transactions add column if not exists step integer;
alter table bank_transactions add column if not exists oldbalance_org numeric(19,2);
alter table bank_transactions add column if not exists newbalance_orig numeric(19,2);
alter table bank_transactions add column if not exists oldbalance_dest numeric(19,2);
alter table bank_transactions add column if not exists newbalance_dest numeric(19,2);
alter table bank_transactions add column if not exists account_type varchar(30);
alter table bank_transactions add column if not exists customer_type varchar(30);
alter table bank_transactions add column if not exists beneficiary_trusted boolean default false;
alter table bank_transactions add column if not exists known_device boolean default false;
alter table bank_transactions add column if not exists known_location boolean default false;
alter table bank_transactions add column if not exists transaction_hour integer;
alter table bank_transactions add column if not exists daily_transaction_pattern varchar(30);

update bank_transactions set account_type = 'INDIVIDUAL' where account_type is null;
update bank_transactions set customer_type = 'RETAIL' where customer_type is null;
update bank_transactions set beneficiary_trusted = false where beneficiary_trusted is null;
update bank_transactions set known_device = false where known_device is null;
update bank_transactions set known_location = false where known_location is null;
update bank_transactions set daily_transaction_pattern = 'NORMAL' where daily_transaction_pattern is null;

alter table fraud_cases add column if not exists investigation_notes varchar(4000);
alter table fraud_cases add column if not exists reviewed_by varchar(120);
alter table fraud_cases add column if not exists reviewed_at timestamp with time zone;
alter table fraud_cases add column if not exists priority varchar(30) default 'MEDIUM';
alter table fraud_cases add column if not exists assigned_to bigint;
alter table fraud_cases add column if not exists assigned_by bigint;
alter table fraud_cases add column if not exists assigned_at timestamp with time zone;

update fraud_cases set status = 'UNDER_REVIEW' where status = 'IN_REVIEW';
update fraud_cases set status = 'CLOSED' where status = 'RESOLVED';
update fraud_cases
set priority = case risk_level
    when 'CRITICAL' then 'CRITICAL'
    when 'HIGH' then 'HIGH'
    when 'MEDIUM' then 'MEDIUM'
    else 'LOW'
end
where priority is null;

create unique index if not exists ux_app_users_mfa_secret on app_users (mfa_secret) where mfa_secret is not null;
create index if not exists ix_app_users_bank_status on app_users (bank_id, status);
create index if not exists ix_app_users_branch_status on app_users (branch_id, status);
create index if not exists ix_app_users_created_by on app_users (created_by);
create index if not exists ix_transactions_tenant_created on bank_transactions (bank_id, branch_id, created_at desc);
create index if not exists ix_transactions_bank_risk on bank_transactions (bank_id, risk_level);
create index if not exists ix_transactions_bank_status on bank_transactions (bank_id, status);
create index if not exists ix_fraud_cases_status_created on fraud_cases (status, created_at desc);
create index if not exists ix_fraud_cases_risk_created on fraud_cases (risk_level, created_at desc);
create index if not exists ix_alerts_status_created on fraud_alerts (status, created_at desc);
create index if not exists ix_alerts_transaction on fraud_alerts (transaction_id);
create index if not exists ix_audit_logs_bank_timestamp on audit_logs (bank_id, timestamp desc);
create index if not exists ix_accounts_bank_branch on bank_accounts (bank_id, branch_id);
create index if not exists ix_customers_bank_branch on bank_customers (bank_id, branch_id);
create index if not exists ix_beneficiaries_account on beneficiaries (account_id);
create index if not exists ix_notifications_user_read_created on notifications (user_id, read_flag, created_at desc);
create index if not exists ix_security_alerts_tenant_created on security_alerts (bank_id, branch_id, created_at desc);
create index if not exists ix_user_sessions_user_active on user_sessions (user_id, revoked_at, last_seen_at desc);
create index if not exists ix_password_history_user_created on user_password_history (user_id, created_at desc);
