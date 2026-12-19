# Ambag — Specification

**Ambag** ("contribution" or "share" in Filipino) keeps track of shared expenses in a household, a boarding house or a barkada trip: who paid what, who owes whom, and a short list of payments that settles everyone up.

Status: version 1 (M0 to M3) done, except hosting. See [PROGRESS.md](PROGRESS.md).

## 1. Problem

Housemates split rent, electricity, water and groceries; friends split a beach trip. One person usually pays first, and the "who owes whom" math lives in a group chat or someone's head. It gets argued about, or quietly never settled.

## 2. Users

| User | Needs |
|---|---|
| **Group organiser** | Create a group, add members, record expenses, see balances |
| **Member** | v1: no account. The organiser records for everyone. |

## 3. Features

| # | Feature | Version |
|---|---|---|
| F1 | Groups with a name (e.g. "Unit 4B", "Siargao 2026") | v1 (M0) |
| F2 | Members of a group | v1 (M0) |
| F3 | Split calculator: equal split, with the leftover centavos assigned fairly | v1 (M0, logic) |
| F4 | Settle-up planner: net balances → at most *n − 1* payments | v1 (M0, logic) |
| F5 | Record an expense: description, amount, paid by, split equally among chosen members | v1 (M1) |
| F6 | Group balances and suggested payments | v1 (M1) |
| F7 | Record a settle-up payment | v1 (M1) |
| F8 | Custom splits (exact amounts or shares) | v1 (M2) |
| F11 | Edit and delete expenses; rename and remove members | v1 (M2) |
| F9 | Recurring bills (rent, electricity) | v2 |
| F10 | Member accounts and sign-in | v2 |

## 4. Functional requirements

- **FR-01** Money is integer centavos (`long`), never floating point. Amounts are 1 centavo to ₱10,000,000.
- **FR-02** A group name is 1–60 characters. A member name is 1–40 characters and unique in its group, ignoring case.
- **FR-03** An equal split gives every member `amount / n` centavos; the remaining `amount mod n` centavos go one each to the first members in a stable order, so the shares always add up to the amount exactly.
- **FR-04** A member's net balance = what they paid − their shares + payments sent − payments received. The balances in a group always sum to zero.
- **FR-05** The settle-up planner turns balances into payments from debtors to creditors, largest first, so each payment fully settles at least one person; with *n* people owing or owed, it suggests at most *n − 1* payments. That is a short list, not always the shortest possible: finding the true minimum means checking every way to group people whose debts cancel out.
- **FR-06** A member with expenses or payments can't be removed. The database's foreign keys enforce it.
- **FR-08** An expense is split equally, by exact amounts (each at least 1 centavo, adding up to the total) or by shares (whole numbers from 1 to 100). By shares, each person owes `amount × shares / total shares` rounded down; the leftover centavos go one each to the people who lost the most to rounding, in a stable order on a tie.
- **FR-09** Editing an expense replaces it, split included, in one transaction; a refused edit changes nothing.
- **FR-07** API errors return RFC 7807 problem details with a message a person can act on.

## 5. Non-functional requirements

| Area | Target |
|---|---|
| Correctness | Split and settle-up logic is pure code with exhaustive unit tests, including property checks (shares sum to the amount; balances settle to zero) |
| Testing | API tests against a real PostgreSQL database built by Flyway migrations; component tests (Vitest) |
| Accessibility | Labelled forms; amounts owed shown in words ("Ana owes ₱250.00"), not only colour |

## 6. Tech stack

| Layer | Choice |
|---|---|
| API | Java 25, Spring Boot 4 (Spring MVC, Spring Data JPA, Bean Validation) |
| Data | PostgreSQL 17, Flyway migrations |
| Front end | React 19 + TypeScript + Vite |
| Tests | JUnit 5, AssertJ, MockMvc; Vitest + Testing Library |
| CI | GitHub Actions with a PostgreSQL service |

## 7. Data model

```
expense_groups  id, name, created_at          ("groups" is avoided: it's an SQL keyword)
members         id, group_id → expense_groups, name (unique per group, case-insensitive), created_at
expenses        id, group_id, paid_by → members, description, amount_centavos, spent_on, split_type, created_at   (M1, split_type in M2)
expense_shares  expense_id → expenses, member_id → members, share_centavos, weight                     (M1, weight in M2)
payments        id, group_id, from_member, to_member, amount_centavos, paid_on                        (M1)
```

## 8. API

| Method | Endpoint | Purpose | Milestone |
|---|---|---|---|
| GET | `/api/groups` | List groups with members | M0 |
| POST | `/api/groups` | Create a group | M0 |
| GET | `/api/groups/{id}` | One group | M0 |
| POST | `/api/groups/{id}/members` | Add a member | M0 |
| POST | `/api/groups/{id}/expenses` | Record an expense | M1 |
| GET | `/api/groups/{id}/expenses` | List expenses, newest first | M1 |
| PUT | `/api/groups/{id}/expenses/{expenseId}` | Replace an expense | M2 |
| DELETE | `/api/groups/{id}/expenses/{expenseId}` | Delete an expense | M2 |
| PUT | `/api/groups/{id}/members/{memberId}` | Rename a member | M2 |
| DELETE | `/api/groups/{id}/members/{memberId}` | Remove a member with no expenses or payments | M2 |
| GET | `/api/groups/{id}/balances` | Balances and suggested payments | M1 |
| POST | `/api/groups/{id}/payments` | Record a settle-up | M1 |
| GET | `/api/groups/{id}/payments` | List settle-ups, newest first | M1 |
| DELETE | `/api/groups/{id}/payments/{paymentId}` | Undo a settle-up recorded by mistake | M1 |

## 9. Milestones

| # | Milestone | Scope |
|---|---|---|
| M0 | Foundations | Repo, spec, Spring Boot + React skeletons, Flyway migration, groups and members end to end, split and settle-up logic with tests, CI |
| M1 | Expenses and balances | Record expenses, balances, suggested payments, settle up |
| M2 | Custom splits | Exact amounts and shares, edit and delete |
| M3 | Release | Polish, accessibility pass, README with screenshots. Hosting waits for sign-in (F10), so strangers can't change the data |
