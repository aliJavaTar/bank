# Concurrent Balance Service

A simple, thread-safe banking service built with Java 21 and Spring Boot.

## Tech Stack

- Java 21
- Spring Boot
- Maven
- PostgreSQL
- Spring Data JPA / Hibernate
- Liquibase
- JUnit / Mockito / Testcontainers
- Docker / Docker Compose

## How to Run

### Requirements

- Docker
- Docker Compose
- Java 21 (for local build and tests)

### Start the application

Go to the project directory and run:

```bash
docker compose up --build -d
```

Check the containers:

```bash
docker compose ps
```

View application logs:

```bash
docker compose logs -f bank
```

Stop the application:

```bash
docker compose down
```

Liquibase creates the database schema automatically.

The application provides a `BalanceService` interface. There is no REST API.

### Build and Test

Make sure Docker is running.

```bash
./mvnw clean verify
```

Or, if Maven is installed:

```bash
mvn clean verify
```

To run only the tests:

```bash
./mvnw test
```

Testcontainers starts its own PostgreSQL database. You do not need to start Docker Compose before running the tests.

---

## 1. Architecture

در طراحی پروژه تلاش کردم اصول Single Responsibility، Separation of Concerns، خوانایی و تست‌پذیری را رعایت کنم.

ساختار پروژه از Clean Architecture الهام گرفته شده است. با این معماری آشنایی دارم، اما با توجه به اندازه پروژه و نیازهای Challenge، ترجیح دادم تمام لایه‌ها و Abstractionهای آن را پیاده‌سازی نکنم.

### Project Structure

- `application`: نقطه ورود به منطق برنامه و پیاده‌سازی BalanceService.
- `usecase`: منطق مستقل هر عملیات مالی.
- `entity`: مدل‌های مالی و قوانین مربوط به آن‌ها.
- `infrastructure`: Repositoryها، Converterها، Configuration و Job.
- `exception`: خطاهای مربوط به عملیات.
- `test`: تست‌های Unit، Integration و Concurrency.

هر عملیات مالی را در یک UseCase مستقل قرار دادم تا مسئولیت کلاس‌ها مشخص باشد و تغییر یا تست کردن هر عملیات آسان‌تر شود.

**Trade-off:** استفاده از معماری کامل Clean Architecture وابستگی منطق برنامه به Infrastructure را کمتر می‌کرد، اما در این پروژه باعث ایجاد Interfaceها، Mapperها و کلاس‌های بیشتری می‌شد که در حال حاضر نیاز مشخصی به آن‌ها وجود ندارد.

## 2. Concurrency and Locking Strategy

قبل از انتخاب راهکار نهایی، روش‌های مختلف مدیریت Concurrency و Locking را بررسی کردم.

### Java-level Locking

روش‌هایی مانند `synchronized`، `ReentrantLock` و Lock به ازای هر Account قابل استفاده بودند.

این روش‌ها برای مدیریت Threadها داخل یک JVM مناسب هستند، اما در صورت اجرای چند Instance از Application، به تنهایی کافی نیستند.

همچنین استفاده از Global Lock باعث می‌شود عملیات روی حساب‌های مستقل نیز یکدیگر را Block کنند و Throughput کاهش پیدا کند.

به همین دلیل مدیریت Concurrency عملیات مالی را در سطح دیتابیس انجام دادم.

### Optimistic Locking

استفاده از Optimistic Locking با `@Version` برای Account نیز یکی از گزینه‌ها بود.

این روش زمانی مناسب است که احتمال تغییر همزمان یک رکورد پایین باشد.

در حساب‌هایی که تعداد درخواست‌های همزمان زیاد است، احتمال Version Conflict و نیاز به Retry افزایش پیدا می‌کند.

به همین دلیل برای تغییر مستقیم موجودی Account از Optimistic Locking استفاده نکردم، اما برای تغییر وضعیت Transaction از آن استفاده کردم.

### Pessimistic Locking

