# Звіт про аналіз фото їжі мультимодальною моделлю (Spring AI) Food Rescue

**Дати перевірки:** 30.11–02.12.2026  
**Проєкт:** Food Rescue (Spring Boot 4.1.1, Java 25, Spring Modulith, Spring AI 2.0.0)

## 1. Що зроблено

Донор завантажує фото партії їжі, а модель визначає категорію (`PREPARED_MEAL`, `BAKERY`, `VEGETABLES`, `GROCERY`), стан (`GOOD`, `DOUBTFUL`, `UNFIT`) і дає короткий висновок українською. Кожен результат зберігається в таблиці `analysis_history`, тож історію можна переглянути пізніше; саме зображення в базі не зберігається. Результат довідковий і не впливає на бізнес-правила лотів.

Модель має бути мультимодальною, тобто приймати зображення. Обрано `gemma3:4b`: вона працює локально в Ollama без ключів і платних сервісів. Модель `llama3.2` для цього не годиться: вона зображень не приймає, і Ollama відповідає помилкою `400`.

Запуск Ollama (Docker Desktop має працювати), потім застосунок:

```
docker run -d --name ollama -v ollama:/root/.ollama -p 11434:11434 ollama/ollama
docker exec ollama ollama pull gemma3:4b
./mvnw spring-boot:run
```

Завантаження моделі займає кілька хвилин (близько 3,3 ГБ). Без запущеної Ollama застосунок і всі тести працюють: аналіз завершується резервним результатом (розділ 5).

## 2. Розподіл задач у команді

| | Людина 1 | Людина 2 | Людина 3 |
|---|---|---|---|
| **Код** | Спільна частина: `pom.xml`, `application.properties`, `FoodPhotoAnalysis`, `AnalysisHistory`, `AnalysisHistoryRepository`, `AnalysisResponse`, `AiClientConfiguration`, `FoodPhotoAnalysisService` і `FoodPhotoAnalysisServiceImpl` | `AnalysisUploadController`, `InvalidImageException` | `AnalysisHistoryController` |
| **Тести** | `StubChatModel`, `StubChatModelConfiguration`, `AnalysisTestSupport`, `FoodPhotoAnalysisServiceImplTest` | `AnalysisUploadIntegrationTest` | `AnalysisFlowIntegrationTest`, `AnalysisHistoryIntegrationTest` |
| **Ручна перевірка** | Справжня модель, успішний аналіз (розділ 6.1) | Помилки завантаження (розділ 6.2) | Резервний результат й історія (розділ 6.3) |
| **Звіт** | Розділи 1-5, 6.1, 7 (частково) і 8; збирає весь файл | Розділ 6.2 | Розділ 6.3 |

## 3. Налаштування

**Залежності** (`pom.xml`): `spring-ai-bom` версії `2.0.0` імпортується в `dependencyManagement` (властивість `spring-ai.version`), а стартер `spring-ai-starter-model-ollama` додано без версії. Він створює бін `ChatModel` для Ollama і `ChatClient.Builder`.

**`application.properties`:**

```
spring.ai.ollama.base-url=http://localhost:11434
spring.ai.ollama.chat.model=gemma3:4b
spring.ai.ollama.chat.temperature=0.2
spring.ai.retry.max-attempts=0
spring.http.clients.read-timeout=120s
spring.servlet.multipart.max-file-size=5MB
spring.servlet.multipart.max-request-size=6MB
```

- `temperature=0.2` робить відповіді стабільнішими: потрібна класифікація, а не творчість.
- `spring.ai.retry.max-attempts=0` вимикає повтори Spring AI. За замовчуванням невдалий виклик повторюється з паузами, і без Ollama запит тривав би хвилини, поки не спрацює резервний результат; тепер відмова фіксується одразу.
- `spring.http.clients.read-timeout=120s` обмежує очікування відповіді моделі: аналіз на CPU триває до хвилини, а завислий виклик не має блокувати потік довше за дві хвилини.
- Ліміти `5MB` і `6MB` відхиляють завеликий файл ще до контролера (`413`). Адресу Ollama можна змінити змінною `SPRING_AI_OLLAMA_BASE_URL`.

**`AiClientConfiguration`** створює один спільний `ChatClient` із системним промптом через `ChatClient.Builder`:

