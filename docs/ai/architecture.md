# Архитектура

Как устроен проект. Описано по коду на коммите `80d00054` (2026-12-20, готовится 9.22.0); приложение не собиралось и не запускалось. Почему что-то решено так — [decisions.md](decisions.md), на чём легко ошибиться — [gotchas.md](gotchas.md).

## Общая схема

```
UI (Compose, ui/)  ──►  ViewModels  ──►  Room (db/)  и  innertube (YouTube)
      │                                        ▲
      ▼                                        │
PlayerConnection  ──►  MusicService (Media3)  ─┴─►  YTPlayerUtils ─► адрес потока
                              │
                              ├─ playback/queues — откуда берутся песни
                              ├─ eq, playback/audio — обработка звука
                              └─ MediaLibrarySessionCallback — Android Auto
```

Одна Activity (`MainActivity`), навигация — Navigation Compose. Зависимости — Hilt, настройки — DataStore, библиотека — Room, воспроизведение — foreground-сервис Media3.

## Модули Gradle

| Модуль | Пакет | Назначение |
|---|---|---|
| `app` | `com.blazify.music` | само приложение |
| `innertube` | `com.blazify.innertube` | внутренний API YouTube Music |
| `betterlyrics` | `com.blazify.music.betterlyrics` | только разбор TTML, нужен модулю `paxsenix`; сам клиент Better Lyrics — в `app`, `BetterLyricsClient.kt` |
| `kugou` | `com.blazify.kugou` | тексты KuGou |
| `lrclib` | `com.blazify.lrclib` | тексты LRCLIB |
| `paxsenix` | `com.blazify.paxsenix` | тексты Paxsenix (Apple Music) |
| `shazamkit` | `com.blazify.shazamkit` | распознавание песен |

### `innertube`

- `InnerTube.kt` — низкий уровень: HTTP-клиент, заголовки, запросы.
- `YouTube.kt` — фасад для приложения: поиск, страницы, плейлисты, лайки, плеер. Методы возвращают `Result`.
- `NetworkRoute.kt`, `NetworkConfig.kt` — proxy и Secure DNS (DNS поверх HTTPS). С 2026-12-30 настроек для них нет, код оставлен ради слияний ([gotchas.md](gotchas.md), «Сеть и потоки»).
- `models/` — ответы API (`response/`), тела запросов (`body/`), renderers; `YouTubeClient.kt` — какими клиентами YouTube можно представляться.
- `pages/` — разбор ответов в страницы: альбом, артист, главная, поиск, подкасты.
- `pages/NewPipe.kt` — мост к библиотеке `com.github.rajendra7169:BlazifyExtractor` (JitPack; цепочка происхождения: Metrolist ← PipePipe Extractor ← NewPipe Extractor).

## Пакеты `app`

Код — в `app/src/main/kotlin/com/blazify/music`.

| Пакет | Что внутри |
|---|---|
| `App.kt` | старт процесса: обработчик падений, снимок настроек, подготовка cipher и PO token, Coil |
| `MainActivity.kt` | каркас UI: нижняя панель, плеер, диалоги, проверка обновлений, ссылки |
| `api` | перевод текстов: DeepL, Mistral, OpenRouter |
| `constants` | ключи настроек (`PreferenceKeys.kt`), размеры, фильтры |
| `db` | Room: `MusicDatabase`, `DatabaseDao`, `daos`, `entities` |
| `di` | модули Hilt и qualifiers |
| `eq` | эквалайзер, AutoEQ |
| `extensions` | функции-расширения |
| `festival` | праздничные оформления |
| `lyrics` | источники текстов и их порядок, разбор, перевод |
| `models` | модели уровня приложения (`MediaMetadata` и другие) |
| `playback` | сервис плеера, очереди, загрузки, Android Auto, таймер сна |
| `quicksettings` | плитка распознавания |
| `recognition` | распознавание песни по микрофону: запись, отпечаток на телефоне, запрос к Shazam на 4-й, 8-й и 12-й секунде; с плитки работает через foreground service |
| `ui` | экраны, компоненты, меню, плеер, тема |
| `utils` | получение потоков, синхронизация, обновления, импорт, отчёты о проблемах |
| `viewmodels` | ViewModel экранов |
| `whatsnew` | карточки «What's new» и правило их показа |