Pessimistic Locking امکان کنترل دسترسی همزمان به رکوردها را فراهم می‌کند.

می‌توانستم برای تمام عملیات مالی از این روش استفاده کنم، اما برای Credit و Debit که تنها یک حساب را تغییر می‌دهند، گرفتن Lock صریح قبل از Update را ضروری ندانستم.

**Trade-off:** این روش امکان کنترل بیشتری روی ترتیب تغییر داده‌ها ایجاد می‌کند، اما باعث افزایش زمان انتظار Threadها و مدت نگهداری Lock می‌شود.

### Atomic Update

برای Credit و Debit از Atomic Update استفاده کردم تا تغییر موجودی مستقیماً در دیتابیس انجام شود.

Credit:

```sql
UPDATE accounts
SET amount = amount + :amount
WHERE account_id = :accountId;
```

Debit:

```sql
UPDATE accounts
SET amount = amount - :amount
WHERE account_id = :accountId
AND amount >= :amount;
```

در Debit، بررسی موجودی و کاهش آن در یک عملیات انجام می‌شود.

به این ترتیب از Read-Modify-Write روی موجودی داخل Java و مشکل Lost Update جلوگیری می‌شود.

اگر دو درخواست Debit به صورت همزمان روی یک حساب اجرا شوند، دیتابیس تغییرات مربوط به آن Row را هماهنگ می‌کند و شرط کافی بودن موجودی هنگام Update بررسی می‌شود.

هدف از انتخاب این روش کاهش Queryهای اضافی، کوتاه‌تر کردن عملیات تغییر موجودی و دستیابی به Throughput بهتر بوده است.

**Trade-off:** Atomic Update وابستگی بیشتری به رفتار دیتابیس دارد و برای عملیات پیچیده‌ای که چند Entity را درگیر می‌کنند، به تنهایی تمام مسائل Concurrency را حل نمی‌کند.

همچنین در JPA باید Persistence Context بعد از Bulk Update مدیریت شود تا از Entityهای قدیمی استفاده نشود.

### Final Locking Strategy

| Operation | Strategy |
|---|---|
| Credit | Atomic Update |
| Debit | Conditional Atomic Update |
| Transfer | Pessimistic Lock + Atomic Update |
| Transaction status | Optimistic Lock |
| Idempotency | Database Unique Constraint |

ترجیح دادم به‌جای استفاده از یک نوع Lock برای تمام بخش‌های سیستم، بر اساس نیاز هر عملیات راهکار مناسب آن را انتخاب کنم.

## 3. Transfer and Deadlock

در Transfer دو حساب درگیر هستند و علاوه بر Atomicity، ترتیب دسترسی به حساب‌ها نیز اهمیت دارد.

اگر دو Transfer به صورت همزمان در جهت مخالف اجرا شوند، ممکن است هر Transaction یک حساب را قفل کند و منتظر آزاد شدن حساب دیگر بماند.

برای مثال:

```text
Transaction 1: A -> B
Transaction 2: B -> A

Transaction 1 locks A and waits for B
Transaction 2 locks B and waits for A
```

این شرایط می‌تواند باعث Deadlock شود.

برای جلوگیری از آن از Deterministic Lock Ordering استفاده کردم.

قبل از تغییر موجودی، هر دو حساب بر اساس ترتیب accountId با Pessimistic Write Lock قفل می‌شوند.

```text
Transaction 1: A -> B
Transaction 2: B -> A

Both transactions lock A first, then B.
```

در نتیجه جهت انتقال تأثیری روی ترتیب گرفتن Lock ندارد و Circular Wait ناشی از ترتیب متفاوت قفل حساب‌ها ایجاد نمی‌شود.

**Trade-off:** گرفتن Lock روی هر دو حساب باعث افزایش مدت نگهداری Lock می‌شود. با این حال، کنترل ترتیب دسترسی به حساب‌ها برای Transfer اهمیت بیشتری دارد.

