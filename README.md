# vovk-data — Уніфікований механізм запитів даних для JVM/Java

Описаний у репозиторії проєкт — багатомодульна Java-бібліотека для уніфікованого доступу до даних, що зберігаються в різних джерелах (реляційні БД, структуровані файли, колекції у пам'яті). Мета — забезпечити єдиний API для CRUD-операцій, DSL для запитів, валідацію та механізми перетворення даних між форматом сховища та Java-сутністю.

-----------------

Зміст цього README:

- Опис проєкту
- Основні можливості
- Структура репозиторію (модулі)
- Вимоги
- Збирання, тестування та запуск локально
- Інформація про CI (GitHub Actions)
- Релізи та синхронізація версій

-----------------

Проєкт оформлений як багатомодульний Gradle-проєкт. Основна ідея — одна модель сутностей, але кілька адаптерів/менеджерів для різних джерел даних.

Короткий опис проблеми
---------------------
У сучасних додатках дані можуть зберігатися в різних місцях: реляційні бази (PostgreSQL, Oracle, H2), структуровані файли (JSON, XML, CSV) або просто в пам'яті. Різні технології мають різні API, що приводить до дублювання коду. Мета цього проєкту — надати уніфікований механізм доступу до даних для зменшення дублювання та спрощення розробки.

Основні можливості
------------------
- Опис сутностей через анотації (@Entity, @Column, @PrimaryKey, @Validate)
- Уніфікований API (EntityManager) для CRUD-операцій
- DSL для побудови запитів (фільтри, сортування, агрегації, посторінковість)
- Підтримка адаптерів: JDBC (vovk-orm), файлові адаптери (vovk-data-files), in-memory (vovk-data-in-memory)
- Механізми валідації та кешування (L1 cache)
- Мапінг об'єктів <-> проміжне представлення (Row / DataStore)

Структура репозиторію
---------------------
Корінь містить Gradle wrapper і файли конфігурації. Основні підпроєкти/модулі:

- `vovk-data-core` — базовий модуль: контракти, анотації, DSL, механізми валідації і мапінгу
- `vovk-data-files` — адаптер для JSON / XML / CSV (читання, запис, атомарні оновлення файлів)
- `vovk-data-in-memory` — in-memory реалізація сховища і менеджера сутностей
- `vovk-orm` — адаптер для реляційних БД через JDBC (діалекти, SQL builder)

Вимоги
-------
- JDK 21 або сумісна версія
- Gradle (використовується Gradle Wrapper `./gradlew`)
- Docker (опціонально, для запуску CI локально через `act`)

Збирання та тестування локально
-------------------------------
1) Клон або перехід у кореневу папку проєкту:

```bash
cd /home/nazarius/pet-projects/vovk-data
```

2) Перевірити форматування (Spotless):

```bash
./gradlew spotlessCheck --no-daemon
```

3) Запустити тести / зібрати артефакти:

```bash
# Запуск всіх тестів
./gradlew test --no-daemon

# Повна збірка всіх модулів
./gradlew build --no-daemon
```

Якщо у CI виникає помилка: "Unable to access jarfile ... gradle-wrapper.jar", переконайтеся що у репозиторій додано Gradle wrapper артефакти (зокрема `gradle/wrapper/gradle-wrapper.jar`) або додайте крок у CI для відновлення wrapper (див. секцію CI нижче).

Приклади використання бібліотеки
--------------------------------
Після підключення модуля `vovk-data-core` (і потрібних адаптерів) у вашому проєкті, ви описуєте сутність анотаціями та використовуєте відповідний менеджер:

```java
@Entity(name = "users")
public class User {
    @PrimaryKey
    private Long id;

    @Column(name = "username")
    private String username;

    @Validate(notNull = true)
    private String email;

    private int age;

    @ManyToOne
    private City city;

    // гетери: getId(), getUsername(), getAge(), getCity() ...
}

// CSV-файли в директорії; для БД — new JdbcEntityManager(dataSource, SchemaMode.UPDATE)
EntityManager manager = new CsvEntityManager(Path.of("data"));
manager.save(user, User.class);

// Поля задаються посиланнями на гетери, тому перейменування гетера виявить компілятор
List<User> adults = manager.query(User.class)
        .where(gt(User::getAge, 18))
        .sort(Sort.asc(User::getUsername))
        .limit(50)
        .list();

// Агрегації: sum, avg, min, max
Double averageAge = manager.query(User.class).avg(User::getAge);

// Групування
List<Group> groups = manager.query(User.class)
        .groupBy(User::getCity)
        .select(count(), max(User::getAge));
for (Group group : groups) {
    City city = group.get(User::getCity);
    long users = group.get(count());
}
```

Умови (`gt`, `eq`, `like` ...) — статичні методи класу `Conditions`, агрегації для груп — класу `Aggregates`. Замість гетера можна вказати назву колонки: `gt("age", 18)`.

Конкретні приклади і API — у коді модулів `vovk-data-core` та тестах → перегляньте `src/main/java` і `src/test/java` у відповідних підпроєктах.

CI (GitHub Actions)
-------------------
У цьому репозиторії налаштований workflow GitHub Actions (KLox CI / KLox CI ім'я). Основні кроки:

- checkout
- setup JDK 21 (Temurin)
- кешування Gradle
- перевірка прав на `gradlew`
- відновлення/генерація Gradle Wrapper (якщо `gradle-wrapper.jar` відсутній)
- `spotlessCheck`
- `./gradlew test`
- `./gradlew build`

Запуск CI локально
------------------
Якщо потрібно реплікувати GitHub Actions локально, використовуйте `act` (пакет, що емулює GitHub Actions у Docker):

```bash
# встановлення act (приклад для Linux)
curl -s https://raw.githubusercontent.com/nektos/act/master/install.sh | sudo bash

# запуск workflow
act push -j build
```

Релізи та синхронізація версій
------------------------------
Репозиторій включає автоматизований `release` workflow, який:

- Оновлює версію у `build.gradle.kts` (або іншому центральному місці версії) під час запуску
- Коммітить зміну, створює git tag (наприклад `v1.0.0`) і створює GitHub Release

Інструменти релізу очікують налаштовані секрети (якщо потрібне публікування в зовнішнє Maven-репо): `MAVEN_USERNAME`, `MAVEN_PASSWORD`.

Як вручну створити тег і реліз:

```bash
git tag -a v1.0.0 -m "Release v1.0.0"
git push origin v1.0.0
# або через GitHub UI створити Release з тегом
```

Поради щодо помилок CI з gradle-wrapper.jar
--------------------------------------------
Якщо wrapper файл не закомічено в репозиторій та CI повідомляє про відсутність `gradle-wrapper.jar`, два варіанти:

1. Додати `gradle/wrapper/gradle-wrapper.jar` до репо (зміна .gitignore) — простіше для CI
2. У workflow додати крок, який генерує wrapper на рантаймі:

```yaml
- name: Restore/Generate Gradle Wrapper
  run: |
    if [ ! -f gradle/wrapper/gradle-wrapper.jar ]; then
      ./gradlew wrapper --no-daemon || true
    fi
```

В цьому проєкті у workflow передбачено відновлення wrapper, щоб не вимагати додавання jar у VCS.


Ліцензія
--------
Цей проєкт публікується як відкритий (open-source). Будь-хто може використовувати, змінювати та розповсюджувати код з цього репозиторію.


Контакт/додаткова інформація
----------------------------
Репозиторій у GitHub: https://github.com/nazariusPr/vovk-data




