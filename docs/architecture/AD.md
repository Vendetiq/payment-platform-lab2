# Опис архітектури (Architecture Description) — Payment Platform

## 1. Ідентифікація документа

| Поле | Значення |
| :--- | :--- |
| **Система** | Payment Platform |
| **Версія AD** | 2.0 (ЛР 2: Modular Monolith → Services) |
| **Стандарт** | ISO/IEC/IEEE 42010:2022, модель C4 (Structurizr DSL), ADR |
| **Автор** | Кащен Володимир (GitHub: `Vendetiq`) |
| **Дата** | 19.12.2026 |

---

## 2. Зацікавлені сторони та занепокоєння (Stakeholders & Concerns)

| Зацікавлена сторона | Основні занепокоєння (Concerns) | Пов'язані точки зору |
| :--- | :--- | :--- |
| **Мерчант (Merchant)** | Доступність прийому платежів, низька затримка (`p95 < 200 мс`), стабільність зовнішнього REST API (`:8080`), актуальність балансів і денних звітів | Context, Container, Dynamic |
| **Фінансовий відділ / Аудитор** | Точність балансів, інваріант подвійного запису, відсутність дублів проводок, виявлення розбіжностей (reconciliation) між `payments_db` і `ledger_db` | Container, Data Ownership, Dynamic |
| **SRE / Експлуатація** | Незалежне розгортання сервісів, ізоляція збоїв (`reporting` не валить оплату), моніторинг черги/відставання (`consumer_offset`), керований відкат (`ledger.mode`) | Container, Deployment |
| **Команда розробки** | Чіткі межі контекстів, відсутність спільних доменних бібліотек, контрактне тестування (`contracts/`), автоматичний контроль меж (ArchUnit, Spring Modulith) | Container, Data Ownership |
| **Офіцер безпеки / PCI DSS** | Де зберігаються та передаються токени карток (`card_token`), ізоляція прав доступу до БД (`REVOKE CONNECT ... FROM PUBLIC`), захист внутрішніх ендпоінтів (`/internal/feed/**`) | Context, Deployment, Data Ownership |

---

## 3. Точки зору (Viewpoints)

| Точка зору (Viewpoint) | Цільові зацікавлені сторони | Занепокоєння, що адресуються | Нотація / Модель |
| :--- | :--- | :--- | :--- |
| **Context Viewpoint (C4 L1)** | Мерчант, бізнес, PCI DSS | Зовнішні межі системи, зовнішні інтеграції (PSP, ML/risk, шлюз сповіщень), протоколи обміну | C4 System Context (Structurizr DSL) |
| **Container Viewpoint (C4 L2)** | Розробники, SRE, фінанси | Фізичні процеси, БД, синхронні/асинхронні канали, фасад Strangler Fig, ACL | C4 Container (Structurizr DSL) |
| **Dynamic Viewpoint** | Розробники, фінанси, аудитор | Послідовність викликів при створенні платежу (`ledger.mode=remote`), межі транзакцій і моменти коміту | C4 Dynamic Diagram (Structurizr DSL) |
| **Deployment Viewpoint** | SRE, PCI DSS | Розташування контейнерів у Docker Compose, порти (`8080/8081/8082/5432`), мережева ізоляція | C4 Deployment Diagram (Structurizr DSL) |
| **Data Ownership Viewpoint** | Фінанси, розробники, PCI DSS | Власники БД і таблиць, права користувачів PostgreSQL, заборона крос-БД запитів | Таблична модель володіння даними |

---

## 4. Подання архітектури (Views)

### 4.1. C4-модель і діаграми
Усі структурні, динамічні та deployment-подання генеруються з єдиної моделі `docs/c4/workspace.dsl` (Structurizr Lite):
1. **L1 System Context (`L1_SystemContext`)** — взаємодія `Merchant`, `Payment Platform`, `PSP`, `ML/Risk Engine`, `Email/SMS/Webhook Gateway`.
2. **L2 Container (`L2_Containers`)** — `payments-app`, `reporting-service`, `ledger-service` та три ізольовані БД (`payments_db`, `reporting_db`, `ledger_db`) із позначенням протоколу і `sync`/`async` на кожному зв'язку.
3. **Dynamic (`Dynamic_CreatePayment`)** — сценарій `POST /api/payments` у режимі `ledger.mode=remote` до асинхронного оновлення `reporting_db`.
4. **Deployment (`Deployment_DockerCompose`)** — топологія контейнерів Docker Compose (`pay-payments`, `pay-reporting`, `pay-ledger`, `pay-postgres`).

