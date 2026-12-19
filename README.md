# Payment Platform — Лабораторна робота № 2 (Modular Monolith → Services)

**Виконав:** Кащен Володимир (`Vendetiq`)  
**Git-тег:** `lab2-student-kashchen`

## Структура проєкту
* `payments-app` (`:8080`, `payments_db`) — ядро платежів, фасад Strangler Fig (`/api/reports/**`), HTTP-стрічка подій (`/internal/feed/payment-events`), перемикач `LEDGER_MODE=local|remote` (Branch by Abstraction).
* `reporting-service` (`:8081`, `reporting_db`) — асинхронний споживач стрічки подій і побудова денної звітності.
* `ledger-service` (`:8082`, `ledger_db`) — сервіс подвійного запису з ідемпотентністю (`ux_ledger_idem`).
* `contracts/payment-events/` — JSON-контракти подій (`v1-payment-completed.json`, `v1-payment-refunded.json`).
* `system-tests/` — наскрізні системні тести (`SystemIT`).
* `docs/` — опис архітектури [`AD.md`](docs/architecture/AD.md), C4-модель [`workspace.dsl`](docs/c4/workspace.dsl), реєстр [`ADR-001..007`](docs/adr/) та підсумковий звіт [`Zvit_PR2_Kashchen_Volodymyr.pdf`](docs/Zvit_PR2_Kashchen_Volodymyr.pdf).

## Швидкий запуск
```bash
mvn clean package
docker compose up -d --build
mvn -pl system-tests failsafe:integration-test failsafe:verify
```
