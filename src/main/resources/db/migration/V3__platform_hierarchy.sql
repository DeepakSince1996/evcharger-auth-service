-- Introduces the platform (OEM) layer above organizations: application super user -> platform -> organization.
create table platform (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    updated_at timestamptz,
    updated_by uuid,
    row_version integer not null default 0,
    deleted_at timestamptz,
    platform_code varchar(30) not null,
    legal_name varchar(200) not null,
    display_name varchar(150) not null,
    status varchar(10) not null,
    support_email varchar(150),
    support_phone varchar(20),
    billing_email varchar(150),
    constraint uk_platform_platform_code unique (platform_code)
);

create table platform_member (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    updated_at timestamptz,
    updated_by uuid,
    row_version integer not null default 0,
    deleted_at timestamptz,
    user_id uuid not null references user_account (id),
    platform_id uuid not null references platform (id),
    status varchar(10) not null,
    title varchar(100),
    constraint uk_platform_member_user unique (user_id)
);

create index ix_platform_member_platform on platform_member (platform_id);

create table platform_member_role (
    id uuid primary key,
    created_at timestamptz not null default now(),
    created_by uuid,
    updated_at timestamptz,
    updated_by uuid,
    row_version integer not null default 0,
    deleted_at timestamptz,
    platform_member_id uuid not null references platform_member (id),
    role varchar(10) not null,
    constraint uk_platform_member_role_scope unique (platform_member_id, role)
);

-- Every organization now belongs to exactly one platform; existing rows move to a default platform.
alter table organization add column platform_id uuid references platform (id);

insert into platform (id, platform_code, legal_name, display_name, status)
select gen_random_uuid(), 'DEFAULT', 'Default Platform', 'Default Platform', 'ACTIVE'
where exists (select 1 from organization);

update organization set platform_id = (select id from platform where platform_code = 'DEFAULT')
where platform_id is null;

alter table organization alter column platform_id set not null;
create index ix_organization_platform on organization (platform_id);

-- The application super user sits above every platform and organization.
alter table user_account add column super_admin boolean not null default false;
