-- Phase 5: admin operations.

-- Cash / UPI collected on delivery. Orders already delivered are taken as collected.
alter table orders add column payment_status varchar(15) not null default 'COD_PENDING';
update orders set payment_status = 'COD_COLLECTED' where status = 'DELIVERED';
create index orders_delivery_person on orders (delivery_person_id);
create index orders_pickup_location on orders (pickup_location_id);

-- A subscription's price is collected with the first meal.
alter table customer_subscriptions add column payment_status varchar(15) not null default 'COD_PENDING';
create index customer_subscriptions_created on customer_subscriptions (created_at desc);

-- Riders the kitchen assigns to delivery orders. orders.delivery_person_id has no foreign key, so a rider
-- can be removed once they have no open orders without rewriting order history.
create table delivery_persons (
    id      varchar(40)  primary key,
    name    varchar(120) not null,
    mobile  varchar(15)  not null unique,
    vehicle varchar(60)  not null,
    active  boolean      not null
);
