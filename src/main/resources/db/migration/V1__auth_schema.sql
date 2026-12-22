create table organization (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    updated_at timestamptz,
    updated_by uuid,
    row_version integer not null default 0,
    deleted_at timestamptz,
    org_code varchar(30) not null,
    legal_name varchar(200) not null,
    display_name varchar(150) not null,
    status varchar(10) not null,
    support_email varchar(150),
    support_phone varchar(20),
    billing_email varchar(150),
    constraint uk_organization_org_code unique (org_code)
);

create table user_account (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    updated_at timestamptz,
    updated_by uuid,
    row_version integer not null default 0,
    deleted_at timestamptz,
    full_name varchar(150) not null,
    email varchar(150),
    email_verified boolean not null,
    phone varchar(20),
    phone_verified boolean not null,
    status varchar(20) not null,
    customer_segment varchar(10),
    last_login_at timestamptz,
    constraint uk_user_account_email unique (email),
    constraint uk_user_account_phone unique (phone)
);

create table auth_credential (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    updated_at timestamptz,
    updated_by uuid,
    row_version integer not null default 0,
    deleted_at timestamptz,
    user_id uuid not null references user_account (id),
    credential_type varchar(15) not null,
    identifier varchar(150),
    secret_hash varchar(255),
    provider_ref varchar(150),
    is_primary boolean not null,
    is_verified boolean not null,
    status varchar(10) not null,
    failed_attempt_count smallint,
    last_used_at timestamptz,
    constraint uk_auth_credential_scope unique (user_id, credential_type, identifier)
);

create table org_member (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    updated_at timestamptz,
    updated_by uuid,
    row_version integer not null default 0,
    deleted_at timestamptz,
    user_id uuid not null references user_account (id),
    organization_id uuid not null references organization (id),
    status varchar(10) not null,
    title varchar(100),
    constraint uk_org_member_user unique (user_id)
);

create index ix_org_member_organization on org_member (organization_id);

create table org_member_role (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    updated_at timestamptz,
    updated_by uuid,
    row_version integer not null default 0,
    deleted_at timestamptz,
    org_member_id uuid not null references org_member (id),
    role varchar(20) not null,
    constraint uk_org_member_role_scope unique (org_member_id, role)
);

create table user_vehicle (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    updated_at timestamptz,
    updated_by uuid,
    row_version integer not null default 0,
    deleted_at timestamptz,
    user_id uuid not null references user_account (id),
    registration_number varchar(20) not null,
    vin varchar(20),
    make varchar(60) not null,
    model varchar(60) not null,
    battery_capacity_kwh numeric(6, 2),
    connector_type_id uuid,
    is_default boolean not null,
    status varchar(8) not null,
    constraint uk_user_vehicle_registration unique (registration_number),
    constraint uk_user_vehicle_vin unique (vin)
);

create index ix_user_vehicle_user on user_vehicle (user_id);

-- Applications (hub service, web UI, ...) registered with the auth server.
create table auth_client (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    updated_at timestamptz,
    updated_by uuid,
    row_version integer not null default 0,
    deleted_at timestamptz,
    client_id varchar(100) not null,
    name varchar(150) not null,
    description varchar(500),
    client_type varchar(10) not null,
    secret_hash varchar(255),
    scopes varchar(500),
    status varchar(8) not null,
    constraint uk_auth_client_client_id unique (client_id)
);

create table auth_refresh_token (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    user_id uuid not null references user_account (id),
    client_id varchar(100),
    token_hash varchar(64) not null,
    expires_at timestamptz not null,
    revoked_at timestamptz,
    constraint uk_auth_refresh_token_hash unique (token_hash)
);

create index ix_auth_refresh_token_user on auth_refresh_token (user_id);
