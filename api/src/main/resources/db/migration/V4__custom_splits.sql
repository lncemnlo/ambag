-- Ambag M2: custom splits (F8). An expense remembers how it was split, so it can be edited later.

ALTER TABLE expenses
    ADD COLUMN split_type VARCHAR(10) NOT NULL DEFAULT 'EQUAL',
    ADD CONSTRAINT expenses_split_type_known CHECK (split_type IN ('EQUAL', 'EXACT', 'SHARES'));

-- Only for SHARES: 2 means this person pays twice as much as someone with 1.
ALTER TABLE expense_shares
    ADD COLUMN weight INTEGER,
    ADD CONSTRAINT expense_shares_weight_range CHECK (weight BETWEEN 1 AND 100);
