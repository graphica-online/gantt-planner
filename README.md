# Gantt-планировщик

Веб-приложение для планирования проектов с диаграммой Ганта. Ядро на чистой Java, сервер на Spring Boot.

## Запуск

Нужна Java 21 или новее (`java -version`). Maven ставить не надо, он скачается сам (нужен интернет).

- Windows: `.\\mvnw.cmd spring-boot:run`
- macOS и Linux: `sh mvnw spring-boot:run`

Открыть http://localhost:8080. Остановить: Ctrl+C. Тесты: `.\\mvnw.cmd test` или `sh mvnw test`.

## Что сейчас работает

- Ядро и REST API (`/api/projects`).
- Страница на http://localhost:8080 — интерфейс. Проекты, сроки, связи и готовность считает и хранит только сервер; браузер отправляет запросы и показывает ответ. Локального расчёта в браузере нет: если сервер не отвечает, страница показывает ошибку и кнопку «Повторить».
- По умолчанию (`APP_STORAGE=memory`) данные живут в памяти сервера до перезапуска. С `APP_STORAGE=supabase` проекты, задачи, связи, описания, цвета, значки, обложки и история хранятся в Supabase, обложки — в приватном Storage.

## Что читать для защиты

1. `core/Task`, `core/LinkType` — данные задачи.
2. `core/Project` — все действия и правила.
3. `core/Scheduler` — расчёт дат (обход графа в глубину).
4. `core/WorkCalendar` — рабочие дни и праздники.
5. `web/ProjectController` — как запрос браузера превращается в действие ядра.

Всё ядро лежит в `src/main/java/online/graphica/gantt/core`.

## API

Каждый запрос к проектам несёт заголовок `X-Owner-Key` — случайную строку из 32–128 букв и цифр. Посетитель видит только проекты со своим ключом.

| Запрос | Что делает | Тело |
|---|---|---|
| GET, POST `/api/projects` | список, новый проект | `{"name":"Экзамен"}` |
| GET, PATCH, DELETE `/api/projects/{id}` | один проект | `{"workdaysOnly":true}` |
| POST `…/{id}/tasks` | новая задача | `{"name":"Код","start":"2026-12-23","duration":3}` |
| POST `…/{id}/tasks/preview` | предпросмотр без сохранения | как создание задачи |
| DELETE `…/tasks/{task}` | удалить | |
| PATCH `…/tasks/{task}` | описание, цвет, обложка и ссылки | JSON с нужными полями |
| PUT `…/tasks/{task}/name` | переименовать | `{"name":"Тесты"}` |
| PUT `…/tasks/{task}/start`, `/end` | даты | `{"date":"2026-12-28"}` |
| PUT `…/tasks/{task}/duration` | длительность | `{"days":5}` |
| PUT `…/tasks/{task}/progress` | готовность | `{"percent":40}` |
| PUT `…/tasks/{task}/done` | «Выполнено» | `{"done":true}` |
| POST `…/tasks/{task}/links` | добавить связь | `{"type":"AFTER","other":1}` или `WITH` |
| PUT `…/tasks/{task}/links` | заменить все связи | `{"type":"DATE","predecessors":[],"date":"2026-12-23"}` |
| DELETE `…/tasks/{task}/links/{other}` | убрать связь | |
| PUT `…/tasks/{task}/stage` | в этап / из этапа | `{"stageId":1}` или `{"stageId":null}` |
| PUT `…/tasks/{task}/position` | порядок строки: вверх-вниз внутри своего уровня | `{"beforeId":5}` или `{"beforeId":null}` |
| POST `…/{id}/copy` | копия проекта со всеми задачами | |
| GET `/api/workspace` | всё состояние посетителя | |
| POST `/api/workspace/undo`, `/redo` | отмена и повтор всей рабочей области | |
| GET `/api/calendar?year=2026` | праздники из Java `WorkCalendar` | |
| POST `/api/assets/upload` | одноразовая ссылка для обложки | `{"contentType":"image/webp","size":1234,"kind":"cover"}` |

## Постоянное хранилище

По умолчанию локальный запуск использует память, как раньше. Для постоянного хранения на Vercel:

1. Создайте проект Supabase и приватный bucket `gantt-private` (или задайте своё имя).
2. В переменных окружения Vercel укажите `APP_STORAGE=supabase`, `SUPABASE_DB_URL`, `SUPABASE_DB_USER`, `SUPABASE_DB_PASSWORD`, `SUPABASE_URL` и `SUPABASE_SERVICE_ROLE_KEY`. При необходимости задайте `SUPABASE_STORAGE_BUCKET`.
3. Перезапустите деплой. Миграции из `src/main/resources/db/migration` создадут таблицы автоматически.

`SUPABASE_DB_URL` — JDBC-адрес PostgreSQL, например `jdbc:postgresql://…`. Пароль базы и `SUPABASE_SERVICE_ROLE_KEY` не добавляйте в Git, HTML или сообщения браузеру. Браузер получает только короткоживущие подписанные ссылки Storage. Обложки сжимаются в WebP и загружаются напрямую в Storage; в Postgres записываются только метаданные.

Без `APP_STORAGE=supabase` проекты и задачи хранятся в памяти сервера и пропадают после перезапуска (на Vercel — ещё и после простоя контейнера). Для постоянного хранения нужен Supabase.
