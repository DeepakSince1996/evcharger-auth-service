create table member_hub_scope (
    org_member_id uuid not null references org_member(id),
    scope_type varchar(9) not null check (scope_type in ('HUB', 'HUB_GROUP')),
    scope_id uuid not null,
    primary key (org_member_id, scope_type, scope_id)
);