این راهکار از Deadlock مربوط به ترتیب قفل حساب‌ها در طراحی فعلی جلوگیری می‌کند، اما به معنی غیرممکن بودن تمام انواع Deadlock در صورت توسعه سیستم نیست.

### Independent Accounts

از Global Lock استفاده نکردم.

عملیات مالی در سطح Rowهای دیتابیس هماهنگ می‌شوند. بنابراین درخواست‌های مربوط به حساب‌های مستقل می‌توانند تا حد امکان به صورت همزمان پردازش شوند.

## 4. Transfer Atomicity

برای Transfer از Database Transaction و `@Transactional` استفاده کردم.

عملیات زیر در یک Transaction انجام می‌شوند:

- کاهش موجودی حساب مبدأ.
- افزایش موجودی حساب مقصد.
- ثبت Ledger هر دو حساب.
- تغییر وضعیت Transaction به COMPLETED.

اگر هرکدام از این مراحل با خطا مواجه شود، تمام تغییرات مالی Rollback می‌شوند.

ثبت اولیه Transaction به صورت مستقل انجام می‌شود و در صورت شکست عملیات مالی باقی می‌ماند.

**Trade-off:** استفاده از یک Database Transaction برای تمام تغییرات مالی باعث حفظ Atomicity و Consistency می‌شود، اما Connection و Lockهای مربوط به عملیات تا پایان Transaction نگهداری می‌شوند.

به همین دلیل تلاش کردم عملیات غیرضروری داخل Transaction مالی انجام نشود.

### Same Account Transfer

انتقال به همان حساب را رد کردم، زیرا تغییر مالی مفیدی ایجاد نمی‌کند.

این بررسی قبل از ثبت Transaction و گرفتن Lock انجام می‌شود تا از پردازش و ثبت اطلاعات غیرضروری جلوگیری شود.

## 5. Idempotency

برای Idempotency راهکارهایی مانند نگهداری Transaction ID در حافظه، Redis و استفاده از Unique Constraint در دیتابیس را بررسی کردم.

نگهداری شناسه در حافظه با Restart شدن Application قابل اتکا نیست و بین Instanceهای مختلف نیز نیاز به هماهنگی دارد.

Redis نیز می‌توانست برای مدیریت شناسه‌ها استفاده شود، اما نیاز به مدیریت Consistency بین Redis و دیتابیس مالی ایجاد می‌کرد.

در طراحی فعلی از Unique Constraint روی transactionId استفاده کردم تا شناسه عملیات مالی به صورت پایدار در دیتابیس ثبت شود.

قبل از انجام عملیات مالی، Transaction با وضعیت IN_PROGRESS ثبت می‌شود.

اگر چند درخواست همزمان با transactionId یکسان دریافت شوند، فقط یکی می‌تواند Transaction جدید ثبت کند.

درخواست‌های دیگر بر اساس وضعیت Transaction موجود مدیریت می‌شوند.

| Status | Behavior |
|---|---|
| COMPLETED | Return without executing again |
| IN_PROGRESS | Throw an exception |
| FAILED | Throw an exception |

ترجیح دادم درخواست تکراری در وضعیت IN_PROGRESS منتظر تکمیل عملیات نماند تا Thread و Connection در Application بی‌دلیل اشغال نشوند.

با توجه به تعریف transactionId در Challenge، آن را تنها معیار تشخیص عملیات تکراری در نظر گرفتم.

در طراحی فعلی، Transaction ID ثبت‌شده حتی در صورت FAILED شدن نیز برای اجرای مجدد عملیات استفاده نمی‌شود.

**Trade-off:** این روش ساده و پایدار است، اما امکان Retry کردن یک Transaction ناموفق با همان شناسه را فراهم نمی‌کند.

همچنین در شرایطی که Client نتیجه درخواست را دریافت نکرده باشد، باید وضعیت Transaction قبلی را در نظر بگیرد.

## 6. Transaction Claim and REQUIRES_NEW

