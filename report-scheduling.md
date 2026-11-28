# Звіт про фонові задачі (`@Scheduled`) і розподілені замки (ShedLock) Food Rescue

**Дата перевірки:** 27–28.11.2026  
**Проєкт:** Food Rescue (Spring Boot 4.1.1, Java 25, Spring Modulith)

## 1. Що зроблено

Частину роботи системи потрібно виконувати без користувача й за розкладом: протермінувати лот, вікно самовивозу якого минуло, зняти прострочений резерв, позначити зависшу доставку. Для цього використано планувальник Spring: анотація `@Scheduled` на методі бін-компонента без аргументів і з типом `void` виконує його з заданою частотою, а `@EnableScheduling` вмикає сканування таких методів. Межа `@Scheduled`: у кожному екземплярі застосунку планувальник свій, тому при кількох екземплярах однакова задача виконується в кожному з них, що для задач, які змінюють дані, небезпечно. Цю проблему розв'язує ShedLock: перед запуском задачі екземпляр бере замок у спільній таблиці `shedlock`, а інші екземпляри в цей час задачу пропускають.

Тому задачі поділено на два типи. Звичайні (`@Scheduled`) лише читають дані й пишуть у журнал, тож їх нормально виконувати в кожному екземплярі. Блоковані (`@Scheduled` разом із `@SchedulerLock`) змінюють спільні дані й мусять виконуватись один раз за цикл на весь кластер.

## 2. Задачі

Усі задачі працюють із `fixedDelay` 30 секунд і `initialDelay` 10 секунд. Обрано `fixedDelay`, а не `fixedRate`: наступний запуск стартує через 30 с після завершення попереднього, тож запуски не накладаються, навіть якщо задача затримається.

### Модуль `lot`

| Клас | Тип | Розклад | Що робить | Чому такий тип |
|---|---|---|---|---|
| `LotStatusReporter` | звичайна (`@Scheduled`) | кожні 30 с | пише в журнал кількість лотів `PUBLISHED` і `RESERVED` (`LotRepository.countByStatus`) | лише читає й не змінює дані, тож замок не потрібен |
| `ExpireOverdueLotsJob` | блокована (`@Scheduled` + `@SchedulerLock`, замок `expireOverdueLots`) | кожні 30 с, `lockAtLeastFor` 25 с, `lockAtMostFor` 5 хв | викликає `LotService.expireOverdue()`: лоти `PUBLISHED`, у яких `pickupTo` минув, переходять у `EXPIRED` через `LotStatusChanger` (історія переходів записується) | змінює спільні дані, тому має виконуватись лише в одному екземплярі за цикл |

Блокована задача реалізує правило БК-4, яке попередні етапи залишили планувальнику: лот, що не забрали до кінця вікна самовивозу, не повинен лишатися опублікованим. Метод сервісу не змінює лот, який уже не `PUBLISHED`, тому задача ідемпотентна: після `lockAtMostFor` замок звільняється навіть при незавершеній задачі, і другий екземпляр може увійти в ту саму роботу, не зашкодивши даним. Час береться з `appClock`.

### Модуль `volunteer`

Додано дві задачі з `initialDelay` 10 с і `fixedDelay` 30 с:

| Клас | Тип | Що робить |
|---|---|---|
| `VolunteerCountReporter` | звичайна | пише кількість профілів волонтерів |
| `ReleaseOverdueReservationsJob` | блокована (`releaseOverdueReservations`) | лоти `RESERVED` із минулим `reservedUntil` повертаються в `PUBLISHED`, волонтеру додається зрив (`incrementNoShows`) |

