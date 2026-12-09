-- Phase 3: pickup points and customer orders.

create table pickup_locations (
    id       varchar(40)  primary key,
    name     varchar(120) not null,
    address  varchar(500) not null,
    timings  varchar(200) not null,
    map_url  varchar(500)
);

-- Ids match business_settings.pickup_location_ids.
insert into pickup_locations (id, name, address, timings, map_url) values
  ('pl-sector-63', 'MomCravings Kitchen, Sector 63', 'C-139, Sector 63, Noida, Uttar Pradesh 201301', 'Lunch 12:00 – 14:30 · Dinner 19:30 – 22:00', null),
  ('pl-sector-62', 'Sector 62 Pickup Point', 'Near Fortis Hospital gate, Sector 62, Noida, Uttar Pradesh 201309', 'Lunch 12:30 – 14:30 · Dinner 20:00 – 22:00', null);

-- Customer details, items, address and slot are snapshots taken when the order is placed,
-- so later edits to the profile, catalogue or settings don't rewrite order history.
create table orders (
    id                 varchar(40)   primary key,
    order_number       varchar(30)   not null unique,
    customer_id        varchar(40)   not null references users (id),
    customer_name      varchar(120)  not null,
    customer_mobile    varchar(15)   not null,
    items              jsonb         not null,
    subtotal           integer       not null,
    discount           integer       not null,
    coupon_code        varchar(30),
    delivery_charge    integer       not null,
    total              integer       not null,
    fulfilment_type    varchar(10)   not null,
    delivery_address   jsonb,
    pickup_location_id varchar(40)   references pickup_locations (id),
    scheduled_date     date          not null,
    slot               jsonb         not null,
    payment_method     varchar(10)   not null,
    payment_id         varchar(40),
    status             varchar(20)   not null,
    history            jsonb         not null,
    delivery_person_id varchar(40),
    notes              varchar(300),
    created_at         timestamptz   not null
);
create index orders_customer_created on orders (customer_id, created_at desc);
create index orders_scheduled_date on orders (scheduled_date);