```java
@Configuration(proxyBeanMethods = false)
public class AiClientConfiguration {

    @Bean
    public ChatClient foodPhotoChatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem("""
                        Ви є асистентом платформи, що передає придатні надлишки їжі благодійникам.
                        Аналізуйте фото партії їжі та відповідайте лише структурованими даними українською мовою.
                        """)
                .build();
    }
}
```

Клієнт створюється один раз, а не на кожен запит; системний промпт задає роль, а інструкція щодо поточного фото передається в запиті сервісу.

## 4. Сутність і репозиторій

Результат моделі описує запис `FoodPhotoAnalysis(String category, String condition, String summary)`. Сутність `AnalysisHistory` (таблиця `analysis_history`) має поля:

| Поле | Призначення |
|---|---|
| `id` | `Long`, генерується послідовністю |
| `fileName`, `contentType` | назва й заявлений тип завантаженого файлу |
| `result` | Record `FoodPhotoAnalysis`, що зберігається як JSON |
| `fallback` | `true`, якщо замість відповіді моделі збережено резервний результат |
| `processingTimeMs` | скільки мілісекунд тривав аналіз |
| `createdAt` | коли запис створено (UTC) |

Два «часи» мають різний зміст: `processingTimeMs` вимірює тривалість виклику моделі (скільки користувач чекав), а `createdAt` фіксує момент створення запису. Обидва беруться з `Clock` (`appClock`), а не з системного годинника напряму.

Колонка `result` позначена `@JdbcTypeCode(SqlTypes.JSON)`: Hibernate сам перетворює Record у JSON і назад, на H2 це текстовий JSON, на PostgreSQL тип `jsonb`; окрема таблиця для трьох полів не потрібна.

`AnalysisHistoryRepository` додає до `JpaRepository` метод `Page<AnalysisHistory> findByFallback(boolean fallback, Pageable pageable)` для фільтра історії. `AnalysisResponse` — Record відповіді API (`id`, `fileName`, `contentType`, `result`, `fallback`, `processingTimeMs`, `createdAt`), який будується з сутності методом `from`.

## 5. Сервіс

`FoodPhotoAnalysisServiceImpl.analyze` будує запит до моделі: текст інструкції і зображення з його MIME-типом, а відповідь одразу перетворюється на Record:

```java
result = chatClient.prompt()
        .user(user -> user
                .text(PROMPT)
                .media(MimeType.valueOf(contentType), image))
        .call()
        .entity(FoodPhotoAnalysis.class);
```

`.media(...)` додає зображення до повідомлення користувача, а `.entity(FoodPhotoAnalysis.class)` просить модель відповісти JSON потрібної форми й розбирає його в Record; відповідь не доводиться розбирати вручну.

Виклик моделі довгий і може впасти (Ollama вимкнена, тайм-аут, відповідь не JSON), тому будь-який виняток перехоплюється й замість `500` зберігається резервний результат:

| Поле | Резервне значення |
|---|---|
| `category` | `UNCLASSIFIED` |
| `condition` | `UNKNOWN` |
| `summary` | «Автоматичний аналіз недоступний, потрібна перевірка людиною» |

Запис отримує `fallback=true` і так само потрапляє в базу, а користувач бачить успішну відповідь із ознакою резерву. Помилку записано в журнал рівнем `WARN`. Метод `analyze` свідомо не `@Transactional`: виклик моделі триває до хвилини, і транзакція з'єднання з базою весь цей час не тримається; зберігається лише готовий запис. Метод `history` повертає сторінку записів: усі, а за параметра `fallback` лише резервні або лише справжні.

## 6. Ендпоінти й приклади

| Метод і шлях | Параметри | Відповіді |
|---|---|---|
| `POST /api/v1/analyses` | `multipart/form-data`, поле `file` (JPEG або PNG до 5 МБ) | `201` аналіз (зокрема резервний), `422` формат, порожній файл або назва, `400` немає поля `file`, `413` завеликий файл, `401` без токена |
| `GET /api/v1/analyses` | `page`, `size` (за замовчуванням 10), `sort` (за замовчуванням `createdAt`, нові першими), `fallback=true` або `false` | `200` сторінка історії (`content`, `page`), `401` без токена |

