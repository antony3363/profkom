# ПрофКом

Backend-платформа профсоюза студентов ТПУ. Система позволяет авторизовывать пользователей, управлять профилями и мероприятиями, регистрировать посещение по QR-коду, 
начислять и списывать профкоины, а также совершать покупки во внутреннем магазине.

## Технологии

- Java 21;
- Spring Boot;
- Spring Cloud Gateway;
- Eureka;
- PostgreSQL 17;
- Apache Kafka;
- REST API;
- gRPC;
- Maven;
- Docker Compose.

## Структура проекта

| Каталог | Назначение |
|---|---|
| `auth_service` | Авторизация, JWT-токены и роли |
| `profile_service` | Профили пользователей, школы, направления и группы |
| `events_service` | Мероприятия и волонтёрские записи |
| `check_in_service` | Регистрация и чек-ин по QR-коду |
| `shop_service` | Каталог товаров и покупки |
| `transactions_service` | Кошельки, начисления и списания баллов |
| `gateway_service` | Единая точка входа для HTTP-запросов |
| `eureka_server` | Service Discovery |
| `docker` | SQL-скрипты инициализации PostgreSQL |
| `scripts` | Сквозные и smoke-тесты |


## Требования

Для запуска необходимы:

- Docker Desktop;
- Docker Compose v2;
- свободные порты `5433`, `8080`–`8085`, `8090`, `8761`, `9092`.

## Запуск проекта

Клонируйте репозиторий, перейдите в его каталог и выполните команду:

docker compose up -d --build

При запуске на новом компьютере должны присутствовать:
- файлы ключей secrets/jwt-private.pem и secrets/jwt-public.pem.
- .env файл с указанными SWAGGER_HOST=<ip устройства> (переменную следует указывать в случае развертывания программы на удаленном сервере, при локальном развертывании данные подставятся автоматически),
  DB_PASSWORD=<пароль от созданной бд>


## Доступные сервисы
Сервис	Адрес
Gateway	http://localhost:8090
Auth Service	http://localhost:8081
Events Service	http://localhost:8080
Check-in Service	http://localhost:8082
Shop Service	http://localhost:8083
Transactions Service	http://localhost:8084
Profile Service	http://localhost:8085
Eureka Server	http://localhost:8761


## Критический пользовательский сценарий

1) Профорг создаёт заявку POST http://localhost:8090/api/v1/events
2) Администратор авторизуется POST http://localhost:8090/api/v1/auth/login
3) Администратор подтверждает мероприятие POST http://localhost:8090/api/v1/events/<event-id>/accept
4) Пользователь авторизуется POST http://localhost:8090/api/v1/auth/login
5) Пользователь видит опубликованное мероприятие GET http://localhost:8090/api/v1/events
6) Пользователь получает QR-код мероприятия GET http://localhost:8090/api/v1/qr/events/<event-id>
7) Пользователь выполняет чек-ин по QR-коду POST http://localhost:8090/api/v1/check-ins
8) Пользователь проверяет начисление баллов GET http://localhost:8090/api/v1/wallets/me
9) Пользователь получает каталог товаров GET http://localhost:8090/api/v1/products
10) Пользователь покупает товар POST http://localhost:8090/api/v1/purchases
11) Стоимость товара списывается с баланса GET http://localhost:8090/api/v1/wallets/me

Swagger UI:
http://localhost:8081/swagger-ui.html
Все внешние запросы рекомендуется выполнять через Gateway:
http://localhost:8090