`VolunteerService.releaseOverdueReservations()` повертає кількість знятих резервів. В одній транзакції він змінює статус через `LotStatusChanger` із записом історії, очищує `reservedByVolunteerId` і `reservedUntil` та збільшує `noShows` відповідного волонтера за кожен резерв. Час береться з `appClock`; резерви з майбутнім або відсутнім строком та лоти інших статусів не обробляються. Після першого запуску лот уже не `RESERVED`, тому повторне виконання не додає зрив чи запис історії. Замок має `lockAtLeastFor=25s` і `lockAtMostFor=5m`; задача пише лише кількість оброблених резервів, анотацій користувацького аудиту та перевірки ролі на цьому методі немає.

### Модуль `delivery`

Додано дві задачі з `initialDelay` 10 с і `fixedDelay` 30 с:

| Клас | Тип | Що робить |
|---|---|---|
| `DeliveryCountReporter` | звичайна | пише кількість доставок |
| `FailStaleDeliveriesJob` | блокована (`failStaleDeliveries`) | лоти `PICKED_UP`, де `pickedUpAt` старший за `foodrescue.scheduling.transit-timeout` (за замовчуванням 6 годин), переходять у `FAILED` |

`DeliveryCountReporter` використовує `DeliveryRepository.count()` і лише читає дані. `FailStaleDeliveriesJob` викликає транзакційний метод `DeliveryService.failStaleDeliveries()`, який через `DeliveryRepository.findStaleByLotStatus` знаходить доставки зі статусом лота `PICKED_UP` та `pickedUpAt` раніше за `Instant.now(clock).minus(transitTimeout)`. Статус лота змінюється через `LotStatusChanger` із записом історії, метод повертає кількість оброблених лотів. Після першого виконання вони вже не `PICKED_UP`, тому повторний запуск нічого не змінює. Замок має `lockAtLeastFor=25s` і `lockAtMostFor=5m`; задача пише кількість невдалих доставок, не потребуючи автентифікованого користувача.

## 3. Налаштування

**Залежності** (`pom.xml`): `shedlock-spring` і `shedlock-provider-jdbc-template` версії `5.16.0`. Вони не входять у керування залежностями Spring Boot, тому версію вказано явно.

**`SchedulingConfig`** (`common`):

```java
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "10m")
public class SchedulingConfig {

    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }

    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(name = "foodrescue.scheduling.enabled", havingValue = "true", matchIfMissing = true)
    static class Enabled {
    }
}
```

`usingDbTime()` бере час із бази, а не з годинника вузла, тому екземпляри з різним часом не сперечаються про замок. `@EnableScheduling` лежить за вимикачем `foodrescue.scheduling.enabled`: у тестах планувальник не стартує й не змінює дані між тестами, а `@EnableSchedulerLock` лишається, щоб виклик `job.run()` у тесті йшов через замок.

**`schema.sql`** створює окрему таблицю замків ще до запуску Hibernate (Hibernate її не знає):

```sql
CREATE TABLE IF NOT EXISTS shedlock (
    name VARCHAR(64) NOT NULL,
    lock_until TIMESTAMP NOT NULL,
    locked_at TIMESTAMP NOT NULL,
    locked_by VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);
```

**`application.properties`:**

```properties
spring.task.scheduling.pool.size=6
spring.task.scheduling.thread-name-prefix=foodrescue-scheduler-
spring.task.scheduling.shutdown.await-termination=true
spring.task.scheduling.shutdown.await-termination-period=30s
spring.sql.init.mode=always
```

Пул з 6 потоків дорівнює кількості задач: типовий один потік зупинив би решту задач, якщо одна зависне. Очікування завершення збігається з плавною зупинкою застосунку (`timeout-per-shutdown-phase=30s`), а префікс потоків (`foodrescue-scheduler-`) видно в журналі.

