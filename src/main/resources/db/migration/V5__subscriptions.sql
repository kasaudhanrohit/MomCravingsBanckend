-- Phase 4: customer tiffin subscriptions.
-- Plan, customer and address are snapshots taken at purchase. plan_id has no foreign key so an admin can
-- still delete a plan that customers have bought.
create table customer_subscriptions (
    id                  varchar(40)  primary key,
    subscription_number varchar(30)  not null unique,
    customer_id         varchar(40)  not null references users (id),
    customer_name       varchar(120) not null,
    plan_id             varchar(40)  not null,
    plan_name           varchar(120) not null,
    meal_type           varchar(20)  not null,
    start_date          date         not null,
    end_date            date         not null,
    total_meals         integer      not null,
    meals_consumed      integer      not null,
    status              varchar(12)  not null,
    amount_paid         integer      not null,
    payment_method      varchar(10)  not null,
    delivery_address    jsonb        not null,
    paused_on           date,
    -- [{date, period, status}] in date order.
    schedule            jsonb        not null,
    created_at          timestamptz  not null
);
create index customer_subscriptions_customer_created on customer_subscriptions (customer_id, created_at desc);