Усі команди мають вигляд (`-m 300`, бо один аналіз на CPU триває до хвилини; пароль береться зі змінної `DONOR_PASSWORD`):

```
$TOKEN = (curl.exe -s -X POST http://localhost:8080/api/v1/auth/login -H "Content-Type: application/json" -d "{\"username\":\"donor1\",\"password\":\"$env:DONOR_PASSWORD\"}" | ConvertFrom-Json).accessToken
curl.exe -i -m 300 -H "Authorization: Bearer $TOKEN" -F "file=@croissants.jpg;type=image/jpeg" http://localhost:8080/api/v1/analyses
```

### 6.1. Успішний аналіз (справжня модель)

Завантажено три різні фото (`gemma3:4b` в Ollama, Docker, CPU). Усі відповіді `201`, `fallback=false`:

| Файл | Відповідь `result` | `processingTimeMs` |
|---|---|---|
| `croissants.jpg` | `BAKERY`, `GOOD`, «Свіжі круасани, придатні для подальшого розподілу.» | 61489 |
| `apples.jpg` | `GROCERY`, `GOOD`, «Повна партія свіжих яблук, придатних до вживання.» | 61780 |
| `baguette.jpg` | `BAKERY`, `GOOD`, «Багет у відмінному стані, придатний для подальшого використання.» | 51902 |

Повна відповідь для `croissants.jpg`:

```json
{
  "id": 1,
  "fileName": "croissants.jpg",
  "contentType": "image/jpeg",
  "result": {
    "category": "BAKERY",
    "condition": "GOOD",
    "summary": "Свіжі круасани, придатні для подальшого розподілу."
  },
  "fallback": false,
  "processingTimeMs": 61489,
  "createdAt": "2026-11-30T12:02:42.873880900Z"
}
```

Для `apples.jpg`:

```json
{
  "id": 3,
  "fileName": "apples.jpg",
  "contentType": "image/jpeg",
  "result": {
    "category": "GROCERY",
    "condition": "GOOD",
    "summary": "Повна партія свіжих яблук, придатних до вживання."
  },
  "fallback": false,
  "processingTimeMs": 61780,
  "createdAt": "2026-11-30T12:03:44.874913700Z"
}
```

Для `baguette.jpg`:

```json
{
  "id": 4,
  "fileName": "baguette.jpg",
  "contentType": "image/jpeg",
  "result": {
    "category": "BAKERY",
    "condition": "GOOD",
    "summary": "Багет у відмінному стані, придатний для подальшого використання."
  },
  "fallback": false,
  "processingTimeMs": 51902,
  "createdAt": "2026-11-30T12:04:36.899063500Z"
}
```

Аналіз одного фото на CPU триває 52-62 секунди. Яблука модель віднесла до `GROCERY`, а не до `VEGETABLES`: категорію визначає модель, тому відповідь довідкова.

### 6.2. Помилки завантаження (Людина 2)

Перевірку виконано 01.12.2026 через `curl` на локальному сервері з портом `18083`. `$TOKEN` — JWT користувача `donor1`; `empty.jpg` — порожній файл, `large.jpg` має розмір 5 МіБ + 1 байт. Нижче наведено фактичні HTTP-коди та JSON-відповіді.

**Недозволений формат:**

```bash
curl -i -m 30 -H "Authorization: Bearer $TOKEN" \
  -F 'file=@note.txt;type=text/plain' http://localhost:18083/api/v1/analyses
```

```text
HTTP 422
{"detail":"Дозволені формати зображення: image/jpeg, image/png","instance":"/api/v1/analyses","status":422,"title":"Порушено бізнес-правило","type":"https://api.foodrescue.local/errors/business-rule"}
```

**Порожній файл:**

```bash
curl -i -m 30 -H "Authorization: Bearer $TOKEN" \
  -F 'file=@empty.jpg;type=image/jpeg' http://localhost:18083/api/v1/analyses
```

```text
HTTP 422
{"detail":"Файл порожній","instance":"/api/v1/analyses","status":422,"title":"Порушено бізнес-правило","type":"https://api.foodrescue.local/errors/business-rule"}
```

**Перевищення ліміту розміру:**

```bash
curl -i -m 30 -H "Authorization: Bearer $TOKEN" \
  -F 'file=@large.jpg;type=image/jpeg' http://localhost:18083/api/v1/analyses
```

```text
HTTP 413
{"detail":"Maximum upload size exceeded","instance":"/api/v1/analyses","status":413,"title":"Content Too Large"}
```

**Відсутнє поле `file`:**

```bash
curl -i -m 30 -H "Authorization: Bearer $TOKEN" \
  -F 'x=1' http://localhost:18083/api/v1/analyses
```

```text
HTTP 400
{"detail":"Required part 'file' is not present.","instance":"/api/v1/analyses","status":400,"title":"Bad Request"}
```

**Запит без токена:**

```bash
curl -i -m 30 -F 'file=@note.txt;filename=bread.jpg;type=image/jpeg' \
  http://localhost:18083/api/v1/analyses
```

```text
HTTP 401
{"type":"https://api.foodrescue.local/errors/unauthorized","title":"Не автентифіковано","status":401,"detail":"Потрібна автентифікація","instance":"/api/v1/analyses"}
```

Після всіх п'яти відхилених запитів виконано перевірку історії:

```bash
curl -H "Authorization: Bearer $TOKEN" http://localhost:18083/api/v1/analyses
```

```json
{"content":[],"page":{"size":10,"number":0,"totalElements":0,"totalPages":0}}
```

Відхилені запити не створюють історії та не викликають модель. Ліміт розміру (`413`) перевірено на запущеному HTTP-сервері, бо multipart-helper MockMvc його не застосовує.

### 6.3. Резервний результат і історія (Людина 3)

Перевірку виконано 02.12.2026 у Windows PowerShell 5.1 на локальному сервері з портом `8080`. Ollama з `gemma3:4b` працювала локально у Windows. Для коректного відображення українського тексту в консолі встановлено UTF-8:

```powershell
chcp 65001
[Console]::InputEncoding = [System.Text.Encoding]::UTF8
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8
$env:JAVA_TOOL_OPTIONS = "-Dfile.encoding=UTF-8"
```

`$TOKEN` — JWT користувача `donor1`. У цьому запуску створено три успішні записи (`croissants.jpg`, `apples.jpg`, `baguette.jpg`), усі з HTTP `201` та `fallback=false`. Час обробки становив 18304, 7100 і 5760 мс відповідно. Під час повторного завантаження круасанів після вибору Quit у системному треї Ollama ще відповідала, тому створено четвертий успішний запис:

```powershell
curl.exe -i -m 300 -H "Authorization: Bearer $TOKEN" -F "file=@croissants.jpg;type=image/jpeg" http://localhost:8080/api/v1/analyses
```

```text
HTTP 201
{"id":4,"fileName":"croissants.jpg","contentType":"image/jpeg","result":{"category":"BAKERY","condition":"GOOD","summary":"Свіжі круасани, придатні для передачі благодійникам."},"fallback":false,"processingTimeMs":3988,"createdAt":"2026-12-02T09:29:25.809322500Z"}
```

**Перша сторінка історії:**

```powershell
curl.exe -i -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/analyses?size=2&page=0"
```

```text
HTTP 200
{"content":[{"id":4,"fileName":"croissants.jpg","contentType":"image/jpeg","result":{"category":"BAKERY","condition":"GOOD","summary":"Свіжі круасани, придатні для передачі благодійникам."},"fallback":false,"processingTimeMs":3988,"createdAt":"2026-12-02T09:29:25.809323Z"},{"id":3,"fileName":"baguette.jpg","contentType":"image/jpeg","result":{"category":"BAKERY","condition":"GOOD","summary":"Свіжий багет, придатний до споживання."},"fallback":false,"processingTimeMs":5760,"createdAt":"2026-12-02T09:28:42.477569Z"}],"page":{"size":2,"number":0,"totalElements":4,"totalPages":2}}
```

**Друга сторінка історії:**

```powershell
curl.exe -i -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/analyses?size=2&page=1"
```

```text
HTTP 200
{"content":[{"id":2,"fileName":"apples.jpg","contentType":"image/jpeg","result":{"category":"GROCERY","condition":"GOOD","summary":"Дві свіжі яблука, придатні для передачі благодійникам."},"fallback":false,"processingTimeMs":7100,"createdAt":"2026-12-02T09:28:30.812337Z"},{"id":1,"fileName":"croissants.jpg","contentType":"image/jpeg","result":{"category":"BAKERY","condition":"GOOD","summary":"Свіжі круасани, придатні для передачі благодійникам."},"fallback":false,"processingTimeMs":18304,"createdAt":"2026-12-02T09:28:05.582962Z"}],"page":{"size":2,"number":1,"totalElements":4,"totalPages":2}}
```

