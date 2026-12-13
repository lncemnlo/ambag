-- Ambag M1: settling up. One row each time a member pays another member back (F7).

CREATE TABLE payments (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    group_id         BIGINT NOT NULL REFERENCES expense_groups (id) ON DELETE CASCADE,
    from_member      BIGINT NOT NULL REFERENCES members (id),
    to_member        BIGINT NOT NULL REFERENCES members (id),
    amount_centavos  BIGINT NOT NULL,
    paid_on          DATE NOT NULL DEFAULT CURRENT_DATE,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT payments_two_people CHECK (from_member <> to_member),
    -- FR-01: 1 centavo to PHP 10,000,000.00.
    CONSTRAINT payments_amount_range CHECK (amount_centavos BETWEEN 1 AND 1000000000)
);

CREATE INDEX payments_group_idx ON payments (group_id, paid_on DESC, id DESC);