**Вимикач для тестів:** у спільних анотаціях `@IntegrationTest` і `@E2ETest` до наявного `foodrescue.alerts.timeout=500ms` додано `foodrescue.scheduling.enabled=false` (значення об'єднано в масив `properties`).

**Демо-дані:** `DemoData` (демо-лоти) і `VolunteerDemoData` (демо-волонтер) раніше вставляли записи при кожному старті; другий екземпляр на спільній базі через це не стартував (порушення первинного ключа `VOLUNTEERS(ID)`). Тепер на початку обох класів стоїть перевірка `existsById`, і вставка йде лише один раз.

## 4. Демонстрація на двох екземплярах

Для двох екземплярів потрібна спільна база: в H2 у пам'яті (робочий режим) кожен екземпляр має свою пам'ять і свою таблицю `shedlock`, тому замок між ними не працює. Тому екземпляри запускаються на H2 у файлі (`./data/` не потрапляє в git). Демонстрацію виконано 27.11.2026 на гілці з задачами модуля `lot` у двох вікнах PowerShell без профілю `dev`:

```text
$env:JWT_SECRET = "<рядок не коротший за 32 байти>"
java -jar target/foodrescue-0.0.1-SNAPSHOT.jar --server.port=8081 "--spring.datasource.url=jdbc:h2:file:./data/foodrescue;AUTO_SERVER=TRUE;MODE=PostgreSQL" --spring.jpa.show-sql=false
java -jar target/foodrescue-0.0.1-SNAPSHOT.jar --server.port=8082 "--spring.datasource.url=jdbc:h2:file:./data/foodrescue;AUTO_SERVER=TRUE;MODE=PostgreSQL" --spring.jpa.show-sql=false
```

Спершу повністю стартував перший екземпляр (A, о 02:11:20 відповів `health`), потім другий (B, о 02:11:36). Екземпляри розрізняються за вікном і портом у заголовку.

**Знімок 1. Обидва вікна поруч (≈5 хвилин після старту).** У вікні A видно і звичайну задачу `LotStatusReporter`, і блоковану `ExpireOverdueLotsJob`; у вікні B лише `LotStatusReporter`:

![Два екземпляри: звичайна задача в обох, блокована лише в A](report-scheduling-1-two-instances.png)

**Розподіл за 5 хвилин (02:12:00-02:17:00), підраховано за журналами обох екземплярів:**

| Задача | Екземпляр A | Екземпляр B |
|---|---:|---:|
| `LotStatusReporter` (звичайна) | 10 | 10 |
| `ExpireOverdueLotsJob` (блокована) | 10 | 0 |

Звичайна задача виконується в обох екземплярах, і це правильно, бо вона лише читає. Блокована виконується лише в тому екземплярі, який першим взяв замок (A, що стартував раніше); у B її немає, бо замок `expireOverdueLots` у таблиці `shedlock` тримає A. Рядок `Протерміновано лотів: 0` показує, що нових прострочених лотів у цей момент не було: через API створити лот із вікном самовивозу в минулому не можна, тож ефект роботи задачі на демо не видно, а саму роботу задачі доводять інтеграційні тести (розділ 6). Тут показано, хто задачу виконує.

### Повторна демонстрація з усіма шістьма задачами (28.11.2026)

Після додавання модуля `delivery` повторно запущено два екземпляри на портах 8081 (A, 19:58:47) і 8082 (B, 19:59:33) на тій самій спільній файловій базі H2. Використано наведені вище команди з додатковими JVM-параметрами `-Dfile.encoding=UTF-8`, `-Dstdout.encoding=UTF-8` і `-Dstderr.encoding=UTF-8` для правильного відображення українського тексту в PowerShell.

**Знімок 3. Екземпляр A (8081):** видно три звичайні задачі й три задачі із ShedLock, зокрема `DeliveryCountReporter` та `FailStaleDeliveriesJob`:

![Виконання шести задач на порту 8081](report-scheduling-3-all-tasks-8081.png)

**Знімок 4. Екземпляр B (8082):** у показаних циклах працюють лише три звичайні задачі; задачі із ShedLock пропускаються:

![Виконання звичайних задач на порту 8082](report-scheduling-4-all-tasks-8082.png)

Обидва екземпляри працювали паралельно до 20:05:06 (понад 5 хвилин). У показаних циклах звичайні задачі виконуються в обох, а три блоковані — в A. `Кількість доставок: 0` і `Позначено невдалих доставок: 0` означають, що в базі на той момент немає доставок для обробки; зміну статусу перевірено інтеграційними тестами.

## 5. Відмова одного екземпляра

Екземпляр A (той, що виконував блоковану задачу) зупинено о 02:17:19 (`Stop-Process`). Останній його запуск `ExpireOverdueLotsJob` був о 02:16:58; замок після нього діяв ще `lockAtLeastFor` (25 с), тобто до 02:17:23. Екземпляр B виконав блоковану задачу вже у своєму наступному циклі, о 02:17:46 (через 27 с після зупинки A), і далі виконує її сам (наступні запуски о 02:18:16 тощо). Помилок у журналі B немає.

**Знімок 2. Після зупинки A: у вікні A процес завершено, у вікні B з'явились рядки `ExpireOverdueLotsJob`:**

![Відмова: екземпляр B підхопив блоковану задачу](report-scheduling-2-failover.png)

Екземпляр A на цей час тримав сервер файлової бази (`AUTO_SERVER`); після його зупинки B продовжив працювати з базою без помилок.

### Повторна перевірка відмови з усіма шістьма задачами (28.11.2026)

Екземпляр A (8081) останній раз виконав три блоковані задачі о 20:04:56. О 20:05:06 його зупинено через `Ctrl+C` (`Graceful shutdown complete`, пул Hikari завершив роботу). О 20:05:11 екземпляр B (8082) виконав лише три звичайні задачі: мінімальний час утримання замків ще не минув. О 20:05:41 B виконав уже всі шість задач, зокрема `ExpireOverdueLotsJob`, `ReleaseOverdueReservationsJob` і `FailStaleDeliveriesJob` (приблизно через 35 с після зупинки A).

**Знімок 5. Підхоплення всіх трьох блокованих задач:** у нижньому вікні видно завершення A, у верхньому — виконання задач у B після його зупинки:

![Відмова: другий екземпляр підхопив усі три задачі із ShedLock](report-scheduling-5-all-tasks-failover.png)

Отже, після зупинки першого екземпляра другий продовжив працювати зі спільною базою та підхопив усі три блоковані задачі без ручного запуску.

## 6. Тести

Попередня перевірка `./mvnw clean verify` (27.11.2026): **BUILD SUCCESS**, 457 тестів Surefire і 13 тестів Failsafe, разом **470 тестів**, 0 failures, 0 errors, 0 skipped, **03:06 min**. Тести виконувалися на PostgreSQL 17 у Testcontainers, `ModulesTest` також пройшов.

Після додавання треку `volunteer` повторно виконано `./mvnw verify` (27.11.2026): **BUILD SUCCESS**, 460 тестів Surefire та 13 тестів Failsafe, разом **473 тести**, 0 failures, 0 errors, 0 skipped, **42.473 с**. `ModulesTest` пройшов; інтеграційні тести використовували PostgreSQL у Testcontainers.

**`ExpireOverdueLotsJobIntegrationTest`** (`lot`, 3 тести; викликають задачу напряму через замок, перед кожним тестом `SchedulingTestSupport` скидає замки командою `update shedlock set lock_until = …`):

- `run_ShouldExpireOnlyPublishedLotsWithPassedPickupWindow`: лот `PUBLISHED` із минулим вікном стає `EXPIRED` і в `lot_status_history` з'являється один запис переходу; лот із майбутнім вікном і лот `RESERVED` не змінюються;
- `run_CalledTwice_ShouldChangeNothingTheSecondTime`: ідемпотентність: після повторного запуску (замок між запусками скинуто) статус і кількість записів історії ті самі;
- `run_WhenAnotherNodeHoldsTheLock_ShouldSkipUntilItIsReleased`: коли замок `expireOverdueLots` утримує інший вузол, задача пропускається й лот лишається `PUBLISHED`; після `unlock` задача виконується й лот стає `EXPIRED`.

Тест замка перевірено на чутливість: якщо тимчасово прибрати `@SchedulerLock`, він падає (`expected: "PUBLISHED" but was: "EXPIRED"`). Замки скидаються командою `update`, а не видаленням рядків.

**`ReleaseOverdueReservationsJobIntegrationTest`** (`volunteer`, 3 тести; окремий запуск `./mvnw -Dtest=ReleaseOverdueReservationsJobIntegrationTest test` також завершився `BUILD SUCCESS`):

- `run_ShouldReleaseOnlyOverdueReservationsAndIncrementNoShows`: два прострочені резерви одного волонтера очищуються, лоти повертаються в `PUBLISHED`, для кожного записано один перехід у історії, `noShows` зростає на два. Майбутній резерв, резерв без строку та лот `PICKED_UP` не змінюються.
- `run_CalledTwice_ShouldNotIncrementNoShowsOrHistoryAgain`: після першого виконання замок скидається через `SchedulingTestSupport`, тож другий виклик справді входить у задачу. Статус, версія лота, лічильник зривів та історія залишаються незмінними.
- `run_WhenAnotherNodeHoldsTheLock_ShouldSkipUntilItIsReleased`: під час утримання замка через `LockProvider` лот, `noShows` та історія не змінюються; після звільнення замка задача обробляє резерв. Тест виконується без користувача, як і справжній планувальник.

Після додавання треку `delivery` окремо виконано `./mvnw -Dtest=FailStaleDeliveriesJobIntegrationTest,DeliveryServiceImplTest,ModulesTest test` (28.11.2026): **BUILD SUCCESS**, 19 тестів (3 інтеграційні, 15 модульних і 1 перевірка модульної структури), 0 failures, 0 errors, 0 skipped, **24.298 с**.

**`FailStaleDeliveriesJobIntegrationTest`** (`delivery`, 3 тести):

- `run_ShouldFailOnlyStalePickedUpDeliveries`: два лоти `PICKED_UP`, забрані 7 і 8 годин тому, переходять у `FAILED` із одним записом історії для кожного; доставка віком 5 годин, лот `DELIVERED` і лот `RESERVED` не змінюються.
- `run_CalledTwice_ShouldChangeNothingTheSecondTime`: після скидання замка другий виклик справді виконується, але статус, версія лота й кількість записів історії залишаються незмінними.
- `run_WhenAnotherNodeHoldsTheLock_ShouldSkipUntilItIsReleased`: при зайнятому через `LockProvider` замку `failStaleDeliveries` статус, версія й історія не змінюються; після `unlock()` лот переходить у `FAILED` із записом історії.

Підсумкова перевірка всіх трьох модулів `./mvnw clean verify` (28.11.2026): **BUILD SUCCESS**, 463 тести Surefire і 13 тестів Failsafe, разом **476 тестів**, 0 failures, 0 errors, 0 skipped, **01:46 min**. Інтеграційні тести виконано на PostgreSQL 17 у Testcontainers; `ModulesTest` пройшов. Усі дев'ять інтеграційних тестів трьох блокованих задач успішні.

## 7. Обмеження

- Задача під замком має бути ідемпотентною: після спливу `lockAtMostFor` замок звільняється навіть при незавершеній задачі, і другий екземпляр може увійти в ту саму роботу. Наші задачі ідемпотентні, а `lockAtMostFor` (5 хв) значно більший за реальний запуск.
- Для демонстрації потрібна спільна база (H2 у файлі): у робочому режимі H2 у пам'яті кожен екземпляр має свою базу й свою таблицю `shedlock`, тому ShedLock між такими екземплярами не діє.
- Обидва екземпляри демонстрації пишуть у спільний файл `logs/foodrescue.log`; показано консолі, тому на знімки це не впливає.
