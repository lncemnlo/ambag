-- Ambag M1: expenses and how each one is split. Payments (settling up) come next.

CREATE TABLE expenses (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    group_id         BIGINT NOT NULL REFERENCES expense_groups (id) ON DELETE CASCADE,
    paid_by          BIGINT NOT NULL REFERENCES members (id),
    description      VARCHAR(80) NOT NULL,
    amount_centavos  BIGINT NOT NULL,
    spent_on         DATE NOT NULL DEFAULT CURRENT_DATE,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT expenses_description_not_blank CHECK (length(trim(description)) > 0),
    -- FR-01: 1 centavo to PHP 10,000,000.00.
    CONSTRAINT expenses_amount_range CHECK (amount_centavos BETWEEN 1 AND 1000000000)
);

CREATE INDEX expenses_group_idx ON expenses (group_id, spent_on DESC, id DESC);

-- One row per person in the split. FR-03: the shares of an expense add up to its amount
-- (checked by the API, which writes all shares in the same transaction as the expense).
CREATE TABLE expense_shares (
    expense_id      BIGINT NOT NULL REFERENCES expenses (id) ON DELETE CASCADE,
    member_id       BIGINT NOT NULL REFERENCES members (id),
    share_centavos  BIGINT NOT NULL,
    PRIMARY KEY (expense_id, member_id),
    CONSTRAINT expense_shares_not_negative CHECK (share_centavos >= 0)
);

CREATE INDEX expense_shares_member_idx ON expense_shares (member_id);
