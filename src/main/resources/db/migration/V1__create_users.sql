CREATE TABLE users (
    id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name    VARCHAR(100)  NOT NULL,
    age     INTEGER       NOT NULL CHECK (age BETWEEN 0 AND 150),
    address VARCHAR(255)  NOT NULL,
    salary  NUMERIC(12,2) NOT NULL CHECK (salary >= 0)
);

CREATE INDEX idx_users_name ON users (lower(name));