### Самые большие файлы

| Файл | Размер | О чём |
|---|---|---|
| `playback/MusicService.kt` | ~6600 строк, 305 КБ | почти вся логика воспроизведения |
| `ui/screens/HomeScreen.kt` | 167 КБ | главная |
| `MainActivity.kt` | 109 КБ | каркас |
| `ui/player/Player.kt` | ~2260 строк, 104 КБ | экран плеера |
| `db/DatabaseDao.kt` | 89 КБ | все запросы |
| `utils/SyncUtils.kt` | 84 КБ | синхронизация библиотеки |
| `utils/YTPlayerUtils.kt` | 82 КБ | получение потока |

Читать их частями, поиском по имени функции.

### `ui`

- `screens/NavigationBuilder.kt` — все маршруты, строками: `artist/{artistId}`, `settings/content` и т. д.
- `screens/` — главная, поиск, библиотека, артист, плейлисты, эквалайзер, `settings/`, `wrapped/`, `whatsnew/`.
- `player/` — варианты плеера, мини-плеер, очередь, ошибки воспроизведения.
- `component/`, `menu/` — общие элементы и нижние меню; `theme/`, `utils/`.
- Общие объекты передаются через CompositionLocal, например `LocalPlayerAwareWindowInsets`.

## Воспроизведение

1. UI создаёт очередь — реализацию `playback/queues/Queue` (`getInitialStatus`, `hasNextPage`, `nextPage`) и отдаёт её через `PlayerConnection`.
2. `MusicService` ставит песни в ExoPlayer. Скрытые песни, артисты, explicit и видео отсеиваются фильтрами в `Queue.kt`; песня, на которую нажали, не отсеивается фильтрами видео, артистов и скрытых. Списки, выбранные человеком, отличает `Queue.isChosenList()`.
3. Откуда читать, решает `MusicService.createMediaSourceFactory()`: эфир — прямо из сети, файл с телефона — прямо с него, остальное — `SongDataSource`. Он один раз на песню выбирает: скачанное, если оно целое, иначе `createDataSourceFactory()` — кэш плеера → адрес, полученный ранее → `YTPlayerUtils.playerResponseForPlayback()` с ограничением по времени.
4. `YTPlayerUtils` спрашивает YouTube как `WEB_REMIX` (cipher + PO token), затем запасными клиентами: `VISIONOS` → `WEB_CREATOR` (при входе) → `TVHTML5_SIMPLY` → `IOS_PRODUCER` (360p, последний вариант). После отказа `WEB_REMIX` не спрашивают 5 минут, после обрыва потока — 30 минут. Из ответа берётся лучший звук (`utils/BestAudio.kt`), настройки качества нет.
5. Формат песни (itag, длина, громкость) сохраняется в таблицу `format`: по нему выравнивается громкость. Кэш прослушанного помнит свой файл сам (`SongCache`).

Рядом:

