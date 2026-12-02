alter table app_user add column password_change_required boolean not null default false;
alter table app_user add column temporary_password_expires_at timestamptz;
alter table app_user add constraint temporary_password_expiry_required
    check (not password_change_required or temporary_password_expires_at is not null);

create index supplier_name_search_idx on supplier using gin(lower(name) gin_trgm_ops);
create index supplier_contact_search_idx on supplier using gin(lower(contact) gin_trgm_ops);
