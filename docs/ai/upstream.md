# Upstream

Что известно об исходном проекте. Данные GitHub и git — на 2026-12-23, числа устаревают; перед важным решением проверить заново.

## Паспорт

| | |
|---|---|
| Репозиторий | [rajendra7169/blazify](https://github.com/rajendra7169/blazify), создан 2026-07-15 |
| Автор | Rajendra Pandey (`rajendra7169`), ведёт проект один |
| Лицензия | GPL-3.0 |
| Сайт | [rajendra7169.github.io/blazify](https://rajendra7169.github.io/blazify/), исходники у автора в `docs/`; в форке удалены |
| Stars / forks | 296 / 23 |
| Где распространяется | GitHub Releases, F-Droid, IzzyOnDroid, Obtainium |
| Issues, discussions | открыты; wiki и `CONTRIBUTING` нет |
| CI | в `.github` только шаблоны issues, workflows нет |

Ветки: `main`, `player-configs` (таблица плееров, её скачивает приложение), `release/9.17.0`, `weblate-blazify-app`.

Рядом у автора: `BlazifyExtractor` (библиотека потоков, нужна для сборки), `blazify-ios`, `blazify-desktop`, `blazify-together-server`.

## Форк

- `efimov-r/UltraMuz` (до 2026-12-28 — `efimov-r/blazify`), публичный. Remotes: `origin` — форк, `upstream` — репозиторий автора.
- При клонировании 2026-12-23 `main` совпадал с `upstream/main`.
- Issues в форке включены с 2026-12-28, GitHub Pages выключены.

## Происхождение

InnerTune → Metrolist → Blazify. Сказано в `NOTICE` и README.

- На GitHub Blazify не оформлен форком, общей git-истории с Metrolist нет: история начинается с `335cc9ac` «Initial commit: Blazify music player». Слить Metrolist через `git merge` нельзя.
- 306 Kotlin-файлов несут строку `Metrolist Project (C) 2026` — они пришли оттуда.
- Metrolist 14.x перешёл на Kotlin Multiplatform, структуры проектов разошлись.

**Автор за Metrolist следит:**

- `fc500d40` (2026-12-11) — исправление для Android 17 со ссылками «as Metrolist #5934» и «as Metrolist 4eb850cf»;
- таблица плееров YouTube сливается из `MetrolistGroup/faraday` и берётся оттуда напрямую как запасной источник;
- `6e5ced32` — вернул строку Metrolist в 27 файлов, где она потерялась при переименовании.

То есть отдельные решения переносятся вручную, целиком проект не синхронизируется.

## Активность

- 1204 коммита автора без merge: июль–август 205, сентябрь–октябрь 525, ноябрь–декабрь 474.
- Другие участники заметно реже: французский перевод (`Mickael81`), окно «What's new» (`Rupak321`), Blaze Together (`ahamviraj`), безопасность сети (`orlear`).
- Проект держится на одном человеке.

### Релизы

| Версия | Тег | Версия | Тег |
|---|---|---|---|
| 9.12.3 | 2026-07-19 | 9.15.0-beta.1, beta.2 | 2026-09-20, 09-21 |
| 9.12.4 | 2026-08-26 | 9.16.0-beta.1 | 2026-09-21 |
| 9.12.5 | 2026-09-01 | 9.16.0 | 2026-09-26 |
| 9.12.6 | 2026-09-02 | 9.18.0 | 2026-10-30 |
| 9.13.0 | 2026-09-04 | 9.19.0 | 2026-11-15 |
| 9.13.2 | 2026-09-06 | 9.20.0 | 2026-12-02 |
| 9.13.3 | 2026-09-08 | 9.21.0 | 2026-12-12 |
| 9.14.0 | 2026-09-15 | 9.22.0 | 2026-12-28, не вливаем |

9.17.0 выпущена из отдельной ветки `release/9.17.0`: тег `v9.17.0` указывает на коммит от 2026-10-09 и в историю `main` не входит, поэтому приходит только с `git fetch upstream`.

- `versionCode` растёт на единицу: 9.21.0 — это 166. Коммит релиза называется «9.21.0 (166)».
- Файлы релиза: `Blazify.apk` (foss), `Blazify-gms.apk`, `Blazify-gms-<версия>.apk`, `Blazify-izzy-<версия>.apk`. Имена без версии нужны постоянным ссылкам.
- 9.12.4 подписана новым ключом: поверх более старых не ставится (`MIGRATION.md`).

Что автор обновляет к релизу: `versionCode` и `versionName`, `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, `changelog.json`, карточки `WhatsNewCatalog`, `ROADMAP.md`.

## Планы автора

Из `ROADMAP.md`; в форке файл удалён, читать `git show upstream/main:ROADMAP.md`:

- **Planned:** уведомления о новых релизах, поиск внутри текста песни.
- **Considering:** анимированные обложки, сохранение в хранилище телефона, импорт лайков YouTube, новая тема плеера, свой сервер (Subsonic, Jellyfin), Android TV.

## Открытые issues

Всего 17 на дату проверки.

| Issue | О чём |
|---|---|
| #85 | импорт CSV завершается, а плейлист пуст; у нас импорт из файлов удалён |
| #84 | импортированный плейлист: после удаления песни пропадают обложка и кнопка правки |
| #83 | импорт CSV: предпросмотр перевёрнут, трудно сопоставить столбцы; у нас удалён |
| #81, 80, 79 | Android Auto: обложки без сети, «Source error» без сети, размытые значки в «More» |
| #78, 49, 25 | загрузка плейлистов и альбомов, загрузки в хранилище телефона |
| #74 | медленная сеть, просьба о proxy для сервера |
| #73 | не загружаются свои песни |
| #72 | песни не играют; в `main` есть исправление `4a58d667`, issue ещё открыт |
| #66 | импорт из SoundCloud |
| #53 | анимированные обложки Apple Music |
| #77, 76, 33 | из заголовка тема не видна |

## Pull requests

Наши PR автор принимать отказался, с 2026-12-29 мы их не делаем ([decisions.md](decisions.md)).

На 2026-12-23 из шести PR с кодом от людей он слил три, каждый — за срок от нескольких часов до полутора суток. Разбор — [pull-requests.md](pull-requests.md).

## Как подтянуть изменения

С 2027-01-01 берём только правки доступа к YouTube Music, релизы целиком не вливаем ([decisions.md](decisions.md)).

```
git fetch upstream
git log --oneline f979605b..upstream/main
git log --oneline f979605b..upstream/main -- innertube gradle/libs.versions.toml app/src/main/kotlin/com/blazify/music/utils/YTPlayerUtils.kt app/src/main/kotlin/com/blazify/music/utils/ConnectionHealth.kt app/src/main/kotlin/com/blazify/music/utils/cipher app/src/main/kotlin/com/blazify/music/utils/potoken
```

- **Просмотрено по** `f979605b` (9.22.0): доступ к YouTube там не менялся, брать нечего. Просмотрел новое — поправить hash здесь и в командах. Последнее слияние целиком — `d5923420`.
- Первый список просматривать по заголовкам: правка потока бывает и в `MusicService.kt` или `DownloadUtil.kt`.
- Как брать (предложил агент, ещё не пробовали): коммит только про YouTube — `git cherry-pick -x <hash>`; в общем коммите релиза — перенести вручную только нужные файлы и куски. `git merge upstream/main` не делать: он принесёт всё остальное.
- Из `gradle/libs.versions.toml` нужна только версия `extractor` (BlazifyExtractor), она же записана в `innertube/build.gradle.kts`.

**Всё ниже — на случай слияния целиком.** При переносе отдельной правки из этих списков важно одно: что в тех же файлах не возвращать.

Возможный конфликт — `.gitignore`: в форке добавлены две строки. Файлы памяти с upstream не пересекаются.

После релиза автора будет конфликт в `versionCode` и `versionName` (`app/build.gradle.kts`): свои номера оставить, а его версию вписать в `BLAZIFY_VERSION`, иначе новые карточки «Что нового» не покажутся. В `changelog.json` и `README.md` тоже оставить своё, `ROADMAP.md` и `MIGRATION.md` — удалёнными.

Конфликт «файл изменён у автора, удалён у нас» — это почти всегда код без обращений, убранный 2026-12-28 ([decisions.md](decisions.md)). Оставить удалённым, если автор не начал его использовать.

В файлах строк (`strings.xml`, `blazify_strings.xml`, все языки) тогда же удалены 247 строк и 4 plurals без обращений, поэтому конфликты там будут часто:

- новые и исправленные строки автора взять, удалённые не возвращать;
- переводы проверять и без конфликта: 2026-12-29 японский пришёл чисто, но из 206 новых строк файла у нас нужны были только 9. Лишнее — то, чего нет в `values/` или что помечено там `translatable="false"`;
- автор начал использовать удалённую строку — вернуть её на всех языках из его версии. Если её нет в `values/`, сборка упадёт, а если только в переводе — молча покажет английский текст.

Код для старых установок и «новый дизайн плеера» удалены тогда же:

- **`MusicDatabase.kt`, `app/schemas`:** миграции 1→40 и схемы 1–39 не возвращать. Новые миграции автора, с 40 и дальше, брать с их номерами, но `40.json` оставить нашим: в нём нет четырёх таблиц и 30 колонок, и по нему Room строит следующий шаг. Файл схемы автора не брать, нашу Room создаст при сборке. `OLDEST_VERSION` остаётся 40. Слить без конфликта, но без нужной миграции — значит стереть библиотеку ([gotchas.md](gotchas.md)), поэтому после слияния сверить `version` и список `autoMigrations`.
- **`Player.kt`, `Queue.kt`:** ветку `if (useNewPlayerDesign)` оставить удалённой, правки автора переносить только в оставшуюся раскладку. Её код сдвинут на один отступ влево, поэтому git видит конфликт и там, где его нет: помогает `git merge -Xignore-space-change upstream/main`.
- Новая одноразовая чистка старых данных у автора нужна, только если исправляет то, что могло появиться и у нас.

Сайт автора и ссылки на него удалены тогда же ([decisions.md](decisions.md)):

- `docs/` (кроме `docs/ai/`), `website-i18n/`, `site_i18n.py` и `publish_backup.py` оставить удалёнными. Новые страницы сайта приходят без конфликта: после слияния проверить, что в `docs/` лежит только `ai/`.
- Ссылки на плейлист, приглашения и QR-код в `MainActivity.kt`, `PlayerMenu.kt`, `PlaylistMenu.kt`, `PlaylistScreenMenus.kt`, `LocalPlaylistScreen.kt` и manifest не возвращать.

Google Cast и flavor `gms` удалены тогда же ([decisions.md](decisions.md)):

- `app/src/gms`, `app/src/foss` и `app/src/izzy` (удалён 2026-12-29) оставить удалёнными. Новый файл там приходит без конфликта: после слияния проверить, что этих папок нет.
- В коде автора ветку `if (isCasting)` отбросить, оставить ту, что после `else`. `isEffectivelyPlaying` заменить на `isPlaying`, `effectivePosition` в `Player.kt` — на `position`.
- Новый экран автора с `isEffectivelyPlaying` вольётся без конфликта, но не соберётся. Исправление то же.

Тема плеера Video Art удалена тогда же ([decisions.md](decisions.md)):

- `VideoArt.kt`, `VideoArtDemo.kt` и папки `videoart/` в `innertube` (код, тесты, ресурсы) оставить удалёнными. Новый файл в `videoart/` приходит без конфликта: после слияния проверить, что этих папок нет.
- В `Player.kt` и `PlayerDesignScreen.kt` автора ветки `PlayerDesign.VIDEO` отбросить, `fillsScreen` заменить на `== PlayerDesign.FULL_ART`.
- В `YTPlayerUtils.kt`, `InnerTube.kt`, `YouTube.kt` и `YouTubeClient.kt` не возвращать `videoStreamUrl`, `videoArtMusicSearch`, `webSearch`, `videoArtMusicRows`, `videoArtWebRows` и `ORIGIN_YOUTUBE`. Остальные правки автора в этих файлах брать целиком.
- Автор добавил новую тему плеера — исправить число и список в `whats_new_core_player_designs_title` и `_desc`: у нас их три, у него семь. Нужна ли новая тема, решает пользователь.

3D-звук удалён тогда же ([decisions.md](decisions.md)):

- `Spatializer.kt`, `SpatialAudioProcessor.kt`, `SpatialSoundDemo.kt`, `SpatializerTest.kt` и иконки `spatial_*.xml`, `headphones_small.xml` оставить удалёнными. Иконку вернуть, если автор начал использовать её в другом месте.
- В `MusicService.kt`, `PlayerMenu.kt`, `PlayerSettings.kt`, `BugReport.kt` и файлах «Что нового» не возвращать всё со `spatial` в имени. `Virtualizer` и `eq_virtualizer` — это эквалайзер, их правки брать.
- После слияния искать `spatial` по `app/src` без учёта регистра: остаться должен только `baseline-prof.txt`.

Blaze Together удалён 2026-12-29 ([decisions.md](decisions.md)):

- Пакет `listentogether/` с тестами, `ListenTogetherScreen.kt`, `ListenTogetherSettings.kt`, `ListenTogetherViewModel.kt`, `TogetherDemo.kt`, `proto/` и `app/generate_proto.sh` оставить удалёнными. Новый файл там приходит без конфликта: после слияния проверить, что этих папок нет.
- В коде автора `if (!isListenTogetherGuest) { … }` и `if (!isGuest) { … }` раскрыть: оставить содержимое без проверки. Ветки для гостя, `toggleMute()` и параметр `isListenTogetherGuest` отбросить. Наш код сдвинут на отступ влево, поэтому помогает `git merge -Xignore-space-change upstream/main`.
- В `app/build.gradle.kts` не возвращать `generateProto` и `protobuf-kotlin-lite`, а `protobuf-javalite` оставить ([gotchas.md](gotchas.md)).
- Новые строки автора про комнаты (`listen_together_*`, `together_*`) не брать, кроме `together_paste`.
- После слияния искать `listentogether`, `listen_together` и `isGuest` по `app/src` без учёта регистра: остаться должен только `baseline-prof.txt`.

Discord удалён 2026-12-29 ([decisions.md](decisions.md)):

- Пакет `discord/` с тестами, `DiscordSettings.kt` и `discord.xml` оставить удалёнными. Новый файл там приходит без конфликта: после слияния проверить, что папки нет.
- В `MusicService.kt` не возвращать `syncDiscordState()`, `updateDiscordRPC()`, `fetchArtistThumbnail()`, опрос раз в 5 секунд и таймеры `screenOffTimeout` и `pauseTimeout`.
- Не возвращать `DiscordOAuthActivity` в manifest, `DISCORD_APP_ID` и `libs.browser` в `app/build.gradle.kts`, ключи `Discord*` в `PreferenceKeys.kt`, строки `discord_*` и `enable_discord_rpc`.
- После слияния искать `discord` по `app/src` без учёта регистра: остаться должна только `ignore_audio_focus_description`, где это пример приложения для звонков.

Видео итогов года и видео из текста песни удалены 2026-12-29 ([decisions.md](decisions.md)):

- `ui/lyricvideo/`, `ui/screens/wrapped/share/` (код и тесты), `assets/yearvideo/`, `LyricVideoDemo.kt`, `YearVideoDemo.kt` и иконки `lyric_*.xml` оставить удалёнными. Новый файл там приходит без конфликта: после слияния проверить, что этих папок нет.
- Правки автора в `chorusMs()` и `pickChorus()` из `YearVideoMaker.kt` переносить в наш `wrapped/ChorusFinder.kt`: от них зависит музыка на страницах итогов.
- У нас переименованы `showWrappedVideoButton` → `showWrappedButton`, `onWrappedVideoClick` → `onWrappedClick`, `isVideoSeason` → `isButtonSeason`.
- В `DownloadUtil.kt` не возвращать `songReader()` и `FRESH_ADDRESS`, в `WrappedState` — `accountInfo`.
- Новые строки автора `year_video_*`, `yv_*`, `lyric_*` (не `lyrics_*`) не брать.
- После слияния искать `lyricvideo`, `yearvideo` и `year_video` по `app/src` без учёта регистра: остаться ничего не должно.

Виджеты удалены 2026-12-29 ([decisions.md](decisions.md)):

- Пакет `widget/`, `res/layout/`, `widget_*` в `res/drawable*`, `*_widget_info.xml`, `widget_colors.xml` и `colors.xml` оставить удалёнными. Новый файл там приходит без конфликта: после слияния проверить, что их нет.
- В `MusicService.kt` не возвращать `updateWidgetUI()`, `startWidgetUpdates()`, `stopWidgetUpdates()`, `isScreenOff` и `screenStateReceiver`, в manifest — четыре receiver и `MusicRecognizerWidgetService`.
- Правки автора в ярлыках на значке переносить на наши действия: `LIKED` и `DOWNLOADED` в `MainActivity`, `SHUFFLE_LIKED` в `MusicService`. У автора они идут через `OPEN_WIDGET_TARGET` и `PlaylistWidgetReceiver`.
- Новые строки автора `widget_*` не брать.
- После слияния искать `widget` по `app/src` без учёта регистра: остаться должны `android.widget.Toast`, `ic_widget_play`, `ic_widget_pause`, `ic_widget_mic`, `setToolbarWidgetColor`, комментарий в `CipherDeobfuscator.kt` и классы `android` и `androidx` в `baseline-prof.txt`.

ListenBrainz удалён 2026-12-29 ([decisions.md](decisions.md)):

- `ListenBrainz.kt`, `ListenBrainzSettings.kt` и `ListenBrainzTest.kt` оставить удалёнными.
- Не возвращать ключи `ListenBrainz*` и `EnableListenBrainzKey` в `PreferenceKeys.kt`, чтение токена в `App.kt`, маршрут. `ScrobbleManager.kt` и «Интеграции» удалены 2026-12-30 вместе с Last.fm, см. ниже.
- Новые строки автора `listenbrainz_*` не брать.
- После слияния искать `listenbrainz` по `app/src` без учёта регистра: остаться ничего не должно.

`fastlane/`, `scripts/` и flavor `izzy` удалены 2026-12-29 ([decisions.md](decisions.md)):

- Обе папки оставить удалёнными. Автор меняет `fastlane/` почти в каждом релизе: правки прежних файлов дают конфликт, а новые (`changelogs/<versionCode>.txt`, картинки) приходят без него. После слияния проверить, что папок нет.
- В `app/build.gradle.kts` не возвращать `create("izzy")`, в `Updater.kt` — пропуск файлов `-izzy`.

Прежний экран текста песни удалён 2026-12-29 ([decisions.md](decisions.md)):

- Оставить удалёнными `ExperimentalLyrics.kt`, `Lyrics.kt`, `LyricsLine.kt`, `LyricsCommon.kt`, `LyricsImageCard.kt`, `LyricsBackgroundStyle.kt`, `LyricsMenu.kt`, `SyncLyricsDialog.kt`, `ShowOffsetDialog.kt`, `LyricsViewModel.kt`, `ComposeToImage.kt`, `LyricsSync.kt`, `JapaneseDictionary.kt`, `RomanizationSettings.kt`, `LyricsDemo.kt` и их тесты.
- Источники текстов (`*LyricsProvider.kt`, `LyricsHelper.kt`, `betterlyrics/`, `kugou/`, `lrclib/`, `paxsenix/`) и разбор в `LyricsUtils.kt` — наши правки их не касались или касались только удалением: исправления автора брать. Из `LyricsUtils.kt` не возвращать романизацию и `findActiveLineIndices()`.
- `LyricsComponents.kt`, `LyricsTranslationHelper.kt` и `LyricsMenuViewModel.kt` у нас переписаны: брать только правки поиска и перевода, вручную.
- В `LyricsHelper.kt` наше — `saveLyrics()`, `hasSavedLyrics()` и `database` в конструкторе: ими пользуются `MusicService` и `DownloadUtil` вместо своих копий сохранения. Там же чистка старых текстов, её запросы в `DatabaseDao.kt` — `markLyricsUsed()` и `deleteOldLyrics()`.
- В `Player.kt` не возвращать `showInlineLyrics`, `isFullScreen`, `InlineLyricsView` и `FetchMissingLyrics`: текст открывает `lyricsSong`, а ищет его `MusicService`. В `MusicService.kt` не возвращать `sponsorSkippedMs`.
- Не возвращать `kuromoji` и `tinypinyin` в `libs.versions.toml`, `app/build.gradle.kts` и `proguard-rules.pro`.
- В `MainActivity.kt` `BottomSheetPlayer` вызывается один раз, а не в двух ветках, как у автора: иначе текст и очередь закрываются при повороте ([gotchas.md](gotchas.md)). Правки автора в обеих ветках переносить в этот один вызов.

Лишнее в базу не пишем с 2026-12-29 ([decisions.md](decisions.md)):

- В `MusicService.kt` не возвращать сохранение похожих песен в `recoverSong()`: у нас это `saveRelatedSongs()`, вызов в `onPlaybackStatsReady()`. Правки автора в этом куске переносить туда.
- В `FormatEntity(...)` в `MusicService.kt` и `DownloadUtil.kt` не возвращать `playbackUrl`.
- В `ArtistViewModel.kt` страница артиста читается и пишется через `KeptArtistPages`, а не `cachedPageJson`; добавление артиста в базу при просмотре не возвращать.

Выбор качества звука удалён 2026-12-29 ([decisions.md](decisions.md)):

- В `YTPlayerUtils.kt` не возвращать параметры `audioQuality` и `connectivityManager`, `saveDataOnMobile`, `bestFallback*`, `scoreFallback*` и `hasHighQuality`. `findFormat()` у нас вызывает `bestAudioFormat()`: правку автора в выборе формата переносить в `BestAudio.kt`. Остальные его правки в файле брать целиком.
- Новый вызов `playerResponseForPlayback(…)` у автора приходит с лишними аргументами и не соберётся: оставить только `videoId` и `playlistId`.
- В `MusicService.kt` не возвращать `audioQuality`, `bypassCacheForQualityChange` и перезагрузку песни при смене качества, но сохранить вызовы `keepOneFile()`. `playerCache` автора у нас — `songCache` (`SongCache.kt`), а в `songUrlCache` лежит `StreamAddress`, а не пара «адрес и время»: в его правках заменить. В `DownloadUtil.kt` порядок в `dataSourceFactory` наш, правки автора переносить вручную.
- Не возвращать `AudioQuality`, `AudioQualityKey`, `SaveDataOnMobileKey`, `enumPreference()` в `DataStore.kt`, строки `audio_quality*` и `save_data_on_mobile*`; в `hint_player` нет слова «качество».
- После слияния искать `audioQuality`, `audio_quality` и `saveDataOnMobile` по `app/src`: остаться должны `baseline-prof.txt` и поле `audioQuality` у формата YouTube (`BestAudio.kt`, `YTPlayerUtils.kt`, тесты).

Кроссфейд удалён 2026-12-30 ([decisions.md](decisions.md)):

- В `MusicService.kt` не возвращать `secondaryPlayer`, `fadingPlayer`, `isCrossfading` и функции от `scheduleCrossfade()` до `cleanupCrossfade()`, в `SleepTimer.kt` — `notifySongTransition()`. Проверку `if (isCrossfading)` в правках автора отбросить, оставить обычную ветку.
- Не возвращать ключи `Crossfade*` в `PreferenceKeys.kt`, строки `crossfade*` и `audio_offload_disabled_by_crossfade`, plurals `seconds`, иконку `linear_scale.xml`; в `hint_player` нет слова «кроссфейд».
- После слияния искать `crossfad` по `app/src` без учёта регистра: остаться должны картинки и анимация (`App.kt`, `MainActivity.kt`, `HomeScreen.kt`, `LookAndFeelScreen.kt`), музыка итогов года (`WrappedAudioService.kt`) и `baseline-prof.txt`.

«Аппаратная обработка аудио» и пересоздание плеера на ходу удалены 2026-12-30 ([decisions.md](decisions.md)):

- В `MusicService.kt` не возвращать блок с `isFirstAudioTrackParamsEmit` и `newPlayer`, вызов `setEnableAudioTrackPlaybackParams()` и `prefs == null` в `createExoPlayer()`: плеер создаётся один раз. `playerNormalizationProcessors` и `playerEqProcessors` автора — это наши `normalizationProcessor` и `eqProcessor`: `….values.forEach { it… }` в его правках заменить на прямое обращение.
- Цепочку обработки звука собирает `songAudioProcessorChain()` в `OneEndOfStreamAudioProcessor.kt`. Правки автора в списке обработчиков переносить туда или в её вызов, а `SonicAudioProcessor` без обёртки не ставить: плеер зависнет при снижении тона ([gotchas.md](gotchas.md)).
- Не возвращать `AudioTrackPlaybackParamsKey` и строки `audio_track_playback_params*`.
- После слияния искать `AudioTrackPlaybackParams` по `app/src` без учёта регистра: остаться должны параметр `enableAudioTrackPlaybackParams` у `buildAudioSink()` (`MusicService.kt`, `WrappedAudioService.kt`) и `baseline-prof.txt`.

Автоматический таймер сна удалён 2026-12-30 ([decisions.md](decisions.md)):

- `SettingsSleepTimerDialog.kt`, `time_auto.xml` и `baseline_event_repeat_24.xml` оставить удалёнными. Иконку вернуть, если автор начал использовать её в другом месте.
- В `PlayerConnection.kt` не возвращать `checkAndStartAutomaticSleepTimer()` и `parseDayTimes()`, в `PreferenceKeys.kt` — ключи `SleepTimer*`, кроме `SleepTimerStopAfterCurrentSongKey` и `SleepTimerFadeOutKey`. У `BlazeSleepTimerDialog()` нет параметра `initialMinutes`: в вызовах автора его убрать.
- Правки автора в `SleepTimer.kt` и `BlazeSleepTimerDialog.kt` брать: это обычный таймер.
- Не возвращать строки `enable_automatic_sleeptimer`, `sleeptimer_description`, `sleep_timer_repeat*`, `sleep_timer_daily`, `sleep_timer_week*`, `sleep_timer_custom`, `sleep_timer_start_time`, `sleep_timer_end_time` и дни недели `sleep_timer_*day`. `sleep_timer_start` и `sleep_timer_end` — кнопки обычного таймера, они нужны.
- После слияния искать `AutomaticSleepTimer`, `DayTimes` и `sleeptimer_` по `app/src`: остаться должен только `baseline-prof.txt`.

«Аппаратное ускорение аудио» удалено 2026-12-30 ([decisions.md](decisions.md)):

- В `MusicService.kt` не возвращать `offloadFailed`, `audioModeFlow`, `audioModeChangedListener` и `combine(...)` с `AudioOffload`, в `PlayerExt.kt` — `setOffloadEnabled()`, в `PreferenceKeys.kt` — `AudioOffload`. Остальные правки автора в `handleAudioRendererError()` брать: она нужна при любом сбое вывода звука.
- Не возвращать строки `audio_offload*` и слово `offload` в `BugReport.kt` и `problemSnapshot()`.
- После слияния искать `offload` по `app/src` без учёта регистра: остаться должен только `baseline-prof.txt`.

Varispeed удалён 2026-12-30 ([decisions.md](decisions.md)):

- В `PlayerMenu.kt` не возвращать `SpeedDialog()` и `varispeedMode`, в `MusicService.kt` — `cachedVarispeed`, в `PreferenceKeys.kt` — `VarispeedKey`. Остальные правки автора в `TempoPitchDialog()` брать; `applyPodcastSpeed()` удалён вместе с подкастами, см. ниже.
- Не возвращать строки `varispeed`, `varispeed_description` и `speed`. Строку `speed` вернуть, если автор начал использовать её в другом месте.
- После слияния искать `varispeed` и `SpeedDialog` по `app/src` без учёта регистра: остаться должен только `baseline-prof.txt`.

«Мгновенно пропускать тишину» удалено 2026-12-30 ([decisions.md](decisions.md)):

- `SilenceDetectorAudioProcessor.kt` оставить удалённым. В `MusicService.kt` не возвращать `silenceProcessor` (у автора `playerSilenceProcessors`), `instantSilenceSkipEnabled`, `silenceSkipJob`, `isSilenceSkipping`, `handleLongSilenceDetected()` и `performInstantSilenceSkip()`, в `PreferenceKeys.kt` — `SkipSilenceInstantKey`.
- Не возвращать строки `skip_silence_instant*`. Описание `skip_silence_desc` у нас своё, «вырезать» вместо «ускорять»: при конфликте оставить наше.
- После слияния искать `SilenceDetector` и `SilenceInstant` по `app/src` без учёта регистра: остаться должен только `baseline-prof.txt`.

Будильник удалён 2026-12-30 ([decisions.md](decisions.md)):

- Папку `playback/alarm/`, `AlarmSettings.kt`, `warning.xml` и `add_circle.xml` оставить удалёнными. Иконку вернуть, если автор начал использовать её в другом месте.
- В `MusicService.kt` не возвращать `handleAlarmTrigger()`, `ACTION_ALARM_TRIGGER` и `EXTRA_ALARM_*`, в `PreferenceKeys.kt` — `AlarmEntriesKey`, в манифесте — `MusicAlarmRescheduleReceiver` и `SCHEDULE_EXACT_ALARM`. `RECEIVE_BOOT_COMPLETED` нужен загрузкам, его оставить.
- Не возвращать строки `alarm` и `alarm_*`.
- После слияния искать `alarm` по `app/src` без учёта регистра: остаться должны `StorageSettings.kt` и `LocalMusic.kt` (звуки будильников в папке с музыкой) и `baseline-prof.txt`.

«Плотность интерфейса» и «Масштаб в горизонтальном режиме» удалены 2026-12-30 ([decisions.md](decisions.md)):

- Папку `com/dpi/` и `fullscreen.xml` оставить удалёнными. Иконку вернуть, если автор начал использовать её в другом месте.
- Не возвращать provider `com.dpi.DensityScaler` в манифесте, `DensityScale`, `DensityScaleKey` и `EnableLandscapeScalingKey` в `PreferenceKeys.kt`, `scaledDensity` и обёртку `CompositionLocalProvider(LocalDensity provides …)` в `MainActivity.kt`. Вместе с обёрткой уходит одна закрывающая скобка в конце `setContent`.
- У `navigationBuilder()` и `AppearanceSettings()` нет параметра `activity`. Если он понадобился автору для другого — вернуть.
- Не возвращать строки `display_density`, `density_restart_message`, `enable_landscape_scaling*`, `restart` и `restart_required`. Две последние вернуть, если автор начал использовать их в другом месте.
- После слияния искать `DensityScal`, `LandscapeScaling` и `com.dpi` по `app/src`: остаться должен только `baseline-prof.txt`.

Last.fm и экран «Интеграции» удалены 2026-12-30 ([decisions.md](decisions.md)):

- Модуль `lastfm/`, папку `ui/screens/settings/integrations/`, `IntegrationCard.kt` и `ScrobbleManager.kt` оставить удалёнными. Новый файл в этих папках приходит без конфликта: после слияния проверить, что их нет. Если автор добавил в «Интеграции» другой сервис — решить с пользователем, нужен ли он.
- Не возвращать `include(":lastfm")` в `settings.gradle.kts`, `project(":lastfm")` и `LASTFM_*` в `app/build.gradle.kts`, `scrobbleManager` в `MusicService.kt`, `lastfmSendLikes` в `SyncUtils.kt`, ключи `LastFM*`, `Scrobble*` и `EnableLastFMScrobblingKey` в `PreferenceKeys.kt`, маршруты `settings/integrations*`.
- Не возвращать строки `lastfm_*`, `last_fm_*`, `scrobbl*`, `enable_scrobbling`, `integrations`, `hint_integrations`. Строки `username`, `password`, `logging_in`, `options`, `not_logged_in` и `action_login` вернуть, если автор начал использовать их в другом месте.
- После слияния искать `lastfm` и `scrobbl` по `app/src` без учёта регистра: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

Источник текстов LyricsPlus удалён 2026-12-30 ([decisions.md](decisions.md)):

- `LyricsPlusProvider.kt` оставить удалённым. Не возвращать `"LyricsPlus"` в `LyricsProviderRegistry.kt` и `LyricsSettings.kt`, ключ `EnableLyricsPlus` в `PreferenceKeys.kt`, в `getAllLyrics()` в `LyricsHelper.kt` — `otherProviders` и `lyricsPlusProvider`: у нас один список `jobs`.
- В `app/build.gradle.kts` не возвращать `project(":betterlyrics")` и `ktor.client.content.negotiation`, если автор не начал использовать их в другом месте. Правки автора в модуле `betterlyrics/` брать: он нужен `paxsenix`.
- Не возвращать строки `enable_lyricsplus` и `enable_lyricsplus_desc`.
- После слияния искать `lyricsplus` по `app/src` без учёта регистра: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

Плейлисты «за неделю» и «за месяц» удалены 2026-12-30 ([decisions.md](decisions.md)):

- В `StatsViewModel.kt` не возвращать `weeklyMostPlaylist`, `monthlyMostPlaylist` и функции от `syncMostPlaylistsIfNeeded()` до `syncMostPlaylist()`, в `transferSongStats()` — вызов пересборки. В `StatsScreen.kt` ряд плейлистов остался только для итогов с YouTube: `visibleStatsPlaylists` автора — это наш `visibleRecapPlaylists`.
- В `BlazeLibraryHome.kt` не возвращать `weeklyMost`, `monthlyMost` и их карточки. `userPlaylists` автора у нас — просто `playlists`.
- Не возвращать ключи `ShowMostStatsPlaylistsKey`, `LastWeeklyMostPlaylistSyncKey` и `LastMonthlyMostPlaylistSyncKey`, `WEEKLY_MOST_PLAYLIST_ID` и `MONTHLY_MOST_PLAYLIST_ID` в `PlaylistEntity.kt`, строки `weekly_most_playlist_name`, `monthly_most_playlist_name` и `show_most_stats_playlists*`. `stats.xml` оставить удалённым; вернуть, если автор начал использовать иконку в другом месте.
- После слияния искать `MostPlaylist`, `weekly_most` и `most_stats` по `app/src` без учёта регистра: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

«Автовоспроизведение» и «Автопереход при ошибке» удалены 2026-12-30 ([decisions.md](decisions.md)):

- В `MusicService.kt` не возвращать `cachedAutoplay` и чтение обоих ключей в `onPlayerError()` и `handleFinalFailure()`: у нас любая неудача кончается в `handleFinalFailure()`. Новые виды ошибок и повторные попытки автора брать.
- Не возвращать `AutoplayKey` и `AutoSkipNextOnErrorKey` в `PreferenceKeys.kt`, два пункта в `PlayerSettings.kt`, строки `autoplay`, `autoplay_desc` и `auto_skip_next_on_error*`.
- После слияния искать `AutoplayKey`, `cachedAutoplay` и `AutoSkipNext` по `app/src`: остаться должен только `baseline-prof.txt`.

«Высокая частота обновления» удалена 2026-12-30 ([decisions.md](decisions.md)):

- В `MainActivity.kt` не возвращать `LaunchedEffect(enableHighRefreshRate)`, в `PreferenceKeys.kt` — `EnableHighRefreshRateKey`, строки `enable_high_refresh_rate*`.
- В `AppearanceSettings.kt` раздел «Тема» у нас целиком внутри `if (!isUsingCustomColor)`. Если автор добавил в него новый пункт, вернуть условие только для динамической темы.
- После слияния искать `HighRefreshRate` по `app/src`: остаться должен только `baseline-prof.txt`.

19 языков удалены 2026-12-30 ([decisions.md](decisions.md)):

- Папки `values-af`, `-ar`, `-as`, `-be`, `-bs`, `-ckb`, `-et`, `-eu`, `-fa`, `-iw`, `-km`, `-lv`, `-mfe`, `-nn`, `-or`, `-si`, `-sl`, `-sq`, `-wae` оставить удалёнными. Правки в них дают конфликт «удалено у нас», а новый файл приходит без конфликта: после слияния проверить, что папок нет.
- Новый язык автора брать, если он переведён почти целиком и пишется слева направо. Тогда же поправить число языков в `whats_new_report_language_desc`.
- В `whats_new_languages_title`, `whats_new_languages_desc` и `whats_new_report_language_desc` числа и список наши, при конфликте оставить их.
- В `ContentSettings.kt` список «Языка приложения» берётся из `AppLanguageCodes`, а не из `LanguageCodeToName`.

Код для зеркальной раскладки удалён 2026-12-30 ([decisions.md](decisions.md)):

- У `doubleTapToSeek()`, `SeekableAlbumRing()`, `LandscapePlayer()`, `RingPlayerLayout()` и `FullArtPortrait()` нет параметров `rtl` и `isRtlLayout`: в вызовах автора их убрать. `adjustedDragAmount` в `MiniPlayer.kt` — это наш `dragAmount`.
- `supportsRtl="false"` в манифесте и `LAYOUT_DIRECTION_LTR` в `MainActivity.kt` сохранить. Если автор включит зеркальную раскладку, решить с пользователем.
- После слияния искать `isRtl`, `LayoutDirection.Rtl` и `autoMirrored` по `app/src/main`: в коде и иконках остаться ничего не должно.

SponsorBlock удалён 2026-12-30 ([decisions.md](decisions.md)):

- `SponsorBlock.kt` и `SponsorBlockTest.kt` оставить удалёнными.
- В `MusicService.kt` не возвращать `sponsorSegments`, `sponsorFetchJob`, `refreshSponsorSegments()`, `skipSponsorSegmentIfInside()` и цикл с `delay(300)`, в `PlayerSettings.kt` — два пункта и `SponsorCategoryDialog()`, в `PreferenceKeys.kt` — `SponsorBlockEnabledKey` и `SponsorBlockCategoriesKey`.
- Не возвращать строки `sponsorblock*`.
- После слияния искать `sponsor` по `app/src` без учёта регистра: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

Подкасты удалены 2026-12-30 ([decisions.md](decisions.md)):

- `OnlinePodcastScreen.kt` и `OnlinePodcastViewModel.kt` оставить удалёнными. Новый экран автора в `ui/screens/podcast/` приходит без конфликта: после слияния проверить, что папки нет.
- Правки автора в `innertube` брать целиком, `PodcastItem` и `EpisodeItem` там остаются. В `app` ветки `when` с ними у нас пустые: `is PodcastItem, is EpisodeItem -> {}`. Содержимое веток автора отбросить.
- Всё, что приходит с YouTube на Главную, в подборки, поиск и подсказки, проходит через `withoutPodcasts()`, а на страницы артиста — через `withEpisodesAsSongs()` (`extensions/PodcastExt.kt`). Новый запрос автора к этим страницам пропустить через то же: без этого подкасты появятся, но нажать на них будет нельзя.
- В `MusicService.kt` не возвращать `applyPodcastSpeed()`, `podcastShowId()`, `restoreEpisodePosition()` и ветку для выпусков в `toggleLike()`, в `SyncUtils.kt` — `executeSyncPodcastSubscriptions()`, `executeSyncEpisodesForLater()`, `saveEpisode()` и `executeClearPodcastData()`, в `PreferenceKeys.kt` — `PodcastSpeedsKey`, в `DatabaseDao.kt` — запросы к таблице `podcast` и `updatePlaybackPosition()`. Условия `isEpisode` в `DatabaseDao.kt` не возвращать нигде, колонку в `SongEntity` и поле в `MediaMetadata` тоже: с 2027-01-02 выпуск становится обычной песней в `SongItem.toMediaMetadata()`. Проверка `isEpisode` у `SongItem` нужна только в `PodcastExt.kt`, `MediaMetadata.kt`, `YouTubeSongMenu.kt` и `OnlineSearchViewModel.kt`.
- Маршрут `online_podcast/…` и параметр `isPodcastChannel` у `artist/{artistId}` не возвращать.
- Не возвращать строки `error_episode_*`, `error_podcast_*`, `podcast_*`, `filter_podcasts`, `filter_episodes`, `filter_channels`, `view_podcast`, `view_channel`, `latest_episodes`, `new_episodes`, `your_shows`, `episodes_for_later`, `save_episode_for_later*`, `remove_episode_from_saved`, `subscribe_to_podcast`, `auto_playlist` и plurals `n_episode`. `eq_preset_podcast` — пресет эквалайзера, он нужен. `filter_channels`, `view_channel` и `auto_playlist` вернуть, если автор начал использовать их в другом месте.
- После слияния искать `podcast` по `app/src` без учёта регистра: остаться должны `PodcastExt.kt` с тестом, пустые ветки `when`, `SpeedDialItem.kt`, `ArtistPageCache.kt`, пресет эквалайзера, папка `podcasts` в `LocalMusic.kt`, комментарии и `baseline-prof.txt`.

Список аккаунтов и смена канала удалены 2026-12-30 ([decisions.md](decisions.md)):

- `AccountSwitcher.kt`, `AccountsDialog.kt` и `AccountsDemo.kt` оставить удалёнными. Правки автора в `AccountRow()` и `activeChannel()` переносить в `LoginScreen.kt`: там наш `ChannelRow()` и выбор `active` в окне каналов.
- `AccountCard.kt` у нас свой: без списка, со значком выхода. Правки автора в `LogoutDialog()` брать.
- В `LoginScreen.kt` не возвращать `rememberCurrent()` и `clearSyncedContent()`: вход открывается только после выхода. В `SyncUtils.kt` не возвращать `clearAllSyncedContentSuspend()` и `executeClearAllSyncedContent()`, в `AccountSettingsViewModel.kt` — `switchAccount()` и `forgetCurrent()`.
- В `App.kt` сохранить стирание `SavedAccountsKey` в `initializeSettings()` и сброс `LastFullSyncKey` в `forgetAccount()`.
- Не возвращать строки `accounts_*`, кроме `accounts_choose_channel`, `accounts_choose_channel_note`, `accounts_add_account` и `accounts_sign_in_hint`, и строки `whats_new_accounts_*`. В `accounts_choose_channel_note` у нас одно предложение, при конфликте оставить его.
- После слияния искать `AccountSwitcher`, `SavedAccount` и `SyncedContent` по `app/src`: остаться должен только `SavedAccountsKey` в `PreferenceKeys.kt` и `App.kt`.

Темы плеера Record, Cassette и Radio удалены 2026-12-30 ([decisions.md](decisions.md)):

- `RadioDial.kt`, `RadioDialTest.kt`, `CassetteTape.kt` и `VinylTurntable.kt` оставить удалёнными.
- В `PlayerDesign.kt` не возвращать `RECORD`, `CASSETTE` и `RADIO`, в `Player.kt` — их ветки, `cassetteControls`, `radioProgress`, `radioCanSeek`, `radioScrub`, `radioSeek` и функции `Retro*`, в `PlayerDesignScreen.kt` — их превью, в `WhatsNewCatalog.kt` — `radio_player`. Правки автора в Classic, Ring и Full Art брать.
- `PlayerDesignsDemo.kt` у нас переписан под три темы: при конфликте оставить наш. У `LiveBadge()` нет параметра `color`, в вызовах автора его убрать.
- Не возвращать строки `player_design_record`, `player_design_cassette`, `player_design_radio` и `whats_new_radio_player_*`. В `whats_new_core_player_designs_title` и `_desc` число и список наши.
- После слияния искать `RadioDial`, `CassetteTape`, `VinylTurntable`, `Retro[A-Z]` и `PlayerDesign\.(RECORD|CASSETTE|RADIO)` по `app/src`: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

Лишние фоны мини-плеера удалены 2026-12-30 ([decisions.md](decisions.md)):

- Не возвращать `MiniPlayerBackgroundStyle` и `MiniPlayerBackgroundStyleKey` в `PreferenceKeys.kt`. В `MiniPlayer.kt`, `AppearanceSettings.kt` и `ThemeScreen.kt` из правок автора брать только ветку `GRADIENT`, без `when`. Наш код там сдвинут влево, поэтому помогает `git merge -Xignore-space-change upstream/main`.
- После слияния искать `MiniPlayerBackground` по `app/src` без учёта регистра: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

«Свайп — удалить трек из плейлиста» удалён 2026-12-30 ([decisions.md](decisions.md)):

- В `LocalPlaylistScreen.kt` не возвращать `SwipeToDismissBox`, `deleteFromPlaylist()` и `syncUtils`: `SongListItem` у нас лежит прямо в `Box` с `animateItem()`, без отдельной `content`. `SwipeToDismissBox` в `Queue.kt` — это свайпы в очереди, правки автора там брать.
- Не возвращать `SwipeToRemoveSongKey` в `PreferenceKeys.kt`, пункт в `AppearanceSettings.kt`, `getSetVideoId()` в `DatabaseDao.kt` и строки `swipe_song_to_remove*`. `getSetVideoId()` вернуть, если автор начал использовать его в другом месте.
- После слияния искать `SwipeToRemove` и `swipe_song_to_remove` по `app/src`: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

Импорт из CSV и M3U, JioSaavn и Gaana удалены 2026-12-30 ([decisions.md](decisions.md)):

- `AddToPlaylistDialogOnline.kt`, `CsvColumnMappingDialog.kt`, `LoadingScreen.kt`, `import_logo_jiosaavn.webp` и `import_logo_gaana.webp` оставить удалёнными. Новый вызов `AddToPlaylistDialogOnline` у автора заменить на `AddToPlaylistDialog`, образец — `YouTubeSelectionSongMenu.kt`.
- В `BackupRestoreViewModel.kt` не возвращать `CsvImportState`, `ConvertedSongLog`, `previewCsvFile()`, `importPlaylistFromCsv()` и `loadM3UOnline()`, в `PlaylistImportDialog.kt` — `onCsv` и `OtherAppsRow()`, в `PlaylistSources.kt` — `JIOSAAVN`, `GAANA`, `saavn()`, `gaana()`, `isoSeconds()` и `unescape()`. Остальные правки автора в импорте по ссылке брать.
- В `ImportDemo.kt` у нас четыре логотипа, в `import_playlist_any` и `whats_new_import_desc` четыре сервиса: при конфликте оставить наше.
- Не возвращать строки `import_online`, `import_csv`, `import_spotify_csv_tip`, `import_playlist_other*`, `map_csv_columns`, `importing_csv` и другие про столбцы CSV. Экспорт (`export_as_csv`, `PlaylistExporter.kt`) остаётся, его правки брать.
- После слияния искать `saavn`, `gaana`, `CsvImport`, `loadM3U` и `AddToPlaylistDialogOnline` по `app/src` без учёта регистра: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

Остатки импорта удалены, экспорт переписан 2026-12-30 ([decisions.md](decisions.md)):

- `ImportPlaylistDialog.kt` и `drawable/spotify.xml` оставить удалёнными. Не путать с `PlaylistImportDialog.kt`: это нынешнее окно импорта, правки автора там брать.
- Не возвращать `showErrorPlaylistAddDialog` и `notAddedList` в `SongMenu.kt`, `AlbumMenu.kt`, `YouTubeAlbumMenu.kt` и `YouTubePlaylistMenu.kt`, кнопку в `yours/playlists` (`NavigationBuilder.kt`), `actions` у `YoursCategoryScreen()` и строки `already_in_playlist` и `import_spotify`. Строки `import_spotify_*` нужны окну импорта.
- `PlaylistExporter.kt` и `ExportDialog()` в `PlaylistScreenMenus.kt` у нас свои: при конфликте оставить наши, а правки автора в экспорте переносить в `csv()`, `m3u()` и `ExportDialog()`. Новый вызов `ExportDialog(onShare, onSave)` у автора заменить на наш, образец — `AlbumMenu.kt`.
- После слияния искать `exportPlaylistAs`, `exportYouTubePlaylist` и `showErrorPlaylistAddDialog` по `app/src`: остаться ничего не должно.

Экран «Подключение» с прокси и защищённым DNS удалён 2026-12-30 ([decisions.md](decisions.md)):

- `ConnectionSettings.kt`, `wifi_proxy.xml` и `lock_open.xml` оставить удалёнными. Иконку вернуть, если автор начал использовать её в другом месте.
- В `App.kt` не возвращать чтение `SecureDnsKey` и `Proxy*Key` в `initializeSettings()`, в `PreferenceKeys.kt` — сами ключи, в `StringExt.kt` — `toInetSocketAddress()`, маршрут `settings/connection`, раздел «Подключения» в `SettingsScreen.kt` и раздел «Прокси» в `ContentSettings.kt`. Если автор добавил в «Подключения» другой пункт, раздел вернуть с ним одним.
- `NetworkRoute.kt`, `YouTube.proxy`, `YouTube.proxyAuth` и вызовы `NetworkRoute` в `app` у нас есть, правки автора там брать целиком.
- Не возвращать строки `connection_*`, `secure_dns*`, `proxy`, `proxy_*`, `failed_to_parse_proxy`, `hint_connection` и `settings_group_connections`.
- После слияния искать `ConnectionSettings`, `SecureDnsKey`, `Proxy[A-Za-z]*Key` и `settings/connection` по `app/src`: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

Стили нижней панели удалены 2026-12-31 ([decisions.md](decisions.md)):

- В `AppNavigation.kt` не возвращать `NavItemContent()` и `colors` у `NavigationBarItem`: значок и подпись у нас прямо в `icon` и `label`. Остальные правки автора в панели брать, из веток по стилям — только `PILL`.
- Не возвращать `NavBarStyle` и `NavBarStyleKey` в `PreferenceKeys.kt`, пункт и окно в `LookAndFeelScreen.kt`, `navStyle` в `ThemeScreen.kt`, строки `nav_bar_style` и `nav_style_*`. Иконка `nav_bar.xml` нужна «Тонкой панели».
- После слияния искать `NavBarStyle` и `nav_style_` по `app/src`: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

«Отключить снимок экрана» удалено 2026-12-31 ([decisions.md](decisions.md)):

- Не возвращать `DisableScreenshotKey`, установку `FLAG_SECURE` в `MainActivity.kt`, раздел «Разное» в `PrivacySettings.kt`, строки `disable_screenshot` и `disable_screenshot_desc`. Если автор добавил в этот раздел другой пункт, раздел вернуть с ним одним. Иконка `screenshot` нужна настройкам плеера.
- После слияния искать `DisableScreenshot`, `disable_screenshot` и `FLAG_SECURE` по `app/src`: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

Настройки «Страница исполнителя» удалены 2026-12-31 ([decisions.md](decisions.md)):

- Не возвращать `ShowArtistDescriptionKey`, `ShowArtistSubscriberCountKey` и `ShowMonthlyListenersKey` в `PreferenceKeys.kt`, раздел «Страница исполнителя» в `ContentSettings.kt`, проверки этих настроек в `ArtistScreen.kt`, строки `artist_page_settings`, `show_artist_*` и `show_monthly_listeners_desc`. Если автор добавил в этот раздел другой пункт, раздел вернуть с ним одним. Проверки на пустой ответ YouTube (`isNotBlank()`) в `ArtistScreen.kt` нужны.
- После слияния искать `ShowArtist`, `ShowMonthlyListeners`, `artist_page_settings` и `show_artist_` по `app/src`: остаться ничего не должно.

Таблицы `playCount`, `podcast` и `set_video_id` удалены 2026-12-31 ([decisions.md](decisions.md)):

- `PlayCountEntity.kt`, `PodcastEntity.kt` и `SetVideoIdEntity.kt` оставить удалёнными, в список `entities` в `MusicDatabase.kt` не возвращать.
- В `DatabaseDao.kt` не возвращать `getPlayCountsForSong()`, `addToPlayCountRow()`, `insertPlayCountRow()`, `deletePlayCountsForSong()`, `getLifetimePlayCount()`, `getPlayCountByMonth()` и `incrementPlayCount()`, в `transferSongStats()` — перенос строк `playCount`, в `DailyDiscoverCard()` (`HomeScreen.kt`) — число прослушиваний, строку `plays`. Если автор начал считать прослушивания (вызвал `incrementPlayCount()`), решить с пользователем, нужно ли это.
- После слияния искать `playCount` и `set_video_id` по `app/src` без учёта регистра: остаться ничего не должно, кроме `getDisplayCountry` в `ContentSettings.kt`, он совпадает случайно.

Таблица `local_tag_override` удалена 2026-12-31, теги пишутся в сам файл ([decisions.md](decisions.md)):

- `LocalTagOverride.kt` оставить удалённым, в список `entities` в `MusicDatabase.kt` не возвращать. В `DatabaseDao.kt` не возвращать `applyLocalTagOverride()` и четыре запроса к этой таблице, в `LocalMusic.kt` — `applyOverrides()`, `saveTagOverride()`, `clearTagOverride()` и `tagOverride()`, строки `edit_tags_note` и `edit_tags_reset`.
- `EditLocalTagsDialog.kt` свой целиком. В `LocalMusic.kt` наши `changeFile()`, `store()`, `titleFromFileName()` и `withoutSiteNames()` вместо `tidy()`: правки автора в `tidy()` и в `scan()` переносить туда вручную.
- После слияния искать `TagOverride` и `tag_override` по `app/src`: остаться ничего не должно.

30 неиспользуемых колонок удалены 2026-12-31 ([decisions.md](decisions.md), там полный список):

- В `SongEntity.kt`, `ArtistEntity.kt`, `AlbumEntity.kt`, `PlaylistEntity.kt`, `FormatEntity.kt` и `RecognitionHistory.kt` удалённые поля не возвращать, новые поля автора брать. Если автор начал читать удалённую колонку, решить с пользователем: вернуть её — это уже миграция.
- Не возвращать `AlbumEntity.toggleLibrary()`, `addLibraryTokens()` в `DatabaseDao.kt`, `executeSyncAutoSyncPlaylists()` в `SyncUtils.kt`, `libraryAddToken` и `libraryRemoveToken` в `MediaMetadata.kt`, запрос `YouTube.feedback()` с ними перед `toggleLibrary()` в `MusicService.kt` и `SongMenu.kt`. В `innertube` эти токены нужны.
- `projection` у исполнителей в `Song`, `Album`, `AlbumWithSongs` и `SongWithStats` не возвращать: он обходил `cachedPageJson`.
- После слияния искать `cachedPageJson`, `isAutoSync`, `libraryAddToken`, `playbackPosition`, `lyricsOffset` и `romanizeLyrics` по `app/src`: остаться ничего не должно.

Обложки музыки с телефона подбираются по-своему с 2026-12-31 ([decisions.md](decisions.md)):

- Не возвращать `fetchMissingArtwork()` и `DURATION_TOLERANCE_SECONDS` в `LocalMusic.kt`, `LocalMusicArtworkOnlineKey` в `PreferenceKeys.kt`: песню находит наш `LocalSongSearch.kt`.
- Правки автора в подборе обложек, исполнителя и альбома переносить в `fetchMissingDetails()` и `fillIn()` вручную.

Песня из поиска ставит в очередь найденное с 2026-12-31 ([decisions.md](decisions.md)):

- В `OnlineSearchResult.kt` и в списке подсказок `OnlineSearchScreen.kt` не возвращать `YouTubeQueue` и проверку `autoRadioQueue`: там `searchTapQueue()`. У песни по вставленной ссылке (`parsedUrlItem`) они остаются.
- Из строк `auto_radio_queue_desc` убран поиск, при конфликте оставить наши.

Отметка «дослушана» хранится в кэше с 2027-01-01 ([decisions.md](decisions.md)):

- Не возвращать `markCachedIfFullyDownloaded()` в `MusicService.kt`, `songsWithDateDownload()`, `newestDownloadCovers()` и `clearCachedDate()` в `DatabaseDao.kt`, `CoverWithDate.kt`. 

Скачанные песни записаны в таблице `downloaded_file` с 2027-01-02 ([decisions.md](decisions.md)):

- Колонки `isDownloaded` и `dateDownload` в `SongEntity.kt`, `updateDownloadedInfo()` и `uploadedSongsByCreateDateAsc()` в `DatabaseDao.kt` не возвращать. Условия с ними в правках автора заменить на `id IN (SELECT songId FROM downloaded_file)`.
- `fallbackToDestructiveMigration()` в `MusicDatabase.kt` не возвращать.

Скачана ли песня, отвечает `DownloadUtil.isDownloaded()` с 2027-01-01 ([music-files.md](music-files.md), раздел 5, шаг 3):

- `downloadCache.isCached(…)` в правках автора заменить на `downloadUtil.isDownloaded(id)`, вместе с длиной из `format`, которую он для этого читает. `isOnPhone(id)` — это наш `offlineSongs.has(id)`.
- После слияния искать `downloadCache.isCached` и `isOnPhone` по `app/src`: остаться ничего не должно.

Плеер выбирает, откуда читать песню, один раз с 2027-01-01 ([decisions.md](decisions.md)):

- В `MusicService.kt` не возвращать `createCacheDataSource()` и начало `createDataSourceFactory()` до проверки кэша: ветки для `http`, файлов с телефона и скачанного. Поиск адреса ниже них прежний, правки автора ложатся туда.

Кэш всегда включён, размер постоянный с 2027-01-01 ([decisions.md](decisions.md)):

- Не возвращать ползунки, переключатель и две отдельные очистки в `StorageSettings.kt`, `cachedCoilCacheSize` в `App.kt`, выбор размера в `providePlayerCache()` (`AppModule.kt`).
- После слияния искать `EnableSongCache`, `MaxSongCacheSize` и `MaxImageCacheSize` по `app/src`: остаться ничего не должно, кроме нового `baseline-prof.txt` автора.

Код, который ходит в YouTube, стараемся не менять, чтобы эти слияния оставались лёгкими; список — [music-files.md](music-files.md), раздел 3. Когда в форке появится своя версия базы, такую же версию автора при слиянии перенумеровать на следующую.