- `utils/cipher` — расшифровка подписи и параметра `n`: код плеера YouTube выполняется в WebView, имена функций берутся из таблицы плееров.
- `PlayerConfigStore` — таблица плееров. Источники: файл в assets, затем GitLab автора → jsDelivr (ветка `player-configs`) → `MetrolistGroup/faraday`. Обновляется раз в 6 часов.
- `utils/potoken` — PO token через WebView.
- `RadioPicks`, `RadioSession`, `SkipLog` — чем продолжать очередь.
- `SongCache` — весь доступ к кэшу прослушанного (`@PlayerCache`): целая ли песня, её длина, дослушана ли, чтение, запись, удаление. Длину знает сам кэш, `format` ему не нужен. У песни в кэше куски только одного файла YouTube.
- `BufferAhead` — загрузка следующей песни заранее; `DownloadUtil`, `ExoDownloadService` — загрузки. Скачана ли песня, отвечает только `DownloadUtil.isDownloaded()`: по состоянию загрузки в памяти, а не по отметке в базе. Повреждённая загрузка до перезапуска скачанной не считается. При запуске `settleDownloads()` сверяет с загрузками таблицу `downloaded_file`; список «Скачанные» берётся из неё, только песни с файлом в `Music`.
- `SongRepack` — делает из готовой загрузки обычный файл `.opus` или `.m4a`, без перекодирования и тегов; Ogg пишет `OggOpusWriter`, M4A — `Mp4Muxer` из Media3.
- `SongTags` — папка, имя файла и теги скачанной песни, без Android; `AlbumLookup` — данные её альбома, из базы или с YouTube. Записывает теги и обложку в файл `LocalFileTags.fill()`.
- `SongFiles` — собирает из этого готовый файл и кладёт его в `Music`, по одной песне; при запуске доделывает прерванное. Вызывает его `DownloadUtil`. Плеер эти файлы пока не читает ([music-files.md](music-files.md), раздел 5, «Шаг 4»).
- `DownloadFailures` — уведомления о песнях, которые не скачались или не записались в `Music`, по одному на каждый случай. Сообщают ему `DownloadUtil` и `SongFiles`.
- `utils/OfflineSongs` — что играет без сети: `all()` — все такие песни и где они лежат, `has()` — одна песня. Он же следит за их обложками: `tidyCovers()` — сверка при старте сервиса, после загрузок, удаления и «Очистить кэш», `saveCovers()` — сразу для одной песни.

### Кэши

| Кэш | Папка | Правило |
|---|---|---|
| `@PlayerCache` | `filesDir/exoplayer` | LRU, 512 МБ |
| `@DownloadCache` | `filesDir/download` | без вытеснения |
| изображения (Coil) | `cacheDir/coil` | LRU, 256 МБ |
| `OfflineCovers` | `filesDir/covers` | обложки скачанных и целых песен из кэша, их альбомов и исполнителей, 1080 px; предела нет, лишние стирает сверка (`OfflineSongs.tidyCovers()`) |
| `KeptArtistPages` | `cacheDir/artist_pages` | последние 100 страниц артистов |
| `KeptHome` | `filesDir/kept_home.json` | последняя Главная, до 3 дней |

## База данных

Room, файл `song.db`, `InternalDatabase` версии 40; схемы — `app/schemas`.

- **Таблицы (16):** Song, Artist, Album, Playlist; связи SongArtistMap, SongAlbumMap, AlbumArtistMap, PlaylistSongMap, RelatedSongMap; DownloadedFile (скачанные песни), Format, Lyrics, Event, SearchHistory, RecognitionHistory, SpeedDialItem.
- **Views (3):** SortedSongArtistMap, SortedSongAlbumMap, PlaylistSongMapPreview.
- **Обёртка `MusicDatabase`** делегирует методы DAO. `query { }` и `transaction { }` выполняются асинхронно, ошибку пишут в лог и дальше не передают. Нужен результат или ошибка — `withTransaction`.
- **Миграции:** сейчас ни одной, UltraMuz начался с версии 40, миграции автора 1→40 удалены ([decisions.md](decisions.md)). С 2026-12-31 наша схема 40 не та, что у автора: в ней нет четырёх таблиц и 33 колонок, а с 2027-01-02 есть своя таблица `downloaded_file`, поэтому базу Blazify и прежних сборок приложение не откроет ([gotchas.md](gotchas.md)). Перед обновлением схемы файл базы копируется в `filesDir/database_backups`.
- `fallbackToDestructiveMigration()` убран 2027-01-02: без пути миграции приложение не запустится, но базу не сотрёт.

