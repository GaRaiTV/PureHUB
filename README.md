<p align="center"><img src="app/src/main/res/drawable-nodpi/art.png" width="96" alt="PureHUB"></p>
<h1 align="center">PureHUB</h1>
<p align="center">Личный дневник привычек для Android · A private habit journal for Android<br>Русский · English · Türkçe</p>

<p align="center"><a href="https://github.com/GaRaiTV/PureHUB/releases/download/v1.1.1/PureHUB-1.1.1-b15.apk"><strong>⬇ Скачать APK · Download APK · 1.1.1</strong></a><br>Android 12+ · 5.9 MB · <a href="https://github.com/GaRaiTV/PureHUB/releases/tag/v1.1.1">Описание · Release notes</a></p>

[Русский](#ru) · [English](#en) · [История изменений · Changelog](CHANGELOG.md) · [Все загрузки · Downloads](https://github.com/GaRaiTV/PureHUB/releases)

| Главная · Home | Календарь · Calendar | Поддержка · Support | Настройки · Settings |
|:---:|:---:|:---:|:---:|
| ![Счётчик · Counter](docs/fourteen-home.jpg) | ![Год · Year](docs/fourteen-year.jpg) | ![Практики · Exercises](docs/fourteen-support.jpg) | ![Тема · Theme](docs/glass-settings.jpg) |

<a id="ru"></a>
## Русский

Отслеживай до пяти привычек, отмечай настроение и смотри, сколько дней подряд тебе удаётся придерживаться своего решения. PureHUB работает офлайн, без аккаунта, рекламы и аналитики.

- **Главная.** Листай счётчики, меняй единицы времени и следи за личной целью. Удерживай кольцо, чтобы изменить привычку.
- **Календарь.** Посмотри на год целиком или открой месяц. Нажми на день для заметки. В статистике видны серии и экономия.
- **Поддержка.** Если трудно, попробуй дыхательную практику, запусти короткий таймер или перечитай свои причины. Здесь же находятся дневник, награды и обратный отсчёт до события.
- **Настройки.** Выбери тему, оформи виджеты и настрой уведомления. Приложение само регулирует нагрузку от визуальных эффектов.

**Обновление.** Сначала открой «Настройки → Резервная копия → Сохранить копию». Сохрани файл отдельно. Скачай APK и выбери «Обновить». Если Android не предлагает обновление, не удаляй старое приложение и не очищай данные. На Android 8–11 оставь установленную версию.

<a id="en"></a>
## English

Track up to five habits, log your mood and see how long you have kept a commitment. PureHUB works offline without an account, ads or analytics.

- **Home.** Swipe between counters, switch time units and track a personal goal. Hold the ring to edit a habit.
- **Calendar.** View a full year or open a month. Tap a day to add a note. Statistics shows streaks and savings.
- **Support.** When a craving hits, try a breathing exercise, start a short timer or revisit your reasons. The journal, achievements and event countdown are here too.
- **Settings.** Pick a theme, customize widgets and manage notifications. PureHUB automatically adjusts visual effects to reduce rendering load.

**Updating.** Open Settings → Backup and save a separate copy of your data. Download the APK and select Update. If Android does not offer an update, keep the existing app and its data. On Android 8–11, keep your installed version.

## Виджеты · Widgets

<p align="center"><img src="docs/fourteen-gallery.jpg" width="220" alt="Галерея · Gallery"> <img src="app/src/main/res/drawable-en-nodpi/sample_ring.png" width="200" alt="Кольцо · Ring"> <img src="app/src/main/res/drawable-en-nodpi/sample_wide.png" width="280" alt="Список · List"></p>

Девять макетов с предпросмотром. Настрой подпись, оформление и порядок строк. Вид на рабочем столе зависит от лаунчера.

Preview nine layouts. Customize the caption, appearance and row order. The final appearance depends on your launcher.

## Версии · Versions

| Версия · Version | Android | Файлы · Files |
|---|---|---|
| 1.1.1 · 15 | 12+ | [Текущая · Current APK](https://github.com/GaRaiTV/PureHUB/releases/download/v1.1.1/PureHUB-1.1.1-b15.apk) |
| 1.1.0 · 14 | 8+ | [Только исходники · Source only](https://github.com/GaRaiTV/PureHUB/tree/2919f8e72aeb45768d5f6b9cbbf0a2f57ede05cc) |
| 1.0.9 · 13 | 8+ | [Только исходники · Source only](https://github.com/GaRaiTV/PureHUB/tree/f678398535c7d8c2945f626fdd8b6ac47db7539a) |
| 1.0.5 · 9 | 8+ | [Архив · Classic APK](https://github.com/GaRaiTV/PureHUB/releases/download/v1.0.5/PureHUB-1.0.5-b9.apk) |

## Сборка и проверки · Build and checks

JDK 21 · Android SDK 36 · Kotlin · Jetpack Compose

```sh
./gradlew testDebugUnitTest lintDebug lintPreview assemblePreview
```

135 основных тестов и 4 проверки переноса пройдены. Lint без замечаний. Замеры выполнены в Robolectric. Обновление поверх старых версий и плавность на физических устройствах требуют проверки. Локальная сборка подписывается вашим отладочным ключом.

135 main tests and four migration checks passed. Lint reported no issues. Benchmarks ran in Robolectric. In-place updates and smoothness on physical devices still need verification. Local builds use your own debug signing key.

[Руководство · Guide (RU)](GUIDE.ru.md) · [Проверки · Test report (RU)](TESTING.md) · [Конфиденциальность · Privacy (RU)](PRIVACY.md)

## Связь · Contact

[Сообщить об ошибке · Report an issue](https://github.com/GaRaiTV/PureHUB/issues) · [purehub.app@gmail.com](mailto:purehub.app@gmail.com)

Поддержать автора можно в настройках приложения. Не публикуй личные записи и резервные копии в Issues.

You can support the developer in Settings. Keep personal notes and backup files out of public issues.
