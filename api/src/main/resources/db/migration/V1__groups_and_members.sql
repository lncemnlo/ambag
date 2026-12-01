-- Ambag M0: groups and their members. Expenses, shares and payments arrive in M1.

CREATE TABLE expense_groups (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(60) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT expense_groups_name_not_blank CHECK (length(trim(name)) > 0)
);

CREATE TABLE members (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    group_id    BIGINT NOT NULL REFERENCES expense_groups (id) ON DELETE CASCADE,
    name        VARCHAR(40) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT members_name_not_blank CHECK (length(trim(name)) > 0)
);

-- FR-02: one "Ana" per group, ignoring case.
CREATE UNIQUE INDEX members_group_name_unique ON members (group_id, lower(name));
CREATE INDEX members_group_idx ON members (group_id);