## Настройки

- DataStore `settings`; ключи `XxxKey` — в `constants/PreferenceKeys.kt`.
- В Compose — `rememberPreference(Key, defaultValue)` и `rememberEnumPreference`. Первый кадр берётся из `settingsSnapshot`, а не из значений по умолчанию.
- Запись вне Compose — `safeDataStoreEdit { }`: создаёт папку и ловит `IOException`.
- `dataStore.get(key, default)` блокирует поток (`runBlocking`).

## Резервная копия

Описано по коду 2026-12-26; копия и восстановление без входа в аккаунт проверены на Samsung S24 Ultra 2027-01-02. «Настройки → Резервное копирование»: экран — `BackupAndRestore.kt`, логика — `backup()` и `restore()` в `BackupRestoreViewModel.kt`. Создаётся только вручную, в место, выбранное в системном окне.

**Формат:** ZIP без шифрования, имя `<имя приложения>_yyyyMMddHHmmss.backup`. Внутри `settings.preferences_pb` (DataStore, protobuf) и `song.db` с `-wal` и `-shm`. Перед копированием базы — `checkpoint()`; при восстановлении `-wal` и `-shm` пропускаются.

| | Что |
|---|---|
| Попадает | все таблицы базы; все ключи DataStore, в том числе cookie YouTube, API-ключи переводчиков |
| Не попадает: файлы | скачанное и кэш плеера, индекс загрузок (`exoplayer_internal.db`), сами локальные файлы, свои обложки локальных плейлистов (лежат в `cacheDir`, в базе только ссылка) |
| Не попадает: SharedPreferences | профили эквалайзера (`nanosonic_eq_profiles`), bass boost, virtualizer и реверберация (`blazify_audio_effects`) |

**Восстановление:**

1. `previewBackup()` достаёт cookie из файла, `fetchAccountInfoFromBackup()` спрашивает по нему аккаунт у YouTube для окна подтверждения.
2. Проверяется версия базы из копии: новее текущей или старше `InternalDatabase.OLDEST_VERSION` (40) — отказ, прежние данные остаются. Потом база из копии открывается на пробу (`InternalDatabase.canOpen()`), и миграции, если они есть, проходят уже на ней. Не открылась — тоже отказ.
3. Сервис плеера останавливается. Загрузки этого телефона переносятся в базу из копии (`InternalDatabase.keepDownloads()`), остальное в базе и настройки заменяются целиком, без слияния. Сохранённая очередь удаляется, приложение перезапускается.

- **Осторожно:** cookie YouTube лежит в файле открытым текстом, это доступ к аккаунту. Чужим не передавать, к issue не прикладывать.
- Вход сохраняется: экран всегда вызывает `restore()` с `clearAuthData = false`.
- Отдельно от этого: копии базы перед миграцией («База данных»), из интерфейса их не восстановить; системный бэкап Android (`allowBackup`) без скачанного, кэша, обложек и индекса загрузок — `backup_rules.xml`, `data_extraction_rules.xml`.

## Тексты песен

`LyricsProviderRegistry` хранит источники и порядок. По умолчанию: Paxsenix → LrcLib → BetterLyrics → YouTubeSubtitle → YouTube → KuGou. Порядок обоснован комментарием в файле; пользователь может его менять.

