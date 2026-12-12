CREATE EXTENSION IF NOT EXISTS pgcrypto;

UPDATE users SET password = crypt(password, gen_salt('bf', 10))
WHERE password IS NOT NULL AND password NOT LIKE '$2%';

UPDATE users SET email = lower(trim(email)) WHERE email IS NOT NULL;

ALTER TABLE users ADD CONSTRAINT uk_users_email UNIQUE (email);