برای ثبت اولیه Transaction از `REQUIRES_NEW` استفاده کردم.

دلیل این انتخاب این بود که ثبت شناسه و وضعیت Transaction مستقل از عملیات مالی باشد.

اگر ثبت Transaction و تغییر موجودی در یک Transaction انجام می‌شدند، در صورت Rollback عملیات مالی، رکورد مربوط به شناسه Transaction نیز حذف می‌شد.

با جدا کردن این دو مرحله، حتی در صورت شکست عملیات مالی، اطلاعات مربوط به Transaction باقی می‌ماند.

**Trade-off:**

- نیاز به Transaction مستقل.
- هزینه Commit اضافی.
- احتمال نیاز به Connection اضافی.
- افزایش فشار روی Connection Pool.
- نیاز به مدیریت Transactionهایی که در وضعیت IN_PROGRESS باقی می‌مانند.

با افزایش تعداد درخواست‌های همزمان، در صورت تنظیم نامناسب Connection Pool ممکن است درخواست‌ها برای دریافت Connection مربوط به REQUIRES_NEW منتظر بمانند.

در محیط واقعی ظرفیت Connection Pool و تعداد Threadها باید بر اساس Metrics و Load Test تنظیم شوند.

## 7. Transaction Lifecycle and Expiration

برای Transaction سه وضعیت در نظر گرفتم:

```text
IN_PROGRESS -> COMPLETED
IN_PROGRESS -> FAILED
```

ممکن است بعد از ثبت اولیه Transaction، Application متوقف شود یا عملیات مالی با خطا مواجه شود.

در این شرایط Transaction می‌تواند در وضعیت IN_PROGRESS باقی بماند.

برای مدیریت این وضعیت از Scheduled Job استفاده کردم که Transactionهای منقضی‌شده را پیدا کرده و وضعیت آن‌ها را به FAILED تغییر می‌دهد.

تنظیمات فعلی:

```properties
transaction.expiration-minutes=2
transaction.expiration-check-delay-ms=6000
```

این مقادیر صرفاً برای Challenge انتخاب شده‌اند و قابل تنظیم هستند.

در محیط واقعی زمان Expiration و فاصله اجرای Job باید بر اساس Metrics، Transaction Latency و حجم درخواست‌ها تعیین شوند.

**Trade-off:** استفاده از Scheduled Job ساده است و نیاز به Infrastructure اضافی ندارد، اما باعث ایجاد Query دوره‌ای و تأخیر در تشخیص Transactionهای ناموفق می‌شود.

در حجم بالاتر می‌توان Batch Processing را برای پردازش Transactionهای منقضی‌شده بررسی کرد.

## 8. Optimistic Locking for Transaction Status

یکی از Race Conditionهای احتمالی زمانی است که Expiration Job و UseCase به صورت همزمان وضعیت یک Transaction را تغییر دهند.

برای مثال Job قصد دارد Transaction را FAILED کند، در حالی که UseCase می‌خواهد همان Transaction را COMPLETED کند.

برای این بخش از Optimistic Locking با `@Version` استفاده کردم.

در صورت تغییر Version، عملیات مبتنی بر نسخه قدیمی با Optimistic Locking Exception مواجه می‌شود.

اگر این خطا در عملیات مالی رخ دهد، تغییرات موجودی و Ledger نیز Rollback می‌شوند.

اگر Job با Conflict مواجه شود، Transaction مربوط به Job Rollback شده و در اجرای بعدی اطلاعات جدید خوانده می‌شود.

**Trade-off:** امکان Version Conflict و Rollback وجود دارد، اما نیازی به گرفتن Pessimistic Lock صریح روی Transaction قبل از پردازش نیست.

در این بخش انتظار Conflict کمتری نسبت به تغییر موجودی حساب‌ها دارم، بنابراین Optimistic Locking را انتخاب کردم.

## 9. Database Design

### Why PostgreSQL?