- Окно — `LyricsDialog.kt`, открывает его `lyricsSong` в `Player.kt`. Метки времени убирает `plainLyrics()` в `LyricsFormat.kt`, список источников — `LyricsSourceDialog` в `LyricsComponents.kt`.
- Ищет и сохраняет текст `LyricsHelper.saveLyrics()`. Вызывают его `MusicService` — когда песня заиграла (заодно для следующей в очереди) и когда появилась новая сеть (`reconnections`), и `DownloadUtil` — когда песня скачалась. «Не найдено» не сохраняется.
- Кнопка «Текст» и карточка темы Ring работают, только если у песни есть сохранённые слова: `hasLyrics` в `Player.kt`, `LyricsEntity.words()`.
- Найденный текст лежит в таблице `lyrics` вместе с переводом, поэтому открывается без сети. У песен, которые человек хранит, текст остаётся всегда, у остальных — 500 последних: лишние удаляет `saveLyrics()`, сохраняя новый ([decisions.md](decisions.md)).
- Список источников опрашивает `LyricsMenuViewModel`. Перевод — `LyricsTranslationHelper`: сервис и ключ из настроек, язык приложения; хранится в `LyricsEntity.translatedLyrics`, по строке на каждую непустую строку текста.
- Время строк по-прежнему нужно карточке темы Ring и поиску припева для итогов года (`ChorusFinder.kt`).

## Внешние сервисы

| Для чего | Что |
|---|---|
| музыка | YouTube / InnerTube, Return YouTube Dislike |
| тексты | LRCLIB, KuGou, Better Lyrics, Paxsenix |
| перевод текстов | DeepL, OpenRouter, Mistral |
| импорт плейлистов | Spotify, Apple Music, YouTube Music, Deezer, только по ссылке (`utils/PlaylistSources`, `Spotify*`) |
| звук | AutoEQ (данные с GitHub) |
| распознавание | Shazam |
| обновления | GitHub Releases форка |

## Сборка

### Flavors

Остался один — `foss`, с апдейтером (`UPDATER_AVAILABLE`). Его имя входит в задачи Gradle и путь к APK. Ещё два flavor автора удалены: `gms` вместе с Google Cast, `izzy` (F-Droid и IzzyOnDroid, без апдейтера) вместе с `fastlane/` ([decisions.md](decisions.md)).

### Параметры

| Что | Где |
|---|---|
| подпись release | `app/keystore/release.keystore` + `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` из переменных окружения или `local.properties`; без них — debug-ключ |
| имя и id сборки | `BLAZIFY_APPLICATION_ID`, `BLAZIFY_APP_NAME` |
| debug-ключ | `BLAZIFY_DEBUG_KEYSTORE_PATH`, `…_PASSWORD`, `BLAZIFY_DEBUG_KEY_ALIAS`, `…_PASSWORD` |
| проверка окон | `-PforceFestival=diwali`, `-PforceStarPrompt=true`, `-PforceUpdatePrompt=true` |
| отчёты Compose | `-PenableComposeCompilerReports=true` |

Gradle: heap 4 ГБ, параллельная сборка, configuration cache; build cache выключен.

## Строки и переводы

- `res/values/strings.xml` — унаследованные строки, `res/values/blazify_strings.xml` — новые. Новую строку добавлять в `blazify_strings.xml`.
- Переводы — `res/values-*` с теми же двумя файлами, у вариантов `bn-rIN` и `en-rCA` только `strings.xml`. Всего 40 языков вместе с английским, все слева направо; неполных нет ([decisions.md](decisions.md)). У автора ведутся через Weblate; отсутствие перевода lint не считает ошибкой (`app/lint.xml`).
- Changelog в приложении — `app/src/main/assets/changelog.json` и релизы репозитория с GitHub. У автора файл собирает скрипт, у нас он пуст, а скрипт удалён ([decisions.md](decisions.md)).
- Карточки «What's new» — новый `WhatsNewRelease` сверху списка в `WhatsNewCatalog.kt` и строки к нему; версия — это версия Blazify, в `main` её сравнивают с `BLAZIFY_VERSION`, а не с `versionName` ([decisions.md](decisions.md)).

## Тесты

Unit-тесты — `app/src/test` (39 файлов), `innertube/src/test`, `betterlyrics/src/test`. Инструментальных тестов и CI в репозитории нет.
