# Ambag

Shared expenses for housemates, boarding houses and barkada trips: who paid what, who owes whom, and a short list of payments that settles everyone up.

> **Status: version 1 is complete.** It runs on your own computer; there is no hosted version, because it has no sign-in yet. See [docs/PROGRESS.md](docs/PROGRESS.md).

![Suggested payments, balances and expenses for a household of four](docs/images/balances.jpg)

## What it does

- **Groups and people:** create a group ("Unit 4B", "Siargao 2026") and add the people in it. Names are unique per group, ignoring case, and enforced by the database too.
- **Fixing people's names:** rename anyone, or remove someone who isn't in an expense or payment yet. The database's foreign keys decide, so balances can't change by accident.
- **Expenses:** record what was bought, who paid, the date and who shares it. Edit or delete one later and the balances follow.
- **Three ways to split:** equally, by exact amounts that have to add up, or by shares (the bigger room pays 2 shares, everyone else 1).
- **Balances and settling up:** see who gets money back and who owes, record a suggested payment in full or in part, and undo a mistake.
- **Split calculator:** splits an amount in centavos equally; leftover centavos go one each to the first people, so the shares always add up exactly (₱100 among 3 is ₱33.34 + ₱33.33 + ₱33.33). Split by shares, the leftover goes to whoever lost the most to rounding.
- **Settle-up planner:** turns everyone's balance into suggested payments, biggest debts first, settling the group in at most *n − 1* payments.
- **Quality:** the money logic has unit tests plus 5,000 randomized checks; API tests run against a real PostgreSQL database built by Flyway; React tests with Vitest; CI for both.

![Editing an expense split by shares](docs/images/edit-by-shares.jpg)

## Not included

- No sign-in: anyone who can open the app can change everything, so run it locally.
- No recurring bills, and groups can't be renamed or deleted.

## Stack

| Part | Tech |
|---|---|
| API | Java 25, Spring Boot 4 (Spring MVC, Spring Data JPA, Bean Validation) |
| Database | PostgreSQL 17, Flyway |
| Front end | React 19, TypeScript, Vite |
| Tests | JUnit 5, AssertJ, MockMvc; Vitest + Testing Library |

## Project structure

```
ambag/
├── api/    Spring Boot app: group/ and expense/ (API), money/ (split and settle-up logic), web/ (errors)
├── web/    React + Vite app
└── docs/   Spec and progress log
```

## Run it locally

Requirements: JDK 25+, PostgreSQL 17 with databases `ambag` and `ambag_test`, Node.js 22+.

```bash
cd api
cp .env.example .env          # then fill in your PostgreSQL password
./mvnw spring-boot:run        # API on http://localhost:8020

cd ../web
npm install
npm run dev                   # http://localhost:5174
```

## Tests

```bash
cd api && ./mvnw test         # uses the ambag_test database (it gets wiped)
cd web && npm test
```

## Docs

- [Specification](docs/SPEC.md)
- [Progress and decisions](docs/PROGRESS.md)