از PostgreSQL استفاده کردم چون برای این مسئله به نگهداری پایدار اطلاعات مالی، Transaction Management، Row-level Locking و Unique Constraint نیاز داشتم.

با استفاده از دیتابیس، مدیریت Consistency فقط وابسته به حافظه Application نیست و امکان اجرای چند Instance نیز وجود دارد.

یک راهکار In-memory ساده‌تر بود، اما Persistence و هماهنگی بین Instanceها را باید به صورت جداگانه مدیریت می‌کردم.

**Trade-off:**

- هزینه ارتباط Application با دیتابیس.
- نیاز به مدیریت Connection Pool.
- وابستگی Availability سیستم به دیتابیس.
- نیاز به مدیریت Schema، Index و Migration.

### CAP Theorem

در طراحی سیستم، CAP Theorem را نیز در نظر گرفتم.

با توجه به ماهیت مالی پروژه، ترجیح دادم در شرایط اختلال ارتباطی، Consistency نسبت به Availability در اولویت قرار بگیرد.

اگر ارتباط Application با دیتابیس قطع شود، ترجیح می‌دهم عملیات مالی با خطا مواجه شود تا اینکه بر اساس داده قدیمی یا بدون امکان تأیید وضعیت تراکنش انجام شود.

PostgreSQL به عنوان Source of Truth در نظر گرفته شده است.

در طراحی یک سیستم مالی توزیع‌شده، در صورت وقوع Network Partition، حفظ Consistency نسبت به پاسخ دادن به تمام درخواست‌ها برای من اولویت بیشتری دارد.

**Trade-off:** در شرایط عدم دسترسی به دیتابیس، ممکن است سرویس موقتاً قادر به انجام عملیات مالی نباشد، اما نباید عملیات مالی نامعتبر انجام شود.

این تصمیم یک اولویت طراحی بر اساس CAP Theorem است. در نسخه فعلی، PostgreSQL به صورت Single Instance اجرا می‌شود و معماری Distributed Database یا High Availability پیاده‌سازی نشده است.

### Balance and Ledger

از سه جدول اصلی استفاده کردم:

- `accounts`: موجودی فعلی حساب.
- `transactions`: اطلاعات و وضعیت عملیات مالی.
- `account_transactions`: تاریخچه تغییرات مالی هر حساب.

می‌توانستم موجودی را با محاسبه مجموع تمام عملیات قبلی به دست آورم، اما ترجیح دادم موجودی فعلی به صورت مستقیم در accounts نگهداری شود تا Get Balance نیاز به محاسبه تمام Ledger نداشته باشد.

در کنار آن، Ledger برای نگهداری تاریخچه و پیگیری عملیات مالی اضافه شده است.

**Trade-off:** نگهداری همزمان موجودی و Ledger باعث افزایش فضای ذخیره‌سازی و تعداد Writeها می‌شود. همچنین باید Consistency بین آن‌ها حفظ شود که با Database Transaction مدیریت می‌شود.

### Transaction Amount and Direction

برای ثبت تغییرات مالی، مبلغ را به صورت مثبت نگهداری کردم و جهت عملیات را با Direction مشخص کردم.

```text
Amount: 100
Direction: DEBIT

Amount: 100
Direction: CREDIT
```

به این ترتیب مبلغ عملیات و جهت تغییر موجودی دو مفهوم مستقل هستند.

در Transfer دو رکورد با مبلغ یکسان و Direction متفاوت ثبت می‌شوند.

**Trade-off:** نیاز به ستون Direction و Mapping اضافی وجود دارد، اما معنی مبلغ و نوع تغییر موجودی مشخص‌تر است.

### Enum Mapping

برای Status، TransactionType و Direction از Integer Code و AttributeConverter استفاده کردم.

از Enum Ordinal استفاده نکردم تا تغییر ترتیب Enum باعث تغییر معنی داده‌های قبلی نشود.

