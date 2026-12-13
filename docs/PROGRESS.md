# Ambag — Progress

Last updated: 2026-12-13

## Milestones

| # | Milestone | Status | Done on | Notes |
|---|---|---|---|---|
| M0 | Foundations | Done | 2026-12-01 | Spring Boot 4 (Java 25) API with Spring Data JPA, Bean Validation and a Flyway migration on PostgreSQL 17 (groups and members, case-insensitive unique member names); create/list groups and add members with problem-details errors; split calculator and settle-up planner as pure, tested logic; React + Vite app to create groups and add people. 19 API tests (10 for the money logic, including 3,000 randomized cases; 9 against a real PostgreSQL database); 8 Vitest tests. CI for both. Checked in the browser with the real API: create group, add people, duplicate name refused. |
| M1 | Expenses and balances | Done | 2026-12-13 | API done (2026-12-05): Flyway V2 adds `expenses` and `expense_shares` (amount range checked by the database); record an expense split equally among chosen members, list expenses, and balances with suggested payments, using the M0 money logic. 8 new API tests against PostgreSQL (27 in all). Expenses view in the web app (2026-12-12): per group, who pays whom, balances and the expense list; 6 new web tests (14 in all); checked against the real API. Add-expense form (2026-12-12): who paid, amount, date and who shares it, with the API's messages under each field; 6 new web tests (20 in all). Payments API (2026-12-13): Flyway V3 adds `payments`; record a payment between two members, list them and undo one; balances count payments sent and received; 9 new API tests (36 in all). Settle up in the web app (2026-12-13): record a suggested payment in full or in part, see payments made, undo a mistake; 6 new web tests (26 in all); checked against the real API. |
| M2 | Custom splits | Pending | | |
| M3 | Release | Pending | | |

## Decisions log

- 2026-12-01 — Chose a shared-expenses app to show Java and Spring Boot with PostgreSQL, the stack in the Java job posts being tracked.
- 2026-12-01 — The split and settle-up rules are plain Java classes with no Spring or database, so they're tested directly, including randomized property checks (shares always sum to the amount; everyone ends at zero with at most n − 1 payments).
- 2026-12-01 — Flyway owns the schema; Hibernate runs with `ddl-auto=validate` so a mismatch fails at startup instead of silently changing tables.
- 2026-12-01 — The table is `expense_groups`, not `groups`, because GROUPS is an SQL keyword.
- 2026-12-01 — Error responses extend Spring's built-in problem-details handler, so validation errors keep their per-field messages (the first version lost them to Spring's default handler; a test caught it).
- 2026-12-01 — Local ports: API 8020, web 5174.

## Known issues / limitations

- Expenses can't be edited or deleted yet.
- Members can't be renamed or removed yet.
- No sign-in: meant to run locally until v2.
