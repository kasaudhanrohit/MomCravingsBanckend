-- One-time codes. Registration by email first; the channel column leaves room for SMS (mobile OTP) later.
-- A pending registration keeps the signup details here until the code is confirmed: no users row exists before that.
create table otp_verifications (
    id            varchar(40)  primary key,
    purpose       varchar(20)  not null,
    channel       varchar(10)  not null,
    -- Email address or mobile number the code was sent to.
    destination   varchar(254) not null,
    code_hash     varchar(100) not null,
    attempts      integer      not null,
    expires_at    timestamptz  not null,
    created_at    timestamptz  not null,
    -- Signup details for purpose = REGISTRATION (the password is already BCrypt-hashed).
    full_name     varchar(120),
    email         varchar(254),
    mobile        varchar(15),
    password_hash varchar(100)
);
-- At most one pending code per purpose and destination; requesting a new code replaces it.
create unique index otp_verifications_destination on otp_verifications (purpose, channel, destination);
create index otp_verifications_expires_at on otp_verifications (expires_at);