ذخیره String نیز گزینه مناسبی بود و خوانایی بیشتری در دیتابیس داشت، اما Integer Code فضای کمتری مصرف می‌کند و وابسته به نام Enum نیست.

**Trade-off:** Integer Code خوانایی مستقیم کمتری دارد و نیازمند Converter و نگهداری دقیق Mapping است.

### Indexes and Constraints

برای Transaction ID و Account ID از Unique Constraint استفاده کردم.

برای ارتباط بین جداول از Foreign Key و برای Queryهای مربوط به Expiration Job و Ledger از Index استفاده کردم.

Index ترکیبی روی status و expires_at برای پیدا کردن Transactionهای منقضی‌شده در نظر گرفته شده است.

**Trade-off:** Index باعث بهبود Queryهای مربوطه می‌شود، اما فضای ذخیره‌سازی و هزینه Insert و Update را افزایش می‌دهد.

در محیط واقعی انتخاب Indexهای بیشتر باید بر اساس Query Execution Plan و حجم داده انجام شود.

## 10. Why Spring Data JPA and Hibernate?

از Spring Data JPA و Hibernate برای کاهش کدهای مربوط به Persistence، مدیریت Entityها، ارتباط بین جداول و Transaction Management استفاده کردم.

استفاده مستقیم از JDBC نیز گزینه قابل بررسی بود و کنترل بیشتری روی SQL فراهم می‌کرد، اما نیاز به کدهای بیشتری برای Mapping و Persistence داشت.

برای عملیات تغییر موجودی از JPQL Update مستقیم استفاده کردم تا کنترل بیشتری روی رفتار Concurrent داشته باشم.

بعد از Bulk Update، Persistence Context پاک می‌شود تا Entityهای قدیمی در ادامه عملیات استفاده نشوند.

**Trade-off:**

- هزینه ORM و Entity Mapping.
- نیاز به مدیریت Persistence Context.
- احتمال ایجاد Queryهای اضافی.
- نیاز به شناخت رفتار Hibernate هنگام Flush و Transaction.

## 11. Why Liquibase?

ترجیح دادم مدیریت Database Schema مستقل از Hibernate باشد.

از Liquibase استفاده کردم تا ساختار دیتابیس، Constraintها، Indexها و تغییرات آینده Schema به صورت مشخص و Version-controlled نگهداری شوند.

این موضوع باعث می‌شود ایجاد Schema در محیط Development، Test و Deployment قابل تکرار باشد.

از `ddl-auto=update` برای مدیریت Schema استفاده نکردم، زیرا ترجیح می‌دهم تغییرات دیتابیس مشخص و قابل بررسی باشند.

Hibernate در حالت `validate` قرار دارد و Liquibase مسئول مدیریت Schema است.

Flyway نیز گزینه مناسبی برای Database Migration بود. استفاده از Liquibase امکان تعریف ساختار و تغییرات دیتابیس به صورت XML را فراهم می‌کند.

**Trade-off:**

- نیاز به نگهداری Migrationها.
- افزایش حجم Configuration.
- نیاز به مدیریت ترتیب تغییرات Schema.
- نیاز به بررسی سازگاری Migrationها با داده‌های موجود.

با وجود این هزینه‌ها، برای سیستمی که اطلاعات مالی نگهداری می‌کند، ترجیح دادم کنترل تغییرات دیتابیس مشخص باشد.

## 12. Why Docker?

از Docker استفاده کردم تا اجرای پروژه به نصب و تنظیم دستی PostgreSQL و Java روی سیستم اجراکننده وابسته نباشد.

هدف این بود که پروژه با یک دستور قابل اجرا باشد و محیط اجرای آن تا حد امکان قابل تکرار باشد.

### Docker Decisions