### 4.2. Подання володіння даними (Data Ownership View)

| База даних | Користувач PostgreSQL | Сервіс-власник | Схеми та таблиці | Прямий доступ інших сервісів |
| :--- | :--- | :--- | :--- | :--- |
| `payments_db` | `payments` | `payments-app` | `payments.payments`, `payments.payment_events`, `fraud.fraud_decisions`, `notifications.notification_log` | Заборонено (`REVOKE CONNECT FROM PUBLIC`) |
| `reporting_db` | `reporting` | `reporting-service` | `public.daily_merchant_stats`, `public.consumer_offset`, `public.processed_events` | Заборонено (`REVOKE CONNECT FROM PUBLIC`) |
| `ledger_db` | `ledger` | `ledger-service` | `public.ledger_entries` (з `ux_ledger_idem`) | Заборонено (`REVOKE CONNECT FROM PUBLIC`) |

---

## 5. Відповідності між поданнями (Correspondences)

| № | Правило відповідності | Перевірка |
| :---: | :--- | :--- |
| 1 | Кожен контейнер сховища на C4 L2 має рівно одного власника в Data Ownership View та окремого користувача в `infra/postgres/init.sql` | Виконано: `payments_db` → `payments-app`, `reporting_db` → `reporting-service`, `ledger_db` → `ledger-service` |
| 2 | Кожна стрілка між сервісами на C4 L2 має явну позначку протоколу (`sync`/`async`) і зафіксована в ADR | Виконано: `payments ↔ reporting` (ADR-004, ADR-005), `payments → ledger` (ADR-007) |
| 3 | Кожен контейнер додатку на C4 L2 відображений на відповідний Docker-контейнер у Deployment View і `docker-compose.yml` | Виконано: `pay-payments:8080`, `pay-reporting:8081`, `pay-ledger:8082`, `pay-postgres:5432` |
| 4 | Жоден сервіс не має спільного Maven-модуля доменних типів | Виконано: `pom.xml` містить лише незалежні застосунки та `system-tests`; контракти перевіряються через `contracts/payment-events/*.json` |

---

## 6. Обґрунтування архітектурних рішень (Rationale / ADR)

* `docs/adr/ADR-001.md` — Модульний моноліт і автоматичний контроль меж (ЛР 1)
* `docs/adr/ADR-002.md` — Логічна ізоляція схем PostgreSQL (ЛР 1)
* `docs/adr/ADR-003.md` — Обґрунтування меж декомпозиції (ЛР 1)
* `docs/adr/ADR-004.md` — Виділення `reporting-service` першим (Strangler Fig)
* `docs/adr/ADR-005.md` — Стрічка подій (HTTP event feed) замість синхронного REST для звітності
* `docs/adr/ADR-006.md` — Database-per-service в одному інстансі PostgreSQL
* `docs/adr/ADR-007.md` — Виділення `ledger-service` (Branch by Abstraction) та відомі ризики

---

## 7. Відомі проблеми та відкриті питання (Known Issues)

1. **«Сирітські» проводки у `ledger_db` (експеримент C3, сценарій 2):** після розділення БД локальна ACID-транзакція між `payments` і `ledger` зникла. Якщо `ledger-service` закомітив проводки, а транзакція `payments-app` відкотилася (збій або втрата мережевої відповіді), проводки залишаються без `COMPLETED`-платежу. Ідемпотентність (C4) не прибирає цей клас проблем — потрібні шаблон **Saga** (компенсація `refund/void`) або **Transactional Outbox** + періодична звірка (`reconciliation`).
2. **Невідомий результат мережевого виклику та відсутність таймаутів/circuit breaker:** у `HttpLedgerClient` та `ReportsFacadeController` навмисно залишено стандартні параметри `RestClient`. У продакшені потрібні короткі таймаути, ідемпотентні повтори та Circuit Breaker / Bulkhead.
3. **Проблема порядку комітів `BIGSERIAL` у стрічці подій:** затримка `occurred_at <= now() - 2s` лише знижує ймовірність пропуску події, якщо довга транзакція `T1` (`id=10`) комітиться пізніше за `T2` (`id=11`). Повноцінне рішення — CDC (Debezium) або брокер повідомлень (Kafka).
4. **Спільний інстанс PostgreSQL (SPOF):** три БД ізольовані правами доступу, але ділять CPU/I/O одного контейнера `pay-postgres`.
5. **Зовнішній виклик PSP усередині `@Transactional`:** успадкована проблема з ЛР 1, що обмежує пропускну здатність пулу HikariCP.
