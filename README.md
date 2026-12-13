# Описание

- Учебный проект 9-го спринта "Банк"
- Личный кабинет клиента, редактирование профиля, пополнение и снятие наличных, переводы между счетами
- У каждого клиента свой счёт. Уведомления об операциях записываются в лог сервиса Notifications

## Стек

- Java 21, Spring Boot 3.5.15
- Spring MVC, Thymeleaf, Spring Cloud Gateway
- Spring Security, OAuth 2.0, Keycloak
- Consul
- Spring Data JPA, PostgreSQL, Flyway
- JUnit 5, Testcontainers, Spring Cloud Contract
- Maven, Docker

## Сборка

Из корня проекта с JDK 21 и запущенным Docker выполните команду для сборки всех шести модулей. Вместо `mvn` можно использовать `sh ./mvnw` в Linux и macOS или `.\mvnw.cmd` в PowerShell на Windows.

```
mvn clean install
```

После сборки исполняемые JAR находятся в каталогах `target` соответствующих модулей.

## Тесты

```
mvn test
```

- Интеграционные тесты запускают PostgreSQL и Keycloak через Testcontainers
- Контракты REST API проверяются с помощью Spring Cloud Contract

## Запуск и использование

Для запуска из IDE или JAR поднимите Consul, Keycloak и PostgreSQL из корня проекта. Контейнер `consul-init` загрузит настройки в Consul.

```
docker compose up -d --wait consul keycloak accounts-db
docker compose run --rm consul-init
```

Для запуска из IntelliJ IDEA откройте корневой `pom.xml` как Maven-проект, выберите JDK 21 и запустите классы `NotificationsApplication`, `AccountsApplication`, `CashApplication`, `TransferApplication`, `GatewayApplication` и `FrontUiApplication`.

Для запуска из JAR откройте для каждого модуля отдельный терминал в корне проекта и выполните `java -jar <модуль>/target/<модуль>-1.0-SNAPSHOT.jar`, подставив по очереди `notifications`, `accounts`, `cash`, `transfer`, `gateway` и `front-ui`.

- Откройте `http://localhost:8080`. На странице Keycloak войдите как `andrey` с паролем `andrey-local-password` или как `diana` с паролем `diana-local-password`
- При первом запуске у каждого клиента на счёте 100 рублей. Для проверки переведите 10 рублей со счёта Андрея Диане. У Андрея останется 90 рублей. Войдите как Диана в приватном окне браузера и проверьте, что у неё стало 110 рублей
- Профили и остатки хранятся в PostgreSQL и сохраняются после `docker compose down`

## Запуск в Docker Compose

Чтобы запустить весь банк в Docker, выполните из корня проекта следующую команду. JAR собираются внутри образов. Когда приложения запустятся, откройте `http://localhost:8080`.

```
docker compose up --build -d
```

Остановить все контейнеры проекта можно командой

```
docker compose down
```

Отдельный сервис можно собрать и запустить вручную. Например, для Gateway запустите Consul, соберите образ и подключите контейнер к сети Compose.

```
docker compose -p my-bank-app run --rm consul-init
docker build -t bank-gateway -f gateway/Dockerfile .
docker run --rm --name gateway --network my-bank-app_default -p 127.0.0.1:8081:8081 -e SPRING_CLOUD_CONSUL_HOST=consul -e SPRING_CLOUD_CONSUL_DISCOVERY_HOSTNAME=gateway bank-gateway
```

## Сервисы банка

Фронт передаёт пользовательский JWT через Gateway. 
Для межсервисных вызовов Accounts, Cash и Transfer получают собственные токены у Keycloak по Client Credentials.

- `GET /api/accounts/me` — получить профиль и остаток своего счёта
- `PUT /api/accounts/me` — изменить фамилию, имя и дату рождения
- `GET /api/accounts/recipients` — получить список получателей
- `POST /api/cash` — пополнить счёт или снять деньги
- `POST /api/transfers` — перевести деньги другому клиенту

## Страницы

- `GET /account` — личный кабинет с профилем, балансом и списком получателей
- `POST /account` — сохранить изменения профиля
- `POST /cash` — выполнить операцию с наличными
- `POST /transfer` — отправить перевод