- Multi-stage Build برای جدا کردن Build Environment از Runtime Environment.
- استفاده از JRE به جای JDK در Runtime.
- استفاده از Alpine-based Image برای کاهش حجم Image.
- اجرای Application با کاربر Non-root.
- استفاده از Dependency Layer Caching برای بهبود Buildهای بعدی.
- استفاده از Dockerignore برای کاهش Build Context.
- استفاده از Healthcheck برای بررسی آماده بودن PostgreSQL.
- استفاده از Volume برای نگهداری داده‌های دیتابیس.
- استفاده از Environment Variable برای تنظیم اتصال به دیتابیس.
- عدم انتشار پورت‌های غیرضروری.

**Trade-off:**

- نیاز به Docker Engine.
- هزینه Build و Download کردن Imageها.
- مصرف منابع برای اجرای Containerها.
- نیاز به مدیریت Image Version و Security Update.
- نیاز به تنظیم محدودیت منابع Container و JVM در محیط واقعی.

تنظیمات دقیق JVM، Heap Size، Garbage Collector و CPU Limit باید بر اساس Metrics و Load Test انتخاب شوند.

## 13. Why Testcontainers?

برای Integration Test از PostgreSQL واقعی با Testcontainers استفاده کردم.

از H2 استفاده نکردم، زیرا ممکن است رفتار آن در Transaction، Locking، SQL و Constraintها با PostgreSQL متفاوت باشد.

با توجه به اینکه بخش اصلی این Challenge مربوط به Concurrency و رفتار دیتابیس است، ترجیح دادم تست‌ها روی همان نوع دیتابیسی اجرا شوند که Application از آن استفاده می‌کند.

در Integration Testها نیز Liquibase برای ایجاد Schema استفاده می‌شود.

**Trade-off:**

- زمان اجرای بیشتر تست‌ها.
- نیاز به Docker Engine.
- مصرف حافظه و CPU بیشتر.
- زمان راه‌اندازی دیتابیس تست.

در مقابل، اطمینان بیشتری نسبت به رفتار واقعی دیتابیس در سناریوهای مورد بررسی به دست می‌آید.

## 14. Concurrency Testing

برای ایجاد درخواست‌های همزمان از ExecutorService و CountDownLatch استفاده کردم.

CountDownLatch باعث می‌شود Workerها تا حد امکان به صورت همزمان عملیات را شروع کنند و احتمال وقوع Race Condition بیشتر شود.

تست‌های اصلی شامل موارد زیر هستند:

- Sequential Idempotency برای هر سه عملیات.
- Concurrent Credit روی یک حساب.
- Concurrent Debit با موجودی محدود.
- Concurrent Duplicate Transaction.
- Transfer همزمان در جهت مخالف.
- Rollback در صورت شکست بخشی از Transfer.
- بررسی وضعیت Transaction و Ledger.
- بررسی رفتار Expiration Job.

در تست Credit، تعداد ۱۰۰ عملیات توسط ۴ Worker اجرا می‌شوند.

تعداد Workerها را محدود کردم تا فشار غیرضروری روی Connection Pool ایجاد نشود و تست قابل کنترل باشد.

**Trade-off:** این روش ساده است و به Dependency جدید نیاز ندارد، اما تمام حالت‌های ممکن Thread Scheduling و Race Condition را پوشش نمی‌دهد.

در صورت داشتن زمان بیشتر، از Stress Testهای گسترده‌تر و ابزارهایی مانند Lincheck برای سناریوهای مناسب استفاده می‌کردم.

## 15. Redis and Distributed Locking

با Redis و مفاهیم Distributed Locking آشنایی دارم و این راهکارها را نیز در زمان طراحی بررسی کردم.

### Redis Cache

Redis می‌تواند برای کاهش تعداد Queryهای خواندن موجودی و بهبود عملکرد Read-heavy Workload استفاده شود.

با این حال، Cache کردن موجودی حساب باعث ایجاد مسائل دیگری مانند Cache Invalidation، Stale Data و Consistency بین Cache و دیتابیس می‌شود.

بدون داشتن Metrics و شناخت نسبت Read به Write، اضافه کردن Cache را ضروری ندانستم.

### Distributed Lock

