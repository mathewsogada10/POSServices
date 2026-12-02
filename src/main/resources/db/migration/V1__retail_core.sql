create sequence receipt_sequence start 1;

create table app_user (
    id uuid primary key, created_at timestamptz not null, username varchar(50) not null unique,
    display_name varchar(100) not null, password_hash varchar(100) not null,
    role varchar(20) not null check (role in ('ADMIN','MANAGER','CASHIER','INVENTORY','AUDITOR')), active boolean not null
);
create table login_session (
    id uuid primary key, created_at timestamptz not null, user_id uuid not null references app_user,
    token_hash varchar(64) not null unique, expires_at timestamptz not null
);
create index session_expiry_idx on login_session(expires_at);
create index session_user_idx on login_session(user_id);
create table command_result (identity varchar(200) primary key, fingerprint varchar(64) not null, response text not null, created_at timestamptz not null);
create table audit_event (
    id uuid primary key, created_at timestamptz not null, actor varchar(50) not null, action varchar(50) not null,
    reference varchar(100) not null, detail varchar(2000) not null
);
create index audit_time_idx on audit_event(created_at desc);

create table product (
    id uuid primary key, created_at timestamptz not null, version bigint not null,
    sku varchar(50) not null unique, name varchar(150) not null, category varchar(80) not null, unit varchar(20) not null,
    selling_price numeric(19,2) not null check (selling_price > 0), tax_rate numeric(5,2) not null check (tax_rate between 0 and 100),
    quantity numeric(19,3) not null check (quantity >= 0), inventory_value numeric(24,6) not null check (inventory_value >= 0),
    reorder_level numeric(19,3) not null check (reorder_level >= 0), active boolean not null,
    check (quantity > 0 or inventory_value = 0)
);
create table product_barcode (product_id uuid not null references product, barcode varchar(80) not null unique, primary key(product_id,barcode));
create extension if not exists pg_trgm;
create index product_name_search_idx on product using gin(lower(name) gin_trgm_ops);
create index product_sku_search_idx on product using gin(lower(sku) gin_trgm_ops);
create table supplier (id uuid primary key, created_at timestamptz not null, name varchar(100) not null unique, contact varchar(150) not null);
create table purchase_order (
    id uuid primary key, created_at timestamptz not null, reference varchar(50) not null unique, supplier_id uuid not null references supplier,
    expected_date date, status varchar(20) not null, notes varchar(500) not null,
    check(status in ('DRAFT','ORDERED','PARTIAL','RECEIVED','CANCELLED'))
);
create table purchase_line (
    id uuid primary key, created_at timestamptz not null, order_id uuid not null references purchase_order,
    product_id uuid not null references product, quantity numeric(19,3) not null check(quantity > 0),
    received numeric(19,3) not null check(received >= 0 and received <= quantity), unit_cost numeric(19,6) not null check(unit_cost >= 0),
    unique(order_id, product_id)
);
create index purchase_time_idx on purchase_order(created_at desc);
create table goods_receipt (
    id uuid primary key, created_at timestamptz not null, reference varchar(80) not null unique,
    supplier_id uuid references supplier, purchase_order_id uuid references purchase_order,
    landed_cost numeric(19,2) not null check(landed_cost >= 0), total_cost numeric(24,6) not null check(total_cost >= 0), notes varchar(500) not null
);
create table stock_movement (
    id uuid primary key, created_at timestamptz not null, product_id uuid not null references product,
    type varchar(30) not null, reference varchar(100) not null, notes varchar(500) not null, actor varchar(50) not null,
    quantity numeric(19,3) not null, value_change numeric(24,6) not null, loss_value numeric(24,6) not null check(loss_value >= 0),
    balance_after numeric(19,3) not null check(balance_after >= 0), value_after numeric(24,6) not null check(value_after >= 0)
);
create index movement_product_time_idx on stock_movement(product_id,created_at desc);
create index movement_time_idx on stock_movement(created_at desc);
create table stock_count (
    id uuid primary key, created_at timestamptz not null, reference varchar(100) not null, reason varchar(500) not null,
    counted_by varchar(50) not null, approved_by varchar(50), approved_at timestamptz
);
create table stock_count_line (
    id uuid primary key, created_at timestamptz not null, count_id uuid not null references stock_count,
    product_id uuid not null references product, product_version bigint not null,
    expected numeric(19,3) not null check(expected >= 0), counted numeric(19,3) not null check(counted >= 0), unique(count_id,product_id)
);
create table register (id uuid primary key, created_at timestamptz not null, name varchar(80) not null unique);
create table till_session (
    id uuid primary key, created_at timestamptz not null, register_id uuid not null references register,
    user_id uuid not null references app_user, cashier varchar(50) not null,
    opening_cash numeric(19,2) not null check(opening_cash >= 0), expected_cash numeric(19,2) not null check(expected_cash >= 0),
    counted_cash numeric(19,2) check(counted_cash >= 0), close_reason varchar(500) not null, closed_at timestamptz, closed_by varchar(50),
    check((closed_at is null and counted_cash is null) or (closed_at is not null and counted_cash is not null))
);
create unique index one_open_till_per_register on till_session(register_id) where closed_at is null;
create unique index one_open_till_per_user on till_session(user_id) where closed_at is null;
create table cash_movement (
    id uuid primary key, created_at timestamptz not null, session_id uuid not null references till_session,
    type varchar(20) not null check(type in ('PAID_IN','PAID_OUT','SAFE_DROP')), amount numeric(19,2) not null check(amount > 0),
    reason varchar(500) not null, actor varchar(50) not null
);
create index cash_session_idx on cash_movement(session_id,created_at desc);
create table sale (
    id uuid primary key, created_at timestamptz not null, reference varchar(50) not null unique, till_id uuid not null references till_session,
    cashier varchar(50) not null, store_name varchar(100) not null, currency varchar(3) not null, discount_reason varchar(500) not null,
    net numeric(19,2) not null check(net > 0), discount numeric(19,2) not null check(discount >= 0),
    tax numeric(19,2) not null check(tax >= 0), total numeric(19,2) not null check(total = net + tax),
    cost numeric(24,6) not null check(cost >= 0), change_amount numeric(19,2) not null check(change_amount >= 0)
);
create index sale_time_idx on sale(created_at desc);
create index sale_cashier_time_idx on sale(cashier,created_at desc);
create table sale_line (
    id uuid primary key, created_at timestamptz not null, sale_id uuid not null references sale, product_id uuid not null references product,
    name varchar(150) not null, sku varchar(50) not null, unit varchar(20) not null,
    quantity numeric(19,3) not null check(quantity > 0), unit_price numeric(19,2) not null, tax_rate numeric(5,2) not null,
    discount numeric(19,2) not null, net numeric(19,2) not null, tax numeric(19,2) not null, cost numeric(24,6) not null,
    returned_quantity numeric(19,3) not null check(returned_quantity >= 0 and returned_quantity <= quantity),
    returned_net numeric(19,2) not null check(returned_net >= 0 and returned_net <= net),
    returned_tax numeric(19,2) not null check(returned_tax >= 0 and returned_tax <= tax),
    returned_cost numeric(24,6) not null check(returned_cost >= 0 and returned_cost <= cost), unique(sale_id,product_id)
);
create index sale_line_product_idx on sale_line(product_id);
create table sale_return (
    id uuid primary key, created_at timestamptz not null, sale_id uuid not null references sale, till_id uuid not null references till_session,
    reference varchar(50) not null unique, reason varchar(500) not null, cashier varchar(50) not null,
    net numeric(19,2) not null check(net >= 0), tax numeric(19,2) not null check(tax >= 0), cost numeric(24,6) not null check(cost >= 0)
);
create index return_time_idx on sale_return(created_at desc);
create index return_sale_idx on sale_return(sale_id);
create table return_line (
    id uuid primary key, created_at timestamptz not null, sale_return_id uuid not null references sale_return,
    original_line_id uuid not null references sale_line, quantity numeric(19,3) not null check(quantity > 0), restock boolean not null,
    net numeric(19,2) not null check(net >= 0), tax numeric(19,2) not null check(tax >= 0), cost numeric(24,6) not null check(cost >= 0),
    unique(sale_return_id,original_line_id)
);
create table payment (
    id uuid primary key, created_at timestamptz not null, sale_id uuid references sale, sale_return_id uuid references sale_return,
    method varchar(20) not null check(method in ('CASH','CARD','MOBILE_MONEY')), amount numeric(19,2) not null check(amount > 0),
    external_reference varchar(100), status varchar(30) not null check(status in ('CONFIRMED','RECORDED_EXTERNAL','RECONCILED_MANUALLY')),
    reconciled_by varchar(50), reconciled_at timestamptz, reconciliation_note varchar(500) not null,
    check((sale_id is null) <> (sale_return_id is null)),
    check((method = 'CASH' and external_reference is null) or (method <> 'CASH' and length(trim(external_reference)) > 0))
);
create unique index payment_external_reference_idx on payment(method,external_reference) where external_reference is not null;
create index payment_status_idx on payment(status,created_at desc);
create index payment_sale_idx on payment(sale_id);
create index payment_return_idx on payment(sale_return_id);
