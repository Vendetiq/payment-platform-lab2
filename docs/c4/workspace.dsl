workspace "Payment Platform" "ЛР 2 — Декомпозиція на сервіси (C4, ISO/IEC/IEEE 42010)" {

    model {
        merchant = person "Merchant" "Мерчант, що створює платежі, виконує повернення та переглядає звіти й баланси"

        psp = softwareSystem "PSP" "Зовнішній платіжний провайдер (3 провайдери, API часто змінюються)" "External"
        mlRisk = softwareSystem "ML/Risk Engine" "Зовнішній рушій антифрод-скорингу (цільова інтеграція)" "External"
        notifyGateway = softwareSystem "Email/SMS/Webhook Gateway" "Зовнішній шлюз доставки сповіщень" "External"

        platform = softwareSystem "Payment Platform" "Платформа обробки платежів, фінансового обліку та звітності" {
            paymentsApp = container "payments-app" "Ядро платежів (payments, fraud, provider ACL, notifications) та фасад /api/reports/**" "Java 21, Spring Boot 3.4"
            paymentsDb = container "payments_db" "Схеми payments (payments, payment_events), fraud, notifications" "PostgreSQL 16" "Database"

            reportingService = container "reporting-service" "Споживач стрічки подій і побудова денної звітності мерчантів" "Java 21, Spring Boot 3.4"
            reportingDb = container "reporting_db" "Таблиці daily_merchant_stats, consumer_offset, processed_events" "PostgreSQL 16" "Database"

            ledgerService = container "ledger-service" "Подвійний запис проводок, ідемпотентність, баланси мерчантів" "Java 21, Spring Boot 3.4"
            ledgerDb = container "ledger_db" "Таблиця ledger_entries з унікальним ключем ідемпотентності" "PostgreSQL 16" "Database"
        }

        merchant -> paymentsApp "Створює платежі, повернення, читає баланси й звіти" "HTTPS/JSON, sync"
        paymentsApp -> psp "authorize / refund через Provider ACL" "HTTPS/JSON, sync"
        paymentsApp -> mlRisk "Перевірка ризику (майбутня інтеграція, Conformist)" "HTTPS/JSON, sync"
        paymentsApp -> notifyGateway "Відправка webhook/email сповіщень (ACL)" "HTTPS/SMTP, async"

        paymentsApp -> ledgerService "recordCapture / recordRefund / balance (ledger.mode=remote)" "HTTP/JSON, sync"
        paymentsApp -> reportingService "Проксує GET /api/reports/** через фасад (Strangler Fig)" "HTTP/JSON, sync"
        reportingService -> paymentsApp "Читає стрічку GET /internal/feed/payment-events" "HTTP polling, async"

        paymentsApp -> paymentsDb "Читання/запис (користувач payments)" "JDBC/TCP"
        reportingService -> reportingDb "Читання/запис (користувач reporting)" "JDBC/TCP"
        ledgerService -> ledgerDb "Читання/запис (користувач ledger)" "JDBC/TCP"

        deploymentEnvironment "Docker Compose (Local)" {
            deploymentNode "Docker Host" "Windows / Linux Docker Engine" "Docker Compose network: payment-net" {
                deploymentNode "pay-payments (:8080)" "eclipse-temurin:21-jre-alpine" "Docker Container" {
                    containerInstance paymentsApp
                }
                deploymentNode "pay-reporting (:8081)" "eclipse-temurin:21-jre-alpine" "Docker Container" {
                    containerInstance reportingService
                }
                deploymentNode "pay-ledger (:8082)" "eclipse-temurin:21-jre-alpine" "Docker Container" {
                    containerInstance ledgerService
                }
                deploymentNode "pay-postgres (:5432)" "postgres:16-alpine" "Docker Container (3 ізольовані БД)" {
                    containerInstance paymentsDb
                    containerInstance reportingDb
                    containerInstance ledgerDb
                }
            }
        }
    }

    views {
        systemContext platform "L1_SystemContext" "C4 L1 — Контекст системи Payment Platform" {
            include *
            autolayout lr
        }

        container platform "L2_Containers" "C4 L2 — Контейнери Payment Platform" {
            include *
            autolayout lr
        }

        dynamic platform "Dynamic_CreatePayment" "Потік створення платежу (ledger.mode=remote)" {
            merchant -> paymentsApp "1. POST /api/payments (tok_ok)"
            paymentsApp -> paymentsDb "2. Зберегти платіж NEW та рішення fraud"
            paymentsApp -> psp "3. authorize (sync)"
            paymentsApp -> ledgerService "4. POST /ledger/captures (sync)"
            ledgerService -> ledgerDb "5. Записати 2 ідемпотентні проводки (commit)"
            paymentsApp -> paymentsDb "6. Оновити статус COMPLETED + запис у payment_events (commit)"
            reportingService -> paymentsApp "7. GET /internal/feed/payment-events (async polling)"
            reportingService -> reportingDb "8. Оновити daily_merchant_stats + processed_events + offset"
            autolayout lr
        }

        deployment platform "Docker Compose (Local)" "Deployment_DockerCompose" "Розгортання Payment Platform у Docker Compose" {
            include *
            autolayout lr
        }

        styles {
            element "Person" {
                shape Person
                background #08427B
                color #ffffff
            }
            element "Software System" {
                background #1168BD
                color #ffffff
            }
            element "Container" {
                background #438DD5
                color #ffffff
            }
            element "Database" {
                shape Cylinder
                background #2E6E9E
                color #ffffff
            }
            element "External" {
                background #999999
                color #ffffff
            }
        }
    }
}