راهکارهایی مانند Redis-based Distributed Lock و Redisson نیز قابل بررسی بودند.

این روش‌ها برای هماهنگی بین Instanceهای مختلف کاربرد دارند، اما مسائل دیگری مانند Lock Expiration، Network Failure، Lock Ownership و مدیریت Failure را ایجاد می‌کنند.

با توجه به اندازه پروژه و نیازهای فعلی، ترجیح دادم Infrastructure دیگری فقط برای استفاده از Distributed Lock اضافه نکنم.

در مجموع، ترجیح دادم ابزارهای اضافی بر اساس نیاز واقعی و Metrics انتخاب شوند، نه صرفاً برای افزایش تعداد تکنولوژی‌های پروژه.

## 16. Logging and Observability

در Expiration Job از SLF4J برای مشاهده پردازش Transactionهای منقضی‌شده استفاده کردم.

از ثبت Log گسترده برای تمام عملیات مالی خودداری کردم تا از تولید Log غیرضروری و ثبت اطلاعات حساس جلوگیری شود.

Ledger برای نگهداری تاریخچه مالی و Logging برای بررسی رفتار Application در نظر گرفته شده‌اند.

در محیط واقعی Structured Logging، Metrics و Monitoring برای بررسی رفتار سیستم اهمیت زیادی دارند.

## 17. Performance Considerations

در زمان طراحی تلاش کردم هزینه عملیات مالی کاهش پیدا کند.

تصمیم‌های اصلی مرتبط با Performance:

- استفاده از Atomic Update برای عملیات تک‌حسابی.
- عدم استفاده از Global Lock.
- محدود کردن Pessimistic Lock به Transfer.
- استفاده از Index برای Queryهای مشخص.
- نگهداری مستقیم موجودی فعلی حساب.
- عدم انتظار در Application برای تکمیل Transaction تکراری.
- عدم اضافه کردن Infrastructure غیرضروری.

در این مرحله Benchmark انجام نشده است. بنابراین این موارد اهداف طراحی هستند و به معنی تضمین Throughput یا Latency مشخص نیستند.

برای بهینه‌سازی واقعی ابتدا Metrics جمع‌آوری می‌کردم و سپس Bottleneckها را شناسایی می‌کردم.

## 18. Limitations and Future Improvements

با توجه به زمان و Scope پروژه، تمرکز اصلی من روی Correctness، Concurrency، Idempotency و Consistency بوده است.

در صورت داشتن زمان بیشتر:

- تست‌های Concurrency و Stress Test گسترده‌تری اضافه می‌کردم.
- Lincheck را برای سناریوهای مناسب بررسی می‌کردم.
- تست همزمانی Expiration Job و عملیات مالی را کامل‌تر می‌کردم.
- تست‌های Duplicate Request برای تمام عملیات را در شرایط Concurrent گسترش می‌دادم.
- تشخیص Duplicate Transaction را به Unique Constraint مربوط به transactionId محدود می‌کردم.
- Check Constraintهای مالی را در Migration کامل‌تر می‌کردم.
- Metrics مربوط به Throughput، Latency، Lock Contention و Connection Pool را اضافه می‌کردم.
- Structured Logging و Distributed Tracing را بررسی می‌کردم.
- زمان Expiration و فاصله اجرای Job را بر اساس Metrics تنظیم می‌کردم.
- Connection Pool و JVM را بر اساس Load Test تنظیم می‌کردم.
- روش‌های Batch Processing برای Expiration Job را بررسی می‌کردم.
- در صورت وجود Bottleneck مشخص، Redis Cache و Distributed Locking را ارزیابی می‌کردم.

هدف من این بوده است که ابتدا یک راهکار ساده، قابل اتکا و قابل تست پیاده‌سازی کنم و سپس بر اساس نیاز واقعی سیستم آن را توسعه دهم، نه اینکه از ابتدا با اضافه کردن ابزارها و Abstractionهای غیرضروری باعث Overengineering شوم.