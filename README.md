# Food Rescue

## 1. Що це за проєкт

Food Rescue — REST API платформи, що допомагає не викидати їжу. Донор публікує лот із залишками їжі, координатор фонду призначає пункт приймання, волонтер резервує, забирає й доставляє лот до заздалегідь визначеного пункту, де отримання підтверджують кодом. Дані зберігаються в базі H2 (в пам'яті) через Spring Data JPA. Планувальника поки що немає.

## 2. Як запустити й перевірити

Потрібні Java 25 і Maven Wrapper (лежить у репозиторії).

1. Один раз скопіюйте `.env.example` у `.env` і підставте свої значення: `JWT_SECRET` (не коротший за 32 байти) і паролі `DEMO_PASSWORD_*` демо-акаунтів. Без цих змінних застосунок не стартує. Файл `.env` є в `.gitignore`.
2. Запустіть застосунок із кореня проєкту (звідси читається `.env`):

```
./mvnw test                  # усі тести, серед них ModulesTest (verify() меж модулів); потрібен запущений Docker
./mvnw spring-boot:run       # запуск застосунку на http://localhost:8080 (у PowerShell: .\mvnw.cmd spring-boot:run)
```

3. Відкрийте http://localhost:8080 і увійдіть як `donor1`, `volunteer1`, `coordinator1` або `admin1` з паролем зі свого `.env`. Swagger UI: http://localhost:8080/swagger-ui/index.html.

Тимчасовий доступ ззовні для демонстрації (без Docker): один раз встановіть ngrok (у Windows `winget install ngrok.ngrok`, потім `ngrok update`) і додайте токен свого акаунта (`ngrok config add-authtoken <токен>`), а застосунок запустіть так, щоб він враховував заголовки проксі (інакше перенаправлення за тунелем підуть на `http://`):

```
./mvnw spring-boot:run "-Dspring-boot.run.arguments=--server.forward-headers-strategy=native"
```

У другому вікні виконайте `ngrok http 8080`. Публічна HTTPS-адреса з'явиться в рядку `Forwarding` і працює, поки відкриті обидва вікна. Запуск у Docker описано в розділі 14.

При старті застосунок сам створює в базі демо-лоти й демо-волонтера з фіксованими id (див. `DemoData` і `VolunteerDemoData`). База в пам'яті: після перезапуску вона порожня, демо-дані створюються заново.

## 3. Модулі й правила залежностей

Кожен пакет першого рівня в `com.example.foodrescue` — окремий модуль Spring Modulith. Кордони між ними перевіряє `ModulesTest` (`ApplicationModules.verify()`).

| Модуль | Що в ньому |
|--------|------------|
| `common` | Спільне ядро: лот і його статуси, лот і його позиції як JPA-сутності, репозиторії лотів, історія переходів, спільні винятки, глобальний обробник помилок, інфраструктура (`Clock`), демо-дані |
| `lot` | БК-1: публікація лоту, власність, скарги на якість, премодерація, статистика донора |
| `organization` | Організації (донори й фонди), верифікація, порт `OrganizationAccess` |
| `volunteer` | БК-2: волонтери та резервування |
| `delivery` | БК-3: передача, доставка, підтвердження; публікує подію `DeliveryFinishedEvent` |

Дозволені залежності:

```
lot        ──►  common
volunteer  ──►  common
volunteer  ──►  delivery     (сутність `DestinationPoint`, її репозиторій, виняток, подія)
delivery   ──►  common
lot        ──►  delivery     (лише подія та `DeliveryOutcome`)
lot        ──►  organization (публічний API `OrganizationService` для web-сторінок)
organization ──► common      (реалізує порт `OrganizationAccess`)
```

Правила:

- `delivery` не імпортує `lot` і `volunteer`; `lot` і `volunteer` не імпортують один одного — інакше виникає цикл модулів.
- У `common` немає підпакетів: клас, яким користуються інші модулі, лежить прямо в `common`.
- Прямі виклики між бізнес-модулями замінюються подією.
- Компоненти взаємодіють через інтерфейси; залежності впроваджуються лише через конструктор.

## 4. Матриця переходів станів лоту

`✓` — перехід дозволений. Порожня клітинка — заборонений. Джерело істини — метод `LotStatus.canTransitionTo`; перевірку виконує `LotStatusChanger` (єдине місце в проєкті). Недозволений перехід дає `InvalidLotStateException` → HTTP 409 у форматі `ProblemDetail`.

| з \ до | DRAFT | PENDING_MODERATION | PUBLISHED | RESERVED | PICKED_UP | DELIVERED | CONFIRMED | DISPUTED | EXPIRED | CANCELLED | FAILED |
|---|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| **DRAFT** |  | ✓ | ✓ |  |  |  |  |  |  | ✓ |  |
| **PENDING_MODERATION** | ✓ |  | ✓ |  |  |  |  |  |  | ✓ |  |
| **PUBLISHED** |  |  |  | ✓ |  |  |  |  | ✓ | ✓ |  |
| **RESERVED** |  |  | ✓ |  | ✓ |  |  |  |  |  |  |
| **PICKED_UP** |  |  |  |  |  | ✓ |  |  |  |  | ✓ |
| **DELIVERED** |  |  |  |  |  |  | ✓ | ✓ |  |  |  |
| **CONFIRMED** |  |  |  |  |  |  |  |  |  |  |  |
| **DISPUTED** |  |  |  |  |  |  |  |  |  |  |  |
| **EXPIRED** |  |  |  |  |  |  |  |  |  |  |  |
| **CANCELLED** |  |  |  |  |  |  |  |  |  |  |  |
| **FAILED** |  |  |  |  |  |  |  |  |  |  |  |

`CONFIRMED`, `DISPUTED`, `EXPIRED`, `CANCELLED`, `FAILED` — кінцеві стани. Прострочені лоти переходять у `EXPIRED`, а прострочені доставки — у `FAILED` через відповідні заплановані задачі.

## 5. Бізнес-правила

HTTP-статуси помилок: **404** — не знайдено, **409** — дублікат, конфлікт або недозволений перехід стану, **422** — порушення бізнес-правила, **403** — дію заборонено. Усі помилки повертаються як `ProblemDetail`.

### 5.1. БК-1: публікація лоту (модуль `lot`)

| # | Правило | Виняток | HTTP |
|---|---------|---------|------|
| 1.1 | `pickupTo` пізніше за `pickupFrom`, `pickupFrom` у майбутньому, вікно не коротше за мінімум для категорії (стратегія `PickupWindowStrategy`). Діє і при створенні, і при оновленні | `InvalidPickupWindowException` | 422 |
| 1.2 | Оновлення (`PUT`) дозволене лише для лота в стані `DRAFT`. Позиції лота при цьому замінюються цілком | `LotNotDraftException` | 409 |
| 1.3 | Публікація: `DRAFT` → `PUBLISHED` і виставляється `publishedAt`. Якщо в донора не менше 5 лотів і скасовано понад 20%, лот іде в `PENDING_MODERATION`, а `publishedAt` не виставляється | `InvalidLotStateException` | 409 |
| 1.4 | Скасування дозволене зі станів `DRAFT`, `PENDING_MODERATION`, `PUBLISHED`. З `RESERVED` і далі заборонене | `InvalidLotStateException` | 409 |
| 1.5 | Видалення лота (`DELETE`) і будь-яка зміна його позицій (додати, змінити, видалити) дозволені лише в стані `DRAFT` | `LotNotDraftException` | 409 |
| | Лот не існує | `LotNotFoundException` | 404 |
| | Позиція не існує в цьому лоті (зокрема належить іншому лоту) | `FoodItemNotFoundException` | 404 |

Рішення модератора (`approve`): `approved = true` веде в `PUBLISHED` і виставляє `publishedAt`, `approved = false` повертає лот у `DRAFT`. Недозволений перехід за матрицею дає `InvalidLotStateException` (409).

Поріг скасувань рахується лише за лотами того самого донора: 1 скасований з 5 це рівно 20%, тому лот публікується, а 2 з 5 це вже модерація. Менше 5 лотів у донора скасування не враховуються взагалі.

Статистика донора (`DonorStatsService.recordOutcome`) не має власних ендпоінтів: лічильники `confirmedLots` і `disputedLots` оновлюються після події про завершену доставку (розділ 7) атомарним `UPDATE ... SET x = x + 1`. Якщо запису донора ще немає, він створюється і `UPDATE` повторюється.

### 5.2. БК-2: волонтери та резервування (модуль `volunteer`)

| # | Правило | Виняток | HTTP |
|---|---------|---------|------|
| 2.1 | Реєстрація: волонтер із таким email уже існує | `DuplicateVolunteerException` | 409 |
| 2.2 | Волонтера не знайдено: за `id` у шляху (`/volunteers/{id}`) або за профілем користувача, що увійшов (`CurrentUser.profileId()`) | `VolunteerNotFoundException` | 404 |
| 2.3 | Резервування дозволене лише для лота у стані `PUBLISHED`. У разі успіху виставляються `reservedByVolunteerId` (профіль користувача, що увійшов; тіла запит не має) та `reservedUntil = min(max(now, pickupFrom) + 30 хв, pickupTo)` | `InvalidLotStateException` | 409 |
| 2.4 | Обмежений волонтер (`RESTRICTED`) має доступ лише до категорій `BAKERY` та `GROCERY` (стратегія `ReservationAccessStrategy`) | `ReservationDeniedException` | 403 |
| 2.5 | Великий лот (≥ 20 кг) перші 10 хвилин з моменту публікації доступний тільки волонтерам рівнів `TRUSTED` | `ReservationDeniedException` | 403 |
| 2.6 | Скасування резервації дозволене лише для лота у стані `RESERVED`. Лот повертається в `PUBLISHED`, а поля резервації очищуються | `InvalidLotStateException` | 409 |
| 2.7 | Оновлення волонтера (`PUT`): email має бути унікальним серед інших користувачів (`existsByEmailAndIdNot`) | `DuplicateVolunteerException` | 409 |
| 2.8 | Видалення волонтера (`DELETE`): заборонене, якщо у волонтера є активні лоти зі статусом `RESERVED` або `PICKED_UP` | `VolunteerHasActiveLotsException` | 409 |
| 2.9 | Бажані пункти призначення: додавання/видалення/перегляд прив'язки до `DestinationPoint`. Якщо волонтер або пункт не знайдено | `VolunteerNotFoundException`, `NotFoundException` | 404 |
| 2.10 | Резервувати і скасовувати може лише користувач, пов'язаний із профілем волонтера; скасувати резерв може лише той волонтер, який його зробив | `ForbiddenActionException` | 403 |
| 2.11 | Рівень волонтера (`VolunteerTier`). Показник відповідальності `score = %успішних − 2 × запізнення − 10 × (неявки + спірні доставки)` у межах 0–100, де `%успішних = completed / (completed + noShows + disputedDeliveries) × 100` (без жодної доставки 100). Базову оцінку округлюють після обмеження до 0–100, потім додають 1 бал за вчасний транзит і віднімають 5 за запізнілий або невдалий транзит; результат знову обмежують до 0–100. `RESTRICTED`, якщо зривів більше 3 або запізнень більше 15% від `completed + noShows + disputedDeliveries + failedTransitCount`; інакше `TRUSTED` при `score > 90` та хоча б одній підтвердженій доставці, решта `STANDARD` | — | — |
| | Лот не існує при спробі резервування | `LotNotFoundException` | 404 |

### 5.3. БК-3: передача, доставка, підтвердження (модуль `delivery`)

| # | Правило | Виняток | HTTP |
|---|---------|---------|------|
| 3.1 | `pickup`: перехід `RESERVED` → `PICKED_UP`; ознака `latePickup` фіксується після м’якої цілі `pickupTargetAt` (15 хв), але до жорсткого дедлайну `reservedUntil` (30 хв, обмеженого кінцем вікна) | `InvalidLotStateException` | 409 |
| 3.2 | `deliver`: перехід `PICKED_UP` → `DELIVERED`; переданий ID має збігатися з раніше призначеним пунктом, який приймає категорію лоту; після успіху генерується 6-значний код підтвердження | `InvalidLotStateException` (409), `CategoryNotAcceptedException` (422) | 409, 422 |
| 3.3 | `confirm`: код має збігатися; якщо відхилення ваги перевищує допуск стратегії — `DISPUTED`, інакше `CONFIRMED`; після збереження публікується `DeliveryFinishedEvent` | `InvalidLotStateException` (409), `InvalidConfirmationCodeException` (422) | 409, 422 |
| 3.4 | Назва пункту призначення має бути унікальною | `DuplicateDestinationPointException` | 409 |
| | Пункт призначення не існує | `DestinationPointNotFoundException` | 404 |
| | Запис доставки для лоту не існує | `DeliveryNotFoundException` | 404 |

## 6. Стратегії

Варіативна логіка винесена в стратегії: кожна реалізація — окремий `@Component`, сервіс отримує `List<…>` у конструкторі й обирає реалізацію за ключем.

| Стратегія | Модуль | Ключ | Значення за реалізаціями |
|-----------|--------|------|--------------------------|
| `PickupWindowStrategy` | `lot` | категорія | `PREPARED_MEAL` 45 хв, `BAKERY` 60 хв, `VEGETABLES` 90 хв, `GROCERY` 120 хв (мінімальне вікно самовивозу) |
| `ReservationAccessStrategy` | `volunteer` | рівень волонтера (`VolunteerTier`) | `TRUSTED` (без обмежень), `STANDARD` (блокування лотів ≥ 20 кг у перші 10 хв публікації), `RESTRICTED` (лише `BAKERY`/`GROCERY` + блокування великих лотів у перші 10 хв) |
| `WeightToleranceStrategy` | `delivery` | категорія | `PREPARED_MEAL` 10%, `BAKERY` 10%, `VEGETABLES` 15%, `GROCERY` 5% (максимальне допустиме відхилення ваги) |

## 7. Події

Подія `DeliveryFinishedEvent` лежить у базовому пакеті модуля `delivery`:

| Поле | Тип |
|------|-----|
| `lotId` | `UUID` |
| `donorOrgId` | `UUID` |
| `volunteerId` | `UUID` |
| `outcome` | `DeliveryOutcome` (`CONFIRMED`, `DISPUTED`) |
| `latePickup` | `boolean` |

| Роль | Хто | Що робить |
|------|-----|-----------|
| Видавець | `DeliveryService.confirm` | Після успішного збереження лоту й доставки публікує `DeliveryFinishedEvent` через `ApplicationEventPublisher`; метод `confirm` є транзакційним |
| Слухач | `lot` | `DonorStatsListener` асинхронно приймає подію і викликає `DonorStatsService.recordOutcome`: для `CONFIRMED` збільшує `confirmedLots` донора, для `DISPUTED` збільшує `disputedLots` |
| Слухач | `volunteer` | `VolunteerStatsListener` асинхронно приймає подію (`@ApplicationModuleListener`) та викликає `VolunteerService.recordOutcome`: для `CONFIRMED` збільшує `completedDeliveries`, для `DISPUTED` збільшує `disputedDeliveries`, при `latePickup = true` збільшує `latePickups` |

## 8. База даних

Дані зберігаються в H2 в пам'яті через Spring Data JPA (Hibernate). Схема створюється автоматично при старті (`ddl-auto=update`), демо-дані створює `DemoData`.

### 8.1. Схема

```
food_lots (FoodLot)  1 ─────── N  food_items (FoodItem)        cascade ALL + orphanRemoval, LAZY
food_lots (FoodLot)  1 ─────── 1  deliveries (Delivery)        унікальний lot_id, LAZY
destination_points   1 ─────── N  deliveries                    LAZY
destination_points   1 ─────── N  destination_point_categories  @ElementCollection, enum STRING
volunteers           N ─────── M  destination_points            таблиця volunteer_points (улюблені пункти)
```

| Зв'язок | Тип | Власник (FK) | Модуль | Каскад |
|---------|-----|--------------|--------|--------|
| `FoodLot` і `FoodItem` | `@OneToMany` / `@ManyToOne`, двосторонній (`mappedBy`) | `FoodItem.lot` | `common` | `ALL` і `orphanRemoval = true` |
| `Delivery` і `FoodLot` | `@OneToOne`, односторонній | `Delivery.lot` | `delivery` | немає |
| `Delivery` і `DestinationPoint` | `@ManyToOne`, односторонній | `Delivery.destinationPoint` | `delivery` | немає |
| `VolunteerProfile` і `DestinationPoint` | `@ManyToMany`, односторонній, `Set` | `VolunteerProfile.preferredPoints` | `volunteer` | немає |
| `DestinationPoint` і категорії | `@ElementCollection` (`Set<FoodCategory>`) | таблиця `destination_point_categories` | `delivery` | разом із власником |

Посилання між модулями лишаються звичайними `UUID`-полями, а не зв'язками (`FoodLot.donorOrgId`, `FoodLot.reservedByVolunteerId`, `Delivery.volunteerId`, `LotStatusHistory.lotId`, `DonorStats.donorOrgId`), щоб не порушувати межі модулів.

### 8.2. Як дивитися базу

Після `./mvnw spring-boot:run` відкрити `http://localhost:8080/h2-console` і ввести:

| Поле | Значення |
|------|----------|
| JDBC URL | `jdbc:h2:mem:foodrescue` |
| User Name | `sa` |
| Password | порожній |

SQL усіх запитів видно в журналі (`spring.jpa.show-sql=true`).

### 8.3. N+1 і де ми його прибрали

Проблема N+1: один запит за списком батьківських записів і ще по одному запиту на дочірні записи кожного з них. Усі зв'язки в проєкті `LAZY`, а списки з дітьми читаються одним запитом із `LEFT JOIN FETCH`.

| Ендпоінт | Запит у репозиторії | У журналі |
|----------|---------------------|-----------|
| `GET /api/v1/lots` | `LotRepository.findAllWithItems()`: `SELECT DISTINCT l FROM FoodLot l LEFT JOIN FETCH l.items ORDER BY l.createdAt DESC` | один `select … from food_lots … left join food_items … order by created_at desc` |
| `GET /api/v1/lots?status=…` | `LotRepository.findAllByStatusWithItems(status)`: те саме з `WHERE l.status = :status` | один `select` з `left join food_items` |
| `GET /api/v1/lots/{id}` | `LotRepository.findByIdWithItems(id)` | один `select` з `left join food_items` |
| `GET /api/v1/lots/{lotId}/items` | `FoodItemRepository.findByLotId(lotId)`: позиції читаються напряму, лот не потрібен | один `select … from food_items where lot_id = ?` |
| `GET /api/v1/destination-points` | `DestinationPointRepository.findAllWithCategories()` | один `select` з `left join destination_point_categories` |
| `GET /api/v1/volunteers` | `VolunteerRepository.findAllWithPoints()`: `SELECT DISTINCT v FROM VolunteerProfile v LEFT JOIN FETCH v.preferredPoints ORDER BY v.fullName` | один `select` з `left join volunteer_points` і `destination_points` |
| `GET /api/v1/volunteers/{id}` | `VolunteerRepository.findByIdWithPoints(id)`: `SELECT DISTINCT v FROM VolunteerProfile v LEFT JOIN FETCH v.preferredPoints WHERE v.id = :id` | один `select` з `left join volunteer_points` і `destination_points` |

Без `JOIN FETCH` список із 5 лотів по 2 позиції дав би 6 запитів (1 на лоти і по одному на позиції кожного лота). Це перевіряє тест `LotRepositoryTest.findAllWithItems_loadsLotsWithItemsInSingleQuery` через статистику Hibernate (`getPrepareStatementCount() == 1`).

### 8.4. Каскад і `orphanRemoval`

Лот (`FoodLot`) і його позиції (`FoodItem`) пов'язані двостороннім зв'язком: власник зв'язку, тобто сторона з зовнішнім ключем `lot_id`, це `FoodItem.lot`, а `FoodLot.items` позначений `mappedBy = "lot"`. Обидві сторони `LAZY`.

```java
@OneToMany(mappedBy = "lot", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
private List<FoodItem> items = new ArrayList<>();
```

| Що робимо | Що відбувається в базі |
|-----------|------------------------|
| `lotRepository.save(lot)` для нового лота з позиціями | Каскад `PERSIST`: позиції зберігаються разом із лотом, окремий `save` для них не потрібен |
| `lot.addItem(item)` для лота, який уже є в базі | Позиція зберігається каскадом при коміті транзакції |
| `lot.removeItem(item)` | `orphanRemoval`: рядок позиції видаляється, бо вона більше не в колекції лота. Окремий `delete` не потрібен |
| `lot.replaceItems(newItems)` (це робить `PUT /lots/{id}`) | Старі позиції видаляються як «сироти», нові вставляються |
| `DELETE /lots/{id}` | Каскад `REMOVE`: разом із лотом видаляються всі його позиції |

Чим відрізняються `CascadeType.REMOVE` і `orphanRemoval`: `REMOVE` видаляє дітей, коли видаляють батька, а `orphanRemoval` видаляє дитину, щойно її прибрали з колекції батька, навіть якщо сам батько лишається.

Зв'язок змінюється лише допоміжними методами `addItem` / `removeItem` / `replaceItems`, які тримають обидві сторони узгодженими (`items.add(item)` і `item.setLot(this)`). Геттер `getItems()` повертає саму колекцію, а не копію, інакше Hibernate не побачить змін. Усе це змінюється лише в стані `DRAFT` (правило 1.5).

Каскад і `orphanRemoval` перевіряють тести `LotRepositoryTest`: `save_cascadesInsertToItems`, `removeItem_deletesOrphanRowFromDatabase`, `replaceItems_deletesOldItemsAndInsertsNewOnes`, `delete_lotRemovesAllItemsByCascade`.

### 8.5. Зв'язок many-to-many «улюблені пункти»

Волонтер (`VolunteerProfile`) може зберігати улюблені пункти призначення (`DestinationPoint`) як налаштування профілю. Вони не дозволяють самостійно змінювати призначений пункт доставки. Зв'язок налаштовано як односторонній `@ManyToMany`:

```java
@ManyToMany(fetch = FetchType.LAZY)
@JoinTable(
        name = "volunteer_points",
        joinColumns = @JoinColumn(name = "volunteer_id"),
        inverseJoinColumns = @JoinColumn(name = "point_id"))
private Set<DestinationPoint> preferredPoints = new HashSet<>();
```

Особливості реалізації:
- **Напрямок залежності:** `VolunteerProfile` посилається на `DestinationPoint` із модуля `delivery`. Згідно з правилами модуля Spring Modulith, залежність `volunteer ──► delivery` є дозволеною, а зворотний імпорт відсутній, що унеможливлює циклічні залежності.
- **Тип колекції `Set`:** Використання `Set<DestinationPoint>` замість `List` запобігає дублюванню однакових пунктів у списку волонтера та усуває ризик декартового добутку при джойнах.
- **Відсутність каскаду видалення:** На зв'язку навмисно немає `CascadeType.REMOVE` чи `orphanRemoval`. Видалення волонтера видаляє лише його зв'язки в таблиці `volunteer_points`, але самі фізичні пункти призначення (`DestinationPoint`) не видаляються.
- **Запобігання N+1:** Для читання списку волонтерів або одного волонтера разом із його пунктами використовуються методи `VolunteerRepository.findAllWithPoints()` та `VolunteerRepository.findByIdWithPoints(id)` із `LEFT JOIN FETCH v.preferredPoints`. Це протестовано в `VolunteerRepositoryTest.findByIdWithPoints_withPreferredPoints_loadsPointsInSingleQuery` за допомогою `Statistics.getPrepareStatementCount() == 1`.
- **Ендпоінти для взаємодії:**
    - `GET /api/v1/volunteers/{id}/preferred-points` — отримання списку улюблених пунктів волонтера;
    - `PUT /api/v1/volunteers/{id}/preferred-points/{pointId}` — додавання пункту до списку улюблених;
    - `DELETE /api/v1/volunteers/{id}/preferred-points/{pointId}` — видалення пункту зі списку улюблених.

### 8.6. Чому `Delivery.volunteerId` це `UUID`, а не зв'язок

`Delivery` належить модулю `delivery`, а профіль волонтера — модулю `volunteer`. Якби `Delivery` мав `@ManyToOne VolunteerProfile`, модуль `delivery` почав би залежати від `volunteer`, що створило б небажаний цикл залежностей між модулями. Тому `Delivery.volunteerId` лишається звичайним `UUID`.

Водночас зв'язки, які не порушують межі модулів, зроблені як JPA-відношення: `Delivery.lot` — `@OneToOne(fetch = LAZY)`, а `Delivery.destinationPoint` — `@ManyToOne(fetch = LAZY)`. Для читання доставок використовуються `JOIN FETCH`-запити, щоб лот і пункт призначення завантажувались одним SQL-запитом.

### 8.7. Конкуренція: `@Version` і атомарні `UPDATE`

Кожна сутність із `id`, який призначається в коді (`FoodLot`, `VolunteerProfile`, `DestinationPoint`, `Delivery`, `DonorStats`), має поле `@Version private Long version;`. Без нього Spring Data вважає сутність неновою і перед кожним `INSERT` робить зайвий `SELECT` (`merge`). Замість `synchronized` конкуренцію забезпечують:

1. **Оптимістичне блокування (`@Version`):**
    - Будь-яка паралельна модифікація сутності (наприклад, одночасне оновлення профілю `PUT /volunteers/{id}` або паралельне резервування) перевіряє збіг версії.
    - У разі конфлікту виникає `ObjectOptimisticLockingFailureException`, яке глобальний обробник перетворює на HTTP 409 Conflict (`ProblemDetail`).

2. **Атомарні SQL `UPDATE` для лічильників:**
    - Оновлення лічильників статистики волонтера (`completedDeliveries`, `noShows`, `latePickups`) виконується асинхронним слухачем `VolunteerStatsListener` за подією `DeliveryFinishedEvent`.
    - Замість `synchronized` у методі сервісу (який відпускає монітор до фіксації транзакції в БД і не рятує від гонки в базі) та замість циклу read-modify-write (який би генерував конфлікти оптимістичного блокування при паралельних подіях) використовуються прямі SQL-запити на рівні БД:
   ```java
   @Modifying
   @Query("UPDATE VolunteerProfile v SET v.completedDeliveries = v.completedDeliveries + 1 WHERE v.id = :id")
   int incrementCompleted(@Param("id") UUID id);
   ```
    - Завдяки цьому лічильники оновлюються атомарно всередині однієї операції в базі даних без блокування сутності в пам'яті.

## 9. Автоконфігурація

`ObservabilityAutoConfiguration` за замовчуванням реєструє `TraceIdFilter`, який додає `X-Trace-Id` до відповіді та MDC кожного HTTP-запиту. Фільтр можна вимкнути властивістю `foodrescue.observability.trace-id-enabled=false`, а назву заголовка змінити через `foodrescue.observability.trace-header`. Профілі запускаються аргументом `--spring.profiles.active=dev` або `--spring.profiles.active=prod`: `dev` вмикає DEBUG для проєкту й показ SQL, а `prod` лишає кореневий рівень INFO. Автоконфігурація перевіряється через `ApplicationContextRunner` для значень `true`, `false` і властивості за замовчуванням. Під час аудиту модуля `lot` блоків `catch`, що ковтають винятки, не знайдено.

## 10. Логування і маскування

Конфігурація логування: `src/main/resources/logback-spring.xml`. Поточний файл журналу: `logs/foodrescue.log`. При досягненні 10 MB або опівночі файл ротується і стискається до `logs/archived/foodrescue-%d{yyyy-MM-dd}.%i.log.gz`. Архіви зберігаються за останні 14 днів, а їхній загальний обсяг не перевищує 200 MB. Кожен рядок журналу має поле `[%X{traceId:-}]`; під час HTTP-запитів його заповнює `TraceIdFilter`.

Маскування персональних даних (клас `SensitiveDataMasker` у модулі `common`):
- **Email волонтера** — персональні дані (GDPR-чутливі). У журналі записується у вигляді `v***@example.com` замість `volunteer@example.com`. Застосовується при реєстрації: `log.info("Зареєстровано волонтера {} з email {}", id, SensitiveDataMasker.maskEmail(email))`.
- **6-значний код підтвердження** доставки — одноразовий секрет, що діє як пароль доступу. Не записується в журнал при помилковому введенні.

Аудит блоків `catch` у модулі `volunteer`: блоків `catch`, що ковтають або приховують виняток, не знайдено (`grep -rn "catch" src/main/java/com/example/foodrescue/volunteer` — 0 результатів). Усі помилки обробляються через типізовані бізнес-винятки.


## Призначення пункту доставки

- Координатор верифікованого фонду на `/deliveries` бачить сумісні опубліковані лоти й призначає пункт **свого** фонду. Вибір враховує категорію; адреса, вікно самовивозу та години роботи пункту показані для планування координатором. Автоматичне обчислення маршруту, часу прибуття і перевірка годин роботи не реалізовані.
- Призначення зберігається у `FoodLot.destinationPointId` та `destinationAssignedAt`; оригінальний `publishedAt` не змінюється. Резервування і стрічка доступних лотів потребують чинного призначення. Десятихвилинний пріоритет великих лотів починається з призначення пункту.
- Координатор може зняти призначення тільки в `PUBLISHED`, до резервування. Після резервування пункт не змінюється; після скасування резерву волонтером лот повертається зі своїм призначенням. При скасуванні лота або завершенні вікна самовивозу призначення очищається.
- Донор фіксує самовивіз лише після призначення; пункт переноситься до `Delivery.destinationPoint`. При доставці клієнт передає той самий `destinationPointId` як підтвердження маршруту, а сервер відхиляє інший ID з 409. Зміна або видалення пункту, пов'язаного з активним лотом, заборонена. Історичні доставки продовжують використовувати існуючий запис пункту.
- `GET /api/v1/lots/destination-assignments` — черга для координатора; `POST /api/v1/lots/{id}/destination` з `{"destinationPointId":"UUID"}` — призначення; `DELETE /api/v1/lots/{id}/destination` — зняття призначення; `GET /api/v1/lots/{id}/destination` — маршрут для учасників. Записи аудиту: `ASSIGN_DESTINATION`, `RELEASE_DESTINATION`.
- Для старих `RESERVED` та `PICKED_UP` без пункту координатор може призначити сумісний пункт, якщо відповідний строк не минув. Це шлях відновлення даних попередньої версії, а не частина нового нормального сценарію. Старий резерв без пункту не створює технічного зриву.

## 11. OpenAPI і Postman

Усі REST-контролери задокументовані анотаціями: `@Tag` на класі групує ендпоінти за бізнес-областями (лоти, доставка, волонтери, організації, звіти, сповіщення, скарги, статистика, аналіз фото), `@Operation(summary = ...)` описує кожну операцію, а бін `OperationCustomizer` у `OpenApiConfig` додає до кожної операції стандартні відповіді `400`, `401`, `403` і `500`, щоб не повторювати їх на кожному методі. `OpenApiDocumentationIntegrationTest` перевіряє, що в `/v3/api-docs` немає операції без тегу чи опису.

Swagger UI доступний за адресою `http://localhost:8080/swagger-ui/index.html`, специфікація — `http://localhost:8080/v3/api-docs`; у `DestinationPointRequest.name` додано приклад `Їдальня "Тепла хата"`.
Колекція `postman/food-rescue-collection.json` та оточення `postman/food-rescue-environment.json` виконують один сценарій: вхід координатором → пункт → волонтер → вхід донором → лот → публікація → призначення пункту координатором → вхід волонтером → резервування → pickup → delivery → отримання коду → confirm.
Після запуску застосунку (`./mvnw spring-boot:run`, Java 25) виконайте команду нижче за наявності Node.js/npm: колекція перевіряє точні HTTP-статуси (створення та резервування — 201, інші кроки — 200), `X-Trace-Id` та кінцевий `lotStatus: "CONFIRMED"`.
ID беруться з `Location`, код підтвердження — через окремий GET від імені волонтера, а майбутні дати, унікальна назва пункту та email генеруються перед першим запитом; усі запити слід запускати послідовно з увімкненим `TraceIdFilter` і стандартним заголовком `X-Trace-Id`.
Аудит пакета `delivery`: блоків `catch` і викликів `System.out` не знайдено, типізовані винятки передаються глобальному обробнику; невірний код у новому параметризованому `log.warn` проходить через `SensitiveDataMasker.maskCode`.

```bash
npx newman run postman/food-rescue-collection.json -e postman/food-rescue-environment.json
```


## 12. Безпека

REST API під `/api/**` захищений Spring Security зі stateless JWT: сесій немає (`SessionCreationPolicy.STATELESS`), тому CSRF вимкнено, бо API не працює з браузерними сесіями. Вхід: `POST /api/v1/auth/login` з тілом `{"username": "...", "password": "..."}`, у відповіді `accessToken`, який передається в заголовку `Authorization: Bearer <token>`. Токен живе `security.jwt.expiration-minutes` (15 хвилин), секрет обов'язково задається через змінну середовища `JWT_SECRET` або файл `.env` у корені проєкту (скопіюйте `.env.example` у `.env` та замініть приклад на власний випадковий ключ довжиною щонайменше 32 байти; `.env` у gitignore). Без секрету застосунок не стартує. Токен вимкненого користувача відхиляється з 401.
Паролі зберігаються як хеші Argon2id. Помилки 401 і 403 повертаються у форматі `ProblemDetail` з `instance`. Публічні лише логін, Swagger/OpenAPI та `actuator/health`. Окрему CORS-конфігурацію не використовуємо: сторінки Thymeleaf та REST API обслуговує один застосунок; Swagger UI також працює з того самого origin.
Ролі: `DONOR`, `VOLUNTEER`, `COORDINATOR`, `ADMIN`. У модулі `lot` створення, оновлення, видалення, публікація й скасування лотів та зміна позицій дозволені лише `DONOR`, схвалення лоту лише `ADMIN`, читання будь-якому автентифікованому користувачу (`@PreAuthorize` на `LotService` і `LotItemService`). У модулі `volunteer` резервування лоту й скасування резервування дозволені лише `VOLUNTEER` (`@PreAuthorize` на `VolunteerService`), решта методів вимагає будь-якого валідного токена.
У модулі `delivery` координатор керує пунктами власного фонду, призначає пункт лоту та підтверджує приймання; донор фіксує самовивіз власного лота; волонтер фіксує доставку лише до призначеного пункту й отримує код підтвердження. Перегляд конкретних доставок і маршрутів обмежено роллю та власністю. Перевірка ролей виконується через `@PreAuthorize` на `DeliveryService`, а перевірка належності — у сервісі.
Демо-користувачі створюються при старті: `donor1`, `volunteer1`, `coordinator1`, `admin1`. Паролі в коді й у `application.properties` не зберігаються: `foodrescue.demo.passwords.<логін>` читається зі змінних `DEMO_PASSWORD_DONOR1`, `DEMO_PASSWORD_VOLUNTEER1`, `DEMO_PASSWORD_COORDINATOR1`, `DEMO_PASSWORD_ADMIN1` (файл `.env` за зразком `.env.example` або змінні середовища; на сервері працює й форма `FOODRESCUE_DEMO_PASSWORDS_DONOR1` з `deploy.env`). Без них застосунок не стартує, як і без `JWT_SECRET`. У тестах використовуються окремі значення з `application-test.properties`. Для Postman змінні `donorPassword`, `volunteerPassword`, `coordinatorPassword` у `postman/food-rescue-environment.json` порожні: заповніть їх тими самими паролями. Для Swagger UI є схема `BearerAuth`.


### 12.1. Вебінтерфейс

Сторінки на Thymeleaf працюють під окремим ланцюгом безпеки: вхід через форму `/login`, автентифікація в сесії, CSRF увімкнено (усі форми з `th:action`, вихід лише POST-запитом). REST під `/api/**` лишається на JWT, CSRF там вимкнено, бо токен передається заголовком, а не кукою.
Адреси: `/login` (вхід), `/lots` (список лотів, бачать усі залогінені), `/lots/new` і `POST /lots` (форма створення лота, лише `DONOR`; кнопка «Додати лот» показується лише донору через `sec:authorize`, а права перевіряє `@PreAuthorize` на `LotService`). Сторінки `403` і `404` мають власні шаблони в `templates/error`, для запитів із `Accept: text/html`.
Для входу підходять ті самі демо-користувачі, що й для JWT (`donor1`, `volunteer1` тощо). Стилі лежать у `static/css/app.css` і підключаються з хешем вмісту в імені файлу; спільна навігація й `head` у фрагменті `templates/fragments/layout.html`.
Сторінка `/reservations` (лише `VOLUNTEER`, вхід `volunteer1`) показує поточні резервування і форму резервування: волонтер обирає опублікований лот із призначеним пунктом, а резервування записується на профіль волонтера, який увійшов (`CurrentUser`), після успіху редірект назад на список (Post-Redirect-Get), а якщо поле не вибране, форма показується знову з помилками під полями. Посилання в навігації бачить лише волонтер (`sec:authorize`), а на сервері `@PreAuthorize("hasRole('VOLUNTEER')")` стоїть і на `VolunteerService.reserve`, і на методах читання для сторінки, тому інша роль за прямою адресою отримує `403`.
Сторінки пунктів призначення: `/destination-points` (список), `/destination-points/new` (форма) і `POST /destination-points` (створення); вебінтерфейс доступний лише ролі `COORDINATOR`, зокрема демо-користувачу `coordinator1`. Форма перевіряє ID організації, назву, адресу, години роботи й категорії; після успішного створення повертає на список (Post-Redirect-Get). Захист форми забезпечують наявні сесія, CSRF і `@PreAuthorize`, REST-маршрути `/api/v1/destination-points` не змінено.
### Вебінтерфейс модуля delivery

Для входу використовується `/login` і сесія браузера (CSRF увімкнений);
REST `/api/**` продовжує використовувати JWT. Вебконтролери звертаються до
`DeliveryService`, а не до REST-ендпоінтів.

- `/destination-points` — пункти призначення: перегляд, створення,
  редагування та видалення (`COORDINATOR`). Для редагування повторно
  використовується форма створення; пункт, задіяний у доставці, не видаляється.
- `/deliveries` — список зарезервованих лотів, готових до отримання,
  та наявних доставок.
- `/deliveries/{lotId}` — дані лоту й доставки, історія змін статусів,
  форми отримання (`RESERVED`), передачі (`PICKED_UP`) та підтвердження
  (`DELIVERED`). Ці дії доступні тільки ролі `VOLUNTEER`.

Валідація відображається під полями, після успішного POST використовується
Post-Redirect-Get. Усі POST-форми мають CSRF-токени Thymeleaf.
Для перегляду завантажте демо-сторінку `/deliveries` під `volunteer1`.
Демо-лот «Овочі та фрукти» вже зарезервовано за `volunteer1` і має призначений
демонстраційний пункт фонду (Київ, вул. Благодійна, 1). Донор може
зафіксувати самовивіз, а волонтер — продовжити доставку до цього пункту.
Інші опубліковані демо-лоти лишаються без призначення.


## 13. Тестування

Для інтеграційних і end-to-end тестів має працювати Docker Desktop (перевірка: `docker info` без помилок, перший запуск тягне образ `postgres:17-alpine` і Chromium для Playwright, тому потрібен інтернет). `./mvnw test` запускає швидкі тести (`*Test`) і інтеграційні тести через MockMvc на PostgreSQL у Testcontainers, `./mvnw verify` додає end-to-end тести (`*E2EIT`: REST через `RestTestClient` і браузерні через Playwright).
Тести з Testcontainers беруть спільні налаштування з анотацій `@IntegrationTest` (MockMvc) і `@E2ETest` (запущений сервер): один контекст і один контейнер на групу. Профіль `test` задає окремий секрет JWT, паролі демо-акаунтів тести беруть із `foodrescue.demo.passwords.*`. Після кожного тестового методу таблиці очищаються скриптами в `src/test/resources/sql`, тому тести не залежать від демо-даних.
У модулі `lot` інтеграційні тести покривають CRUD лотів на PostgreSQL (успішні сценарії, кожен негативний код, права ролей DONOR, VOLUNTEER, COORDINATOR і ADMIN, результат читається з таблиць), форму сторінки (CSRF, валідація, роль), `X-Trace-Id` і `CurrentUser`; end-to-end тести проходять сценарій лота через REST з токеном і через браузер від входу до рядка в списку. Звіт про тести лежить у `report-tests.md`, браузерні тести пишуть trace у `target/playwright` (відкривається командою `npx playwright show-trace <файл>`).

У модулі `delivery` тести `DestinationPointCrudIntegrationTest` та `DeliveryFlowIntegrationTest` перевіряють CRUD пунктів, переходи `RESERVED → PICKED_UP → DELIVERED → CONFIRMED/DISPUTED`, валідацію, негативні HTTP-коди та права ролей. Зміни перевіряються запитами через `JdbcClient` до PostgreSQL; `DeliveryAlertIntegrationTest` із WireMock перевіряє успішний вебхук, відповідь 500 і тайм-аут без скасування підтвердження. `DeliveryFlowE2EIT` проходить повний REST-сценарій із JWT різних ролей, а `DestinationPointUiE2EIT` — вхід координатора та створення пункту через форму Playwright; звітні часи тестування фіксуються після спільного `./mvnw verify`.

У модулі `volunteer` `VolunteerCrudIntegrationTest` перевіряє створення й читання профілю волонтера (значення колонок у таблиці `volunteers`, 400 для невалідних полів і некоректного JSON, 404, 409 для дубля email, 401 без входу). `ReservationIntegrationTest` проходить резервування й скасування від імені `volunteer1` (`@WithUserDetails`, бо резерв записується на профіль із `CurrentUser`): 201 і 204 зі станом лота в `food_lots`, 409 для повторного резервування і для скасування на лоті не в стані `RESERVED`, 404, 400 для некоректного id, 403 для обмеженого волонтера, чужого резерву та ролей DONOR, COORDINATOR і ADMIN, 401 без входу. `ReservationApiE2EIT` проходить той самий сценарій через REST із токенами donor1 і volunteer1, а `ReservationUiE2EIT` — вхід волонтера і резервування лота на сторінці `/reservations` через Playwright.

## 14. Розгортання

### 14.1. Запуск у Docker

Потрібен запущений Docker. Скопіюйте `deploy.env.example` у `deploy.env`, підставте свої значення (`JWT_SECRET` не коротший за 32 байти і окремий пароль для кожного демо-акаунта) і виконайте `docker compose up -d --build`. Файл `deploy.env` вказано в `.gitignore`, тому секрети не потрапляють у репозиторій. Образ збирається всередині Docker (jar створюється командою `./mvnw -DskipTests package`), а застосунок працює від користувача `app`, не від root, і слухає порт 8080.

Зупиняти потрібно командою `docker compose stop` (не `docker kill` і не `docker stop` без `-t`): `stop_grace_period` у `compose.yaml` дорівнює 40 с і більший за `spring.lifecycle.timeout-per-shutdown-phase=30s`, тому Spring встигає завершити активні запити. Автозапуск забезпечує `restart: unless-stopped`; дані зберігаються в H2 в пам'яті й зникають при перезапуску.

### 14.2. Альтернатива: VPS із systemd

Для розгортання без Docker на Linux VPS потрібні Java 25, зібраний jar і юніт [`foodrescue.service`](foodrescue.service): застосунок запускається від окремого користувача `foodrescue`, а конфігурація передається через `/etc/foodrescue/foodrescue.env` (ключі як у `deploy.env.example`, без публікації секретів). Створіть користувача й каталоги `/opt/foodrescue` та `/opt/foodrescue/logs` (останній має бути доступний для запису користувачу `foodrescue`, оскільки Logback пише туди файл журналу), покладіть jar у `/opt/foodrescue/foodrescue.jar`, файл змінних — у `/etc/foodrescue/foodrescue.env` із правами `600`, а юніт — у `/etc/systemd/system/foodrescue.service`.

Приклад налаштування на VPS після встановлення Java 25 і збірки `./mvnw -DskipTests package`:

```bash
sudo useradd --system --user-group --shell /usr/sbin/nologin foodrescue
sudo install -d -o root -g root -m 755 /opt/foodrescue
sudo install -d -o foodrescue -g foodrescue -m 750 /opt/foodrescue/logs
sudo install -m 644 target/foodrescue-0.0.1-SNAPSHOT.jar /opt/foodrescue/foodrescue.jar
sudo install -d -o root -g root -m 700 /etc/foodrescue
sudo install -m 600 -o root -g root /dev/null /etc/foodrescue/foodrescue.env
sudoedit /etc/foodrescue/foodrescue.env  # заповнити JWT_SECRET і паролі за deploy.env.example
sudo install -m 644 foodrescue.service /etc/systemd/system/foodrescue.service
sudo systemctl daemon-reload
sudo systemctl enable --now foodrescue
sudo systemctl status foodrescue
sudo journalctl -u foodrescue -n 50 --no-pager
```

Перевірка коректного завершення: `sudo systemctl stop foodrescue` і `sudo journalctl -u foodrescue -n 80 --no-pager` (40 с у юніті проти 30 с у Spring Boot). Докладний опис та результати перевірок — у [`report-deploy.md`](report-deploy.md); VPS є альтернативою основному Docker-розгортанню, а не підтвердженим запуском на сервері.

### 14.3. Зовнішній доступ

Після `docker compose up -d --build` публічну HTTPS-адресу дає тунель ngrok: `ngrok http 8080` (потрібен безкоштовний акаунт і `ngrok config add-authtoken <токен>`), у рядку `Forwarding` з'явиться адреса виду `https://<ім'я>.ngrok-free.dev`. Перевіряти треба не з `localhost`, а з іншого пристрою через цю адресу: `/login` відкриває сторінку входу, `curl -i https://<адреса>/api/v1/lots` повертає `401`, а вхід паролем із `deploy.env` (формою або `POST /api/v1/auth/login`) пускає до `/lots`. Адреса живе, лише поки працюють `ngrok` і машина з контейнером; результати перевірки та скриншоти — у розділі 3 [`report-deploy.md`](report-deploy.md).

## 15. Аудит

Аудит бізнес-операцій зроблено аспектом: метод сервісу, позначений `@AuditAction(action = "...")`, перехоплює `AuditAspect` (порада `@Around`, `@Order(1)`, тобто аспект стоїть зовні `@PreAuthorize` і `@Transactional`). Аспект записує в таблицю `audit_log` користувача з контексту безпеки (`anonymous` без входу), дію, метод, аргументи, результат, ознаку успіху, текст помилки, тривалість і час. Виняток із методу не поглинається, а прокидається далі без змін, а запис робить окремий бін `AuditLogWriter` в окремій транзакції (`REQUIRES_NEW`), тому він лишається, навіть коли бізнес-транзакція відкотилась. Методи з конфіденційними аргументами позначаються `logParameters = false`, тоді стовпець `arguments` порожній.

Журнал дивиться запитом `select id, username, action, method_name, success, error_message, created_at from audit_log order by id;` у H2-консолі (див. розділ 8.2). Помилка `@Valid` у контролері (HTTP 400) спрацьовує раніше за виклик сервісу, тому аспект її не бачить; помилки, які кидає сам сервіс (наприклад, неприпустиме вікно самовивозу), потрапляють в аудит. Інтеграційні тести `AuditIntegrationTest` (`common`), `LotAuditIntegrationTest` (`lot`), `VolunteerAuditIntegrationTest` (`volunteer`) та `DeliveryAuditIntegrationTest` (`delivery`) входять до запуску `./mvnw verify`; фактичний результат останнього запуску необхідно зафіксувати в [`report-audit.md`](report-audit.md).

### 15.1. Модуль `lot`

Аудитуються `LotService.create`, `update`, `publish`, `cancel` і `approve` з діями `CREATE_LOT`, `UPDATE_LOT`, `PUBLISH_LOT`, `CANCEL_LOT` і `APPROVE_LOT`; `delete` і читання лотів не записуються. Аргументи пишуться повністю, бо `LotRequest` і `ApprovalRequest` не містять паролів, кодів чи e-mail. Помилки правил сервісу (редагування лоту не в стані `DRAFT`, заборонений перехід стану, неприпустиме вікно самовивозу) записуються як невдалі виклики разом з назвою винятку.

### 15.2. Модуль `volunteer`

Аудитуються `VolunteerService.reserve` і `cancelReservation` з діями `RESERVE_LOT` і `CANCEL_RESERVATION`. Єдиний аргумент цих методів — UUID лота, тому його безпечно записувати; e-mail, паролі та коди підтвердження в журнал не потрапляють. Повторне резервування, помилка сервісної валідації та відмова за роллю записуються як невдалі виклики без зміни початкового винятку.

### 15.3. Модуль `delivery`

Аудитуються `DeliveryService.createDestinationPoint` (`CREATE_DESTINATION_POINT`), `pickup` (`PICKUP_LOT`), `deliver` (`DELIVER_LOT`) і `confirm` (`CONFIRM_DELIVERY`). Для `confirm` задано `logParameters = false`, щоб код підтвердження не потрапляв у `arguments`; у `DeliveryResponse.toString()` цей код також приховується як `[REDACTED]`, тому він не записується в `result` для `deliver` і `confirm` (сама JSON-відповідь API не змінюється). Сервісна валідація `createDestinationPoint` та помилки бізнес-правил фіксуються як невдалі спроби; докази перевіряє `DeliveryAuditIntegrationTest` (10 тестів), журнал доступний у `audit_log`, а звіт — у [`report-audit.md`](report-audit.md).

## 16. Actuator

Через веб відкрито чотири службові ендпоінти (`management.endpoints.web.exposure.include=health,info,metrics,loggers`). `GET /actuator/info` повертає назву, опис і версію застосунку (`info.app.*`, версія береться з `pom.xml`) та дані про Java й ОС, а `GET /actuator/metrics` — список метрик Micrometer (JVM, HTTP, пул з'єднань) і окремо кожну за адресою `/actuator/metrics/<назва>`; серед них власний лічильник `foodrescue.lot.status.changes` з тегом `to` (цільовий статус лота), який збільшується після успішного коміту кожної зміни статусу (`LotMetrics`). Усі метрики мають спільний тег `application`. `info` і `metrics` вимагають `ADMIN` так само, як `loggers`. `GET /actuator/health` доступний усім і без входу повертає лише `{"groups":["liveness","readiness"],"status":"UP"}` без компонентів; деталі здоров'я (`components`) бачить тільки користувач із роллю `ADMIN` (`when-authorized`, `roles=ADMIN`). `loggers` і будь-який інший службовий адрес вимагають `ADMIN`: без входу відповідь `401` із `WWW-Authenticate: Basic`, для `DONOR` `403`. Правила задає окремий ланцюг безпеки `actuatorFilterChain` (`@Order(0)`, `EndpointRequest`, `httpBasic`) перед ланцюгами `/api/**` і сторінок; обліковий запис адміністратора це наявний `admin1`, пароль береться з `foodrescue.demo.passwords.admin1` (у Docker із `deploy.env`).

Рівень логування змінюється без перезапуску: `POST /actuator/loggers/<пакет>` із тілом `{"configuredLevel":"DEBUG"}` від імені `admin1` повертає `204`, після чого `GET /actuator/loggers/<пакет>` показує `effectiveLevel` `DEBUG` і в консолі з'являються `DEBUG`-повідомлення пакета (наприклад, `com.example.foodrescue.lot` пише рядок під час `GET /api/v1/lots`). Тіло `{"configuredLevel":null}` повертає рівень за замовчуванням; зміна діє до перезапуску застосунку.

Тести безпеки Actuator (`ActuatorSecurityIntegrationTest`, зокрема `info` і `metrics`), лічильник лотів (`LotMetricsTest`, `LotMetricsIntegrationTest`) і сценарії зміни рівня в кожному модулі (`LotLogLevelIntegrationTest`, `VolunteerLogLevelIntegrationTest`, `DeliveryLogLevelIntegrationTest`) запускаються разом з іншими командою `./mvnw verify`, а конфігурація безпеки, перевірка блокування, сценарій зі знімками консолі та результати тестів зібрані у [`report-actuator.md`](report-actuator.md).

У модулі `volunteer` метод `VolunteerService.getById` пише діагностичне DEBUG-повідомлення «Завантаження волонтера» лише з UUID профілю, без e-mail чи телефону; його викликає `GET /api/v1/volunteers/{id}`. Для ввімкнення повідомлення адміністратор задає `DEBUG` через `/actuator/loggers/com.example.foodrescue.volunteer`, а для повернення до початкового `INFO` передає `{"configuredLevel":null}` (без профілю `dev`). Два тести `VolunteerLogLevelIntegrationTest` перевіряють появу повідомлення після ввімкнення DEBUG і його відсутність після скидання без перезапуску; їх можна запустити командою `./mvnw -Dtest=VolunteerLogLevelIntegrationTest test`.

У модулі `delivery` метод `DeliveryService.getDestinationPoint` пише діагностичне DEBUG-повідомлення «Завантаження пункту призначення» без персональних даних; його викликає `GET /api/v1/destination-points/{id}`. Для ввімкнення повідомлення адміністратор задає `DEBUG` через `/actuator/loggers/com.example.foodrescue.delivery`, а для повернення до `INFO` надсилає `{"configuredLevel":null}`. Тест `DeliveryLogLevelIntegrationTest` перевіряє, що до зміни рівня повідомлення немає, після `DEBUG` воно з'являється без перезапуску, а після скидання зникає; окремо запускається командою `./mvnw -Dtest=DeliveryLogLevelIntegrationTest test`.

## 17. Фонові задачі

Застосунок виконує шість фонових задач без участі користувача: три звичайні (`@Scheduled`), які лише читають і пишуть у журнал, і три блоковані через ShedLock (`@Scheduled` разом із `@SchedulerLock`), які змінюють дані. Усі працюють із `fixedDelay` 30 секунд і початковою затримкою 10 секунд; для планувальника задано пул з 6 потоків (`spring.task.scheduling.pool.size`), бо типовий один потік зупинив би решту задач, якщо одна зависне. Звичайна задача виконується в кожному екземплярі застосунку, а блокована бере замок у таблиці `shedlock` і тому виконується лише в одному: `lockAtLeastFor` (25 с) менший за інтервал, `lockAtMostFor` (5 хв) значно більший за найдовший запуск, а сама робота ідемпотентна, бо після спливу `lockAtMostFor` замок звільняється навіть при незавершеній задачі.

Щоб побачити, хто виконує блоковану задачу, запускають два екземпляри на спільній базі в файлі (в пам'яті кожен екземпляр має свою базу, і замок не працює). Один раз збирають `./mvnw -DskipTests package`, а в двох окремих вікнах PowerShell задають `$env:JWT_SECRET` (не коротший за 32 байти) і по черзі, дочекавшись повного старту першого, виконують `java -jar target/foodrescue-0.0.1-SNAPSHOT.jar --server.port=8081 "--spring.datasource.url=jdbc:h2:file:./data/foodrescue;AUTO_SERVER=TRUE;MODE=PostgreSQL" --spring.jpa.show-sql=false` і те саме з `--server.port=8082` (ключ `--spring.jpa.show-sql=false` прибирає SQL з консолі, щоб були видні лише рядки задач). У консолях видно, що рядки звичайних задач повторюються в обох вікнах, а рядки блокованих лише в одному; після зупинки цього екземпляра вони з'являються в другому в наступному циклі. Папка `data/` не потрапляє в git.

У тестах планування вимкнене (`foodrescue.scheduling.enabled=false`), а задачі викликаються напряму через замок; перед кожним тестом замки скидає `SchedulingTestSupport`. Тести планувальника запускаються разом з іншими командою `./mvnw verify` (клас кожного модуля називається `*JobIntegrationTest`), а розклад задач, знімки двох вікон, перевірка відмови й результати тестів зібрані у [`report-scheduling.md`](report-scheduling.md).

### 17.1. Модуль `lot`

`LotStatusReporter` (звичайна задача) кожні 30 секунд пише в журнал кількість лотів `PUBLISHED` і `RESERVED`; вона лише читає, тому виконується в кожному екземплярі. `ExpireOverdueLotsJob` (блокована задача, замок `expireOverdueLots`) викликає `LotService.expireOverdue()`, який переводить лоти `PUBLISHED` із минулим `pickupTo` у `EXPIRED` через `LotStatusChanger`, тож історія переходів записується; повторний запуск нічого не змінює, бо такі лоти вже не `PUBLISHED`. Тест `ExpireOverdueLotsJobIntegrationTest` перевіряє, що задача протермінує лише потрібні лоти, що повторний виклик нічого не міняє і що при замку іншого вузла задача пропускається, а після `unlock` виконується.

### 17.2. Модуль `volunteer`

`VolunteerCountReporter` кожні 30 секунд пише кількість профілів волонтерів у кожному екземплярі; перший запуск відбувається через 10 секунд. `ReleaseOverdueReservationsJob` із тим самим розкладом і замком `releaseOverdueReservations` (`lockAtLeastFor=25s`, `lockAtMostFor=5m`) викликає `VolunteerService.releaseOverdueReservations()`: в одній транзакції лоти `RESERVED` із минулим `reservedUntil` повертаються в `PUBLISHED` через `LotStatusChanger`, резерв очищується, а кожен знятий резерв додає один `noShows` відповідному волонтеру. Тест `ReleaseOverdueReservationsJobIntegrationTest` перевіряє вибір лише прострочених резервів, історію переходів і лічильники, ідемпотентність та пропуск під чужим замком; запуск: `./mvnw -Dtest=ReleaseOverdueReservationsJobIntegrationTest test`.

### 17.3. Модуль `delivery`

`DeliveryCountReporter` кожні 30 секунд пише кількість доставок у кожному екземплярі; `FailStaleDeliveriesJob` із тим самим розкладом і замком `failStaleDeliveries` (`lockAtLeastFor=25s`, `lockAtMostFor=5m`) викликає `DeliveryService.failStaleDeliveries()`, який переводить лоти `PICKED_UP` із простроченим часом доставки (`foodrescue.scheduling.transit-timeout`, за замовчуванням 6 годин) у `FAILED` через `LotStatusChanger` із записом історії. Тест `FailStaleDeliveriesJobIntegrationTest` перевіряє вибір лише прострочених доставок, ідемпотентність і пропуск задачі під чужим замком; запуск: `./mvnw -Dtest=FailStaleDeliveriesJobIntegrationTest test`.

## 18. Аналіз фото з AI

У вебінтерфейсі після входу відкрийте «AI-аналіз» (`/analyses`), завантажте JPEG або PNG і натисніть «Проаналізувати фото». Сторінка показує результат, час обробки, ознаку резервного результату та загальну історію з посторінковим переглядом. Веб і REST використовують той самий сервіс та перевірку файлів.

Застосунок аналізує фото партії їжі мультимодальною моделлю через Spring AI: `POST /api/v1/analyses` приймає файл (`multipart/form-data`, поле `file`, JPEG або PNG до 5 МБ) і повертає категорію (`PREPARED_MEAL`, `BAKERY`, `VEGETABLES`, `GROCERY`), стан (`GOOD`, `DOUBTFUL`, `UNFIT`) та короткий висновок українською, а `GET /api/v1/analyses` повертає сторінку загальної історії аналізів (не лише поточного користувача) із необов'язковим фільтром `fallback`. Обидва ендпоінти доступні будь-якому авторизованому користувачу; кожен результат (разом із резервним) зберігається в таблиці `analysis_history`, а саме зображення в базі не зберігається.

Модель працює локально в Ollama. Контейнер запускається командами `docker run -d --name ollama -v ollama:/root/.ollama -p 11434:11434 ollama/ollama` і `docker exec ollama ollama pull gemma3:4b` (завантаження близько 3,3 ГБ; потрібна саме мультимодальна модель, бо `llama3.2` зображень не приймає й відповідає помилкою `400`), а застосунок запускається звичайним `./mvnw spring-boot:run`; інший адрес Ollama задає змінна `SPRING_AI_OLLAMA_BASE_URL`. Якщо Ollama вимкнена, модель не відповідає вчасно або повертає не JSON, застосунок усе одно стартує, а запит завершується успішно з резервним результатом (`UNCLASSIFIED`, `UNKNOWN`, `fallback=true`), який теж потрапляє в історію.

Тести запускаються командою `./mvnw verify`; Ollama для них не потрібна, бо справжня модель замінена керованою заглушкою `StubChatModel` (спільна для всіх тестів фото). Сервіс перевіряє `FoodPhotoAnalysisServiceImplTest`, а звіт із прикладами запитів і відповідей справжньої моделі — [`report-ai.md`](report-ai.md).

Завантаження перевіряє заявлений MIME-тип частини `file` (`image/jpeg` або `image/png`), непорожній вміст і наявність назви довжиною до 255 символів; порушення повертають `422` у форматі `ProblemDetail`. Відсутнє поле `file` дає `400`, перевищення ліміту 5 МБ — `413`, запит без JWT — `401`; такі запити не створюють записів історії. П'ять інтеграційних тестів валідації та автентифікації запускаються командою `./mvnw -Dtest=AnalysisUploadIntegrationTest test`, а перевірка реального ліміту розміру через HTTP описана у звіті.

### Кеш статистики донора

Статистика донора (`GET /api/v1/donor-statistics/me`, сторінка статистики) складається з кількох запитів до бази, тому її обчислення `DonorStatisticsCalculator.compute` кешується через `@Cacheable("donorStatistics")` із ключем `donorOrgId`; `@EnableCaching` задано в `CacheConfig`. Провайдер — Caffeine (`spring.cache.caffeine.spec=maximumSize=500,expireAfterWrite=60s,recordStats`), тож запис живе не довше хвилини, а лічильники влучань і промахів видно в `/actuator/metrics/cache.gets`. Кеш скидається, коли дані змінюються: подія `LotStatusChangedEvent` очищує запис свого донора (`DonorStatisticsCache`), а `@CacheEvict(allEntries = true)` стоїть на створенні й видаленні лота, подачі та розгляді скарги, запису підсумку доставки й оновленні проєкції доставки. Поведінку перевіряє `DonorStatisticsCacheIntegrationTest`.

## 19. Фіналізація: лоти, організації, скарги

Модуль `lot` перевіряє власність на кожній операції (донор працює лише зі своїми лотами, чужий або підмінений `donorOrgId` дає 403), публікує лише від верифікованої організації (модуль `organization`), записує автора кожної зміни статусу й створення чернетки в історію та публікує `LotStatusChangedEvent`. Із подій доставки модуль веде проєкції точності ваги й отриманих доставок; координатор свого фонду подає скаргу на якість лише за отриманою доставкою (одна на лот і фонд), адмін її розглядає. Премодерація спрацьовує за часткою скасувань раніше опублікованих лотів, двома підтвердженими скаргами за 30 днів або відхиленням ваги понад 20% у трьох останніх передачах (пороги потребують погодження). Web-сторінки: `/lots`, `/lots/{id}`, `/lots/{id}/edit`, `/lots/moderation`, `/lots/statistics`, `/organizations`. Рішення, права за ролями, тести й відкриті питання описані в [`docs/finalization-lot.md`](docs/finalization-lot.md).


### Уточнення бізнес-правил перед захистом

- Публікація та схвалення перевіряють наявність позицій, вікно самовивозу та зазначені `bestBefore` (дата включно, UTC).
- Донор може скасувати `RESERVED`, передавши `reason` (1–250 символів), до фактичного самовивозу. Подія містить волонтера до очищення резерву.
- Волонтер може мати один незабраний резерв; уже забрані лоти не обмежуються цим правилом.
- `GET /api/v1/deliveries/{lotId}/confirmation-code` — тільки призначений волонтер; `POST /api/v1/lots/{id}/confirmation` — координатор фонду; `POST /api/v1/deliveries/{lotId}/confirmation-code/reset` — адміністратор після блокування.
- `deliver` відхиляє прострочений транзит незалежно від запуску планувальника.
- Зміна типу або податкового коду організації скидає верифікацію; резервування також перевіряє її.
- Щомісячні історичні звіти лишаються звітами за когортами створених лотів, на відміну від оперативної премодерації за опублікованими.
- Старі локальні записи без `pickupTargetAt` не створюють штучних запізнень, старий `disputedDeliveries = null` читається як 0. Старі неявки не перекласифіковуються автоматично.

### Самостійна реєстрація волонтера

- На сторінці `/login` є посилання на `/register`. Незареєстрований користувач може створити лише акаунт волонтера: логін, пароль, ПІБ, email, телефон, транспорт і зона активності. Після створення профілю та акаунта в одній транзакції потрібно увійти в систему. Пароль кодується наявним `PasswordEncoder`; роль встановлюється сервером.
- Донори й координатори не мають публічної самореєстрації. У `.env` (локальний запуск) або `deploy.env` (Docker) додайте `FOODRESCUE_ADMIN_PHONE` із фактичним контактним номером адміністратора у форматі `+380XXXXXXXXX`. Після перезапуску номер відображатиметься на сторінці реєстрації як посилання для дзвінка. За відсутності налаштування відображається відповідне повідомлення; вигаданий номер не використовується.
- Пункти призначення створюються та редагуються за текстовою адресою, без вибору координат на карті. Карта місця самовивозу лота та карта зони активності волонтера залишаються без змін.
