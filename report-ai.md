# Звіт про аналіз фото їжі мультимодальною моделлю (Spring AI) Food Rescue

**Дата перевірки:** 30.11.2026  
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

_Розділ заповнює Людина 2: запити й відповіді для `text/plain`, порожнього файлу, файлу понад 5 МБ, відсутнього поля `file` та запиту без токена._

### 6.3. Резервний результат і історія (Людина 3)

_Розділ заповнює Людина 3: відповідь із `fallback=true` при зупиненій Ollama, сторінки історії (`page`, `size`) і фільтр `fallback`._

## 7. Тести

Сервіс перевіряє `FoodPhotoAnalysisServiceImplTest` (Людина 1) із заглушкою `StubChatModel`, справжня модель у тестах не потрібна:

| Тест | Що перевіряє |
|---|---|
| `analyze_WhenModelReturnsJson_ShouldMapToRecordAndSendImage` | запис містить Record із відповіді моделі, `fallback=false`, запит до моделі має рівно одне вкладення `image/jpeg` |
| `analyze_WhenModelThrows_ShouldSaveFallback` | при винятку зберігається резервний результат із `fallback=true` |

`StubChatModel` — власна керована заглушка `ChatModel` (відповідь і помилка задаються з тесту, останній запит доступний для перевірки), а не Mockito-мок: мок без налаштованого `getOptions()` повертає `null`, і `ChatClient` падає ще до виклику. `StubChatModelConfiguration` реєструє її як `@Primary` бін і підключена в `@IntegrationTest`, тож контекст Spring лишається спільним для всіх інтеграційних тестів. `AnalysisTestSupport` дає тестам Людини 2 і 3 завантаження файлу та очищення таблиці перед кожним тестом.

Підсумок `./mvnw clean verify` (без запущеної моделі; частина з результатом Людини 1): `Tests run: 465, Failures: 0, Errors: 0` для тестів модулів і `Tests run: 13, Failures: 0, Errors: 0` для E2E (`*IT`), `BUILD SUCCESS`. Тести Людини 2 і 3 додаються до цього підсумку їхніми гілками.

## 8. Обмеження

Модель на CPU повільна: до хвилини на фото, тож перший запит після старту найдовший. Результат довідковий і не впливає на бізнес-правила, а остаточне рішення про придатність їжі приймає людина. Перевіряється заявлений клієнтом `Content-Type`, а не вміст файлу, тому підроблений файл дійде до моделі й завершиться резервним записом. Без запущеної Ollama кожен запис резервний: це очікувана відмовостійкість, а не помилка.
