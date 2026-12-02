# Media Portal CMS

Бэкенд мультиформатного медиапортала на Spring Boot.

## Технологии

- Java 21 и Spring Boot 4.0.8
- PostgreSQL для хранения контента и пользователей
- Redis для кеширования, счётчиков просмотров и рейтинга популярности
- Spring Security с аутентификацией через JWT
- Документация Swagger/OpenAPI

## Запуск через Docker Compose

Для запуска приложения, PostgreSQL и Redis необходим Docker с Docker Compose.
Выполните команду из папки `java_final`:

```bash
docker compose up --build -d
```

Приложение будет доступно на `http://localhost:8080`. Для просмотра логов:

```bash
docker compose logs -f app
```

Для остановки контейнеров без удаления данных PostgreSQL:

```bash
docker compose down
```

При первом запуске сервис `init-admin` создаёт администратора `admin` с учебным
паролем `admin-password`. Перед запуском можно задать `ADMIN_USERNAME` и
`ADMIN_PASSWORD` в окружении; для реального использования обязательно замените
учебный пароль и задайте собственный `JWT_SECRET` в настройках сервиса `app`.
При повторном запуске существующий администратор не изменяется. Если имя занято
обычным пользователем, инициализация завершится с ошибкой, не повышая его права.

## Тесты

Для запуска тестов локально нужны Java 21 и работающий Docker:

```bash
./mvnw test
```

Testcontainers запускает временные контейнеры PostgreSQL и, для тестов кеша и
аналитики, Redis. Интеграционные тесты отправляют запросы на настоящий
HTTP-сервер; для тестов регистрации Redis не требуется.

Для отдельного запуска unit-тестов и отчёта об их покрытии:

```bash
./mvnw -Punit-coverage verify
```

Отчёт JaCoCo: `target/site/jacoco-unit/index.html`. Он показывает покрытие
только от unit-тестов и включает все классы приложения.

## Документация

Swagger UI:

```text
http://localhost:8080/swagger-ui.html
```

OpenAPI JSON:

```text
http://localhost:8080/v3/api-docs
```

## Демонстрация работы в Swagger UI

Сначала запустите приложение через Docker Compose и откройте
`http://localhost:8080/swagger-ui.html`. Для отправки каждого запроса раскройте
нужный маршрут, нажмите **Try it out**, заполните данные и нажмите **Execute**.

1. **Зарегистрируйте пользователя** через `POST /api/auth/register`:

   ```json
   {
     "username": "demo-editor",
     "password": "password123"
   }
   ```

   Ожидается `201 Created` и ответ с `id` и `username`. Если имя уже занято,
   используйте другое; имя понадобится для входа.

2. **Войдите под администратором** через `POST /api/auth/login`. При запуске
   с настройками по умолчанию используйте `admin` и `admin-password`.
   Ожидается `200 OK` и ответ с полями `token` и `tokenType`. Скопируйте значение
   `token`, нажмите **Authorize** в верхней части Swagger UI и вставьте токен
   без префикса `Bearer `. После подтверждения запросы на управление контентом
   будут отправляться с токеном администратора. Зарегистрированный на первом
   шаге обычный пользователь может войти, но не может управлять контентом.

3. **Создайте статью** через `POST /api/content`:

   ```json
   {
     "type": "ARTICLE",
     "title": "Введение в Spring Boot",
     "text": "Текст статьи",
     "author": "Иван Иванов",
     "publicationDate": "2026-10-20"
   }
   ```

   Ожидается `201 Created` с данными статьи. Скопируйте её `id`: он понадобится
   в следующих запросах. Для видео и подкаста можно использовать примеры ниже.

4. **Получите контент.** Запрос `GET /api/content` вернёт список, а
   `GET /api/content/{id}` с ID статьи — её полные данные. Оба запроса должны
   вернуть `200 OK`. Список можно отфильтровать параметром `type=ARTICLE`.

5. **Измените статью** через `PUT /api/content/{id}`, указав её ID и полное тело:

   ```json
   {
     "type": "ARTICLE",
     "title": "Обновлённая статья",
     "text": "Новый текст",
     "author": "Иван Иванов",
     "publicationDate": "2026-10-20"
   }
   ```

   Ожидается `200 OK` и ответ с обновлёнными данными. Повторный
   `GET /api/content/{id}` должен вернуть новый заголовок и текст.

6. **Зарегистрируйте просмотры.** Дважды вызовите
   `POST /api/content/{id}/views` с ID статьи. Ответы `200 OK` содержат
   `totalViews`, который увеличивается с каждым запросом. Затем вызовите
   `GET /api/content/popular`: статья появится в рейтинге с двумя просмотрами,
   если до этого в текущем UTC-часе просмотров у неё не было.

7. **Удалите статью** через `DELETE /api/content/{id}`. Ожидается
   `204 No Content`; последующий `GET /api/content/{id}` должен вернуть `404`.
   Тестовый пользователь при этом останется в базе.

Для проверки ограничения доступа нажмите **Authorize → Logout** и попробуйте
создать статью через `POST /api/content`: ожидается `401 Unauthorized`.
Чтение контента и регистрация просмотров доступны без токена.
При входе с токеном обычного пользователя управление контентом вернёт `403`.

## Маршруты аутентификации

### Регистрация

```http
POST /api/auth/register
Content-Type: application/json
```

```json
{
  "username": "editor",
  "password": "password123"
}
```

Ответ имеет статус `201 Created` и содержит ID и имя нового пользователя:

```json
{
  "id": "7c7a5b12-7cbe-4a02-9c4d-65c0d3076a3e",
  "username": "editor"
}
```

### Вход

```http
POST /api/auth/login
Content-Type: application/json
```

```json
{
  "username": "editor",
  "password": "password123"
}
```

Используйте полученный токен для запросов на управление контентом:

```text
Authorization: Bearer <token>
```

По умолчанию токен действует один час. Срок можно изменить с помощью переменной
окружения `JWT_EXPIRATION_SECONDS` при настройке сервиса приложения.

## Маршруты для работы с контентом

| Метод | Маршрут | Доступ |
|---|---|---|
| `POST` | `/api/content` | Администратор |
| `GET` | `/api/content` | Публичный |
| `GET` | `/api/content/{id}` | Публичный |
| `PUT` | `/api/content/{id}` | Администратор |
| `DELETE` | `/api/content/{id}` | Администратор |
| `POST` | `/api/content/{id}/views` | Публичный |
| `GET` | `/api/content/popular` | Публичный |

Фильтрация списка по типу:

```text
GET /api/content?type=ARTICLE
GET /api/content?type=VIDEO
GET /api/content?type=PODCAST
```

### Статья

```json
{
  "type": "ARTICLE",
  "title": "Введение в Spring Boot",
  "text": "Текст статьи",
  "author": "Иван Иванов",
  "publicationDate": "2026-10-20"
}
```

### Видео

```json
{
  "type": "VIDEO",
  "title": "Урок по Spring Boot",
  "url": "https://example.com/video",
  "durationSeconds": 1200
}
```

### Подкаст

```json
{
  "type": "PODCAST",
  "title": "Подкаст о Java",
  "audioUrl": "https://example.com/podcast.mp3",
  "episodes": [
    {
      "number": 1,
      "title": "Введение",
      "durationSeconds": 1800
    }
  ]
}
```

`POST /api/content/{id}/views` увеличивает общий счётчик просмотров и обновляет
рейтинг текущего часа в Redis Sorted Set. `GET /api/content/popular` возвращает
наиболее просматриваемый контент за текущий час по UTC.
