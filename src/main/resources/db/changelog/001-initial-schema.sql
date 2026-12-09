CREATE SEQUENCE accounts_seq START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE transactions_seq START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE account_transactions_seq START WITH 1 INCREMENT BY 50;

CREATE TABLE accounts (
    id BIGINT NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    account_id VARCHAR(255) NOT NULL,
    amount BIGINT NOT NULL,
    CONSTRAINT pk_accounts PRIMARY KEY (id),
    CONSTRAINT uk_accounts_account_id UNIQUE (account_id),
    CONSTRAINT ck_accounts_amount_non_negative CHECK (amount >= 0)
);

CREATE TABLE transactions (
    id BIGINT NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    transaction_id VARCHAR(100) NOT NULL,
    type INTEGER NOT NULL,
    status INTEGER NOT NULL,
    expires_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_transactions PRIMARY KEY (id),
    CONSTRAINT uk_transactions_transaction_id UNIQUE (transaction_id),
    CONSTRAINT ck_transactions_type CHECK (type IN (1, 2, 3)),
    CONSTRAINT ck_transactions_status CHECK (status IN (1, 2, 3))
);

CREATE TABLE account_transactions (
    id BIGINT NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    account_id BIGINT NOT NULL,
    transaction_id BIGINT NOT NULL,
    "transferred-amount" BIGINT NOT NULL,
    "balance-before" BIGINT NOT NULL,
    CONSTRAINT pk_account_transactions PRIMARY KEY (id),
    CONSTRAINT uk_account_transaction UNIQUE (account_id, transaction_id),
    CONSTRAINT fk_account_transactions_account
        FOREIGN KEY (account_id) REFERENCES accounts (id),
    CONSTRAINT fk_account_transactions_transaction
        FOREIGN KEY (transaction_id) REFERENCES transactions (id)
);