Історія містить чотири записи, по два на сторінці. Записи повертаються від найновіших до найстаріших (ID 4, 3, 2, 1).

**Фільтрація резервних результатів до примусової зупинки Ollama:**

```powershell
curl.exe -i -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/analyses?fallback=true"
```

```text
HTTP 200
{"content":[],"page":{"size":10,"number":0,"totalElements":0,"totalPages":0}}
```

**Фільтрація успішних результатів:**

```powershell
curl.exe -i -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/analyses?fallback=false"
```

```text
HTTP 200
{"content":[{"id":4,"fileName":"croissants.jpg","contentType":"image/jpeg","result":{"category":"BAKERY","condition":"GOOD","summary":"Свіжі круасани, придатні для передачі благодійникам."},"fallback":false,"processingTimeMs":3988,"createdAt":"2026-12-02T09:29:25.809323Z"},{"id":3,"fileName":"baguette.jpg","contentType":"image/jpeg","result":{"category":"BAKERY","condition":"GOOD","summary":"Свіжий багет, придатний до споживання."},"fallback":false,"processingTimeMs":5760,"createdAt":"2026-12-02T09:28:42.477569Z"},{"id":2,"fileName":"apples.jpg","contentType":"image/jpeg","result":{"category":"GROCERY","condition":"GOOD","summary":"Дві свіжі яблука, придатні для передачі благодійникам."},"fallback":false,"processingTimeMs":7100,"createdAt":"2026-12-02T09:28:30.812337Z"},{"id":1,"fileName":"croissants.jpg","contentType":"image/jpeg","result":{"category":"BAKERY","condition":"GOOD","summary":"Свіжі круасани, придатні для передачі благодійникам."},"fallback":false,"processingTimeMs":18304,"createdAt":"2026-12-02T09:28:05.582962Z"}],"page":{"size":10,"number":0,"totalElements":4,"totalPages":1}}
```

На момент цих запитів резервних записів не було: `fallback=true` повернув порожню сторінку, а `fallback=false` — усі чотири успішні записи.

**Перевірка недоступності Ollama:**

```powershell
Get-Process ollama* -ErrorAction SilentlyContinue | Stop-Process -Force
curl.exe http://localhost:11434/api/tags
```

```text
curl: (7) Failed to connect to localhost:11434 after 1 ms: Could not connect to server
```

Недоступність локального сервера моделі підтверджено. Застосунок не перезапускали, щоб зберегти попередні записи історії.

**Завантаження фото після зупинки Ollama:**

```powershell
curl.exe -i -m 300 -H "Authorization: Bearer $TOKEN" -F "file=@croissants.jpg;type=image/jpeg" http://localhost:8080/api/v1/analyses
```

```text
HTTP 201
{"id":5,"fileName":"croissants.jpg","contentType":"image/jpeg","result":{"category":"UNCLASSIFIED","condition":"UNKNOWN","summary":"Автоматичний аналіз недоступний, потрібна перевірка людиною"},"fallback":true,"processingTimeMs":15,"createdAt":"2026-12-02T09:41:03.625420Z"}
```

Застосунок повернув HTTP `201`, сформував резервний результат із `fallback=true` за 15 мс та створив запис з ID 5, хоча сервер моделі був недоступний.

**Фільтрація резервних результатів після зупинки Ollama:**

```powershell
curl.exe -i -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/analyses?fallback=true"
```

```text
HTTP 200
{"content":[{"id":5,"fileName":"croissants.jpg","contentType":"image/jpeg","result":{"category":"UNCLASSIFIED","condition":"UNKNOWN","summary":"Автоматичний аналіз недоступний, потрібна перевірка людиною"},"fallback":true,"processingTimeMs":15,"createdAt":"2026-12-02T09:41:03.625420Z"}],"page":{"size":10,"number":0,"totalElements":1,"totalPages":1}}
```

