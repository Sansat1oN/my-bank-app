CREATE TABLE accounts (
    login VARCHAR(255) PRIMARY KEY,
    first_name VARCHAR(255) NOT NULL,
    last_name VARCHAR(255) NOT NULL,
    birth_date DATE NOT NULL,
    balance NUMERIC(19, 2) NOT NULL CHECK (balance >= 0 AND balance <> 'NaN')
);

INSERT INTO accounts (login, first_name, last_name, birth_date, balance)
VALUES ('andrey', 'Андрей', 'Петров', DATE '2001-01-01', 100.00),
       ('diana', 'Диана', 'Соколова', DATE '2000-06-15', 100.00);
