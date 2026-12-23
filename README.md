# Gantt-планировщик

Веб-приложение для планирования проектов с диаграммой Ганта. Ядро на чистой Java, сервер на Spring Boot.

## Запуск
Нужна Java 21 или новее (`java -version`). Maven ставить не надо, он скачается сам (нужен интернет).

- Windows: `.\mvnw.cmd spring-boot:run`
- macOS и Linux: `sh mvnw spring-boot:run`

Открыть http://localhost:8080. Остановить: Ctrl+C. Тесты: `.\mvnw.cmd test` или `sh mvnw test`.

## Что сейчас работает
- Ядро и REST API (`/api/projects`), всё проверено тестами.
- Страница на http://localhost:8080 — прототип интерфейса. **С сервером он пока не связан**:
  считает сроки сам и хранит данные в браузере.
- Сервер держит проекты в памяти: после перезапуска они пропадают. Базы данных пока нет.

## Что читать к защите
1. `core/Task`, `core/LinkType` — данные задачи.
2. `core/Project` — все действия и правила.
3. `core/Scheduler` — расчёт дат (обход графа в глубину).
4. `core/WorkCalendar` — рабочие дни и праздники.
5. `web/ProjectController` — как запрос браузера превращается в действие ядра.

Всё лежит в `src/main/java/online/graphica/gantt`.

## API
Каждый запрос несёт заголовок `X-Owner-Key` — случайную строку из 32–128 букв и цифр.
Посетитель видит только проекты со своим ключом.

| Запрос | Что делает | Тело |
|---|---|---|
| GET, POST `/api/projects` | список, новый проект | `{"name":"Экзамен"}` |
| GET, PATCH, DELETE `/api/projects/{id}` | один проект | `{"workdaysOnly":true}` |
| POST `…/{id}/tasks` | новая задача | `{"name":"Код","start":"2026-12-23","duration":3}` |
| DELETE `…/tasks/{task}` | удалить | |
| PUT `…/tasks/{task}/name` | переименовать | `{"name":"Тесты"}` |
| PUT `…/tasks/{task}/start`, `/end` | даты | `{"date":"2026-12-28"}` |
| PUT `…/tasks/{task}/duration` | длительность | `{"days":5}` |
| PUT `…/tasks/{task}/progress` | готовность | `{"percent":40}` |
| PUT `…/tasks/{task}/done` | «Выполнено» | `{"done":true}` |
| POST `…/tasks/{task}/links` | связь | `{"type":"AFTER","other":1}` или `WITH` |
| DELETE `…/tasks/{task}/links/{other}` | убрать связь | |
| PUT `…/tasks/{task}/stage` | в этап / из этапа | `{"stageId":1}` или `{"stageId":null}` |
