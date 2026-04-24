create database if not exists customer_management;

use customer_management;

create table if not exists countries (
    id bigint not null auto_increment,
    name varchar(100) not null,
    primary key (id),
    unique key uk_countries_name (name)
);

create table if not exists cities (
    id bigint not null auto_increment,
    name varchar(100) not null,
    country_id bigint not null,
    primary key (id),
    key idx_cities_country (country_id),
    constraint fk_cities_country foreign key (country_id) references countries (id)
);

create table if not exists customers (
    id bigint not null auto_increment,
    name varchar(150) not null,
    date_of_birth date not null,
    nic_number varchar(50) not null,
    created_at datetime not null,
    updated_at datetime not null,
    primary key (id),
    unique key uk_customers_nic (nic_number)
);

create table if not exists customer_phones (
    id bigint not null auto_increment,
    customer_id bigint not null,
    mobile_number varchar(30) not null,
    primary key (id),
    key idx_customer_phones_customer (customer_id),
    constraint fk_customer_phones_customer foreign key (customer_id) references customers (id) on delete cascade
);

create table if not exists addresses (
    id bigint not null auto_increment,
    customer_id bigint not null,
    address_line1 varchar(200) not null,
    address_line2 varchar(200),
    city_id bigint not null,
    country_id bigint not null,
    primary key (id),
    key idx_addresses_customer (customer_id),
    key idx_addresses_city (city_id),
    key idx_addresses_country (country_id),
    constraint fk_addresses_customer foreign key (customer_id) references customers (id) on delete cascade,
    constraint fk_addresses_city foreign key (city_id) references cities (id),
    constraint fk_addresses_country foreign key (country_id) references countries (id)
);

create table if not exists customer_family_links (
    id bigint not null auto_increment,
    owner_customer_id bigint not null,
    family_customer_id bigint not null,
    primary key (id),
    unique key uk_family_link (owner_customer_id, family_customer_id),
    key idx_family_owner (owner_customer_id),
    key idx_family_member (family_customer_id),
    constraint fk_family_owner foreign key (owner_customer_id) references customers (id) on delete cascade,
    constraint fk_family_member foreign key (family_customer_id) references customers (id)
);