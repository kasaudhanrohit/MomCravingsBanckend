-- Ids are strings (e.g. "f-paneer-thali") so they match the ids the frontend already uses.
-- List-valued fields are jsonb arrays; they are always read and written as a whole.

create table users (
    id            varchar(40)  primary key,
    full_name     varchar(120) not null,
    email         varchar(254) not null unique,
    mobile        varchar(15)  not null unique,
    password_hash varchar(100) not null,
    role          varchar(20)  not null,
    status        varchar(20)  not null,
    avatar_url    varchar(500),
    addresses     jsonb        not null default '[]',
    created_at    timestamptz  not null
);

create table business_settings (
    id                   integer      primary key check (id = 1),
    business_name        varchar(120) not null,
    tagline              varchar(200) not null,
    logo_url             varchar(500) not null,
    contact_number       varchar(20)  not null,
    whatsapp_number      varchar(20)  not null,
    email                varchar(254) not null,
    address              varchar(500) not null,
    lunch_from           varchar(5)   not null,
    lunch_to             varchar(5)   not null,
    lunch_cutoff         varchar(5)   not null,
    dinner_from          varchar(5)   not null,
    dinner_to            varchar(5)   not null,
    dinner_cutoff        varchar(5)   not null,
    delivery_charge      integer      not null,
    free_delivery_above  integer      not null,
    minimum_order_amount integer      not null,
    working_days         jsonb        not null,
    pickup_location_ids  jsonb        not null
);

create table categories (
    id          varchar(40)  primary key,
    name        varchar(80)  not null,
    slug        varchar(100) not null unique,
    description varchar(500) not null,
    image_url   varchar(500) not null,
    active      boolean      not null,
    sort_order  integer      not null
);
create unique index categories_name_ci on categories (lower(name));

create table foods (
    id           varchar(40)      primary key,
    name         varchar(120)     not null,
    slug         varchar(140)     not null unique,
    description  varchar(2000)    not null,
    category_id  varchar(40)      not null references categories (id),
    meal_type    varchar(10)      not null,
    diet_type    varchar(10)      not null,
    price        integer          not null,
    mrp          integer,
    image_url    varchar(500)     not null,
    gallery      jsonb            not null,
    ingredients  jsonb            not null,
    dietary_info jsonb            not null,
    calories     integer,
    spice_level  integer          not null check (spice_level between 0 and 3),
    available    boolean          not null,
    featured     boolean          not null,
    popularity   integer          not null,
    rating       double precision not null,
    rating_count integer          not null,
    created_at   timestamptz      not null,
    updated_at   timestamptz      not null
);
create index foods_category_id on foods (category_id);

create table daily_menus (
    id        varchar(40)  primary key,
    menu_date date         not null unique,
    lunch     jsonb        not null,
    dinner    jsonb        not null,
    note      varchar(500)
);

create table coupons (
    id              varchar(40)  primary key,
    code            varchar(30)  not null unique,
    description     varchar(300) not null,
    discount_type   varchar(10)  not null,
    value           integer      not null,
    max_discount    integer,
    min_order_value integer      not null,
    expiry_date     date         not null,
    active          boolean      not null
);

create table subscription_plans (
    id            varchar(40)  primary key,
    name          varchar(120) not null,
    description   varchar(500) not null,
    meal_type     varchar(20)  not null,
    duration      varchar(10)  not null,
    validity_days integer      not null,
    total_meals   integer      not null,
    price         integer      not null,
    mrp           integer,
    benefits      jsonb        not null,
    popular       boolean      not null,
    active        boolean      not null
);

create table contact_messages (
    id         varchar(40)   primary key,
    reference  varchar(30)   not null unique,
    name       varchar(120)  not null,
    email      varchar(254)  not null,
    mobile     varchar(15)   not null,
    subject    varchar(20)   not null,
    message    varchar(2000) not null,
    created_at timestamptz   not null
);