Історія повернула саме збережений резервний запис (ID 5). До його створення перевірено пагінацію чотирьох успішних записів та фільтрацію `fallback=false`; після створення резервного запису підтверджено, що `fallback=true` повертає один запис. Отже, ручну перевірку резервного механізму, пагінації, сортування та фільтрації завершено успішно.

## 7. Тести

Сервіс перевіряє `FoodPhotoAnalysisServiceImplTest` (Людина 1) із заглушкою `StubChatModel`, справжня модель у тестах не потрібна:

| Тест | Що перевіряє |
|---|---|
| `analyze_WhenModelReturnsJson_ShouldMapToRecordAndSendImage` | запис містить Record із відповіді моделі, `fallback=false`, запит до моделі має рівно одне вкладення `image/jpeg` |
| `analyze_WhenModelThrows_ShouldSaveFallback` | при винятку зберігається резервний результат із `fallback=true` |

Валідацію перевіряє `AnalysisUploadIntegrationTest` (Людина 2):

| Тест | Що перевіряє |
|---|---|
| `upload_WhenNotImage_ShouldRejectAndKeepHistoryEmpty` | `text/plain` → `422` |
| `upload_WhenEmptyFile_ShouldRejectAndKeepHistoryEmpty` | порожній файл → `422` |
| `upload_WhenFileNameTooLong_ShouldRejectAndKeepHistoryEmpty` | назва з 256 символів → `422` |
| `upload_WhenFilePartMissing_ShouldRejectAndKeepHistoryEmpty` | відсутнє поле `file` → `400` |
| `upload_WhenAnonymous_ShouldRejectAndKeepHistoryEmpty` | запит без автентифікації → `401` |

Усі тести завантаження також перевіряють формат `ProblemDetail` і відсутність записів історії після відхиленого запиту.

Наскрізний аналіз перевіряє `AnalysisFlowIntegrationTest` (Людина 3):

| Тест | Що перевіряє |
|---|---|
| `upload_WhenModelAnswers_ShouldPersistAnalysis` | HTTP `201`, структурована відповідь, `fallback=false` та збереження всіх полів у БД |
| `upload_WhenModelFails_ShouldPersistFallback` | виняток моделі → HTTP `201`, `fallback=true` та збереження резервного результату в БД |
| `upload_WhenModelReturnsNotJson_ShouldPersistFallback` | некоректна JSON-відповідь моделі → HTTP `201` і резервний запис у БД |

Історію перевіряє `AnalysisHistoryIntegrationTest` (Людина 3):

| Тест | Що перевіряє |
|---|---|
| `history_WhenPaged_ShouldReturnRequestedPageNewestFirst` | HTTP `200`, дві сторінки по два записи, сортування від найновіших і метадані пагінації |
| `history_WhenFilteredByFallback_ShouldReturnMatchingAnalyses` | HTTP `200`, фільтри `fallback=true` та `fallback=false` повертають відповідні записи |
| `history_WhenAnonymous_ShouldReturnUnauthorized` | запит без автентифікації → HTTP `401` |

`StubChatModel` — власна керована заглушка `ChatModel` (відповідь і помилка задаються з тесту, останній запит доступний для перевірки), а не Mockito-мок: мок без налаштованого `getOptions()` повертає `null`, і `ChatClient` падає ще до виклику. `StubChatModelConfiguration` реєструє її як `@Primary` бін і підключена в `@IntegrationTest`, тож контекст Spring лишається спільним для всіх інтеграційних тестів. `AnalysisTestSupport` дає тестам Людини 2 і 3 завантаження файлу та очищення таблиці перед кожним тестом.

Підсумок `./mvnw verify` (01.12.2026): **BUILD SUCCESS**, **476 тестів Surefire та 13 тестів Failsafe, разом 489**, 0 failures, 0 errors, 0 skipped. `ModulesTest` також пройшов; справжня Ollama тестам не потрібна.

## 8. Обмеження

Модель на CPU повільна: до хвилини на фото, тож перший запит після старту найдовший. Результат довідковий і не впливає на бізнес-правила, а остаточне рішення про придатність їжі приймає людина. Перевіряється заявлений клієнтом `Content-Type`, а не вміст файлу, тому підроблений файл дійде до моделі й завершиться резервним записом. Без запущеної Ollama кожен запис резервний: це очікувана відмовостійкість, а не помилка.
