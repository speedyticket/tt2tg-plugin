# TT2TG · Архитектура / Architecture

## Русский

[TT2TG](../README.md) · [English](#english)

### Избранное и кэш

Менеджер модификации загружает один DEX. Заглушки в `api/` нужны только при компиляции. Внешнее приложение 2.49/2.50 работает отдельно. Загрузчик сверяет строку `tiktok` до запуска. `PluginContext.prefs()` привязан к ID плагина. В API 3 нет отдельного метода чтения избранного.

В `targets.csv` собраны имена публичных классов и методов, зависящие от сборки. Адаптер читает текущий снимок `getFavouriteStickersFlow()` по пути `BasicFavouriteStickerPageCell.U5` (47.9.3) или `K6` (48.3.3). Внутренние имена могут измениться. Для неизвестной версии чтение отключено. Ошибки кэша допускают загрузку по HTTPS, ошибка определения аккаунта ограничивает кэш текущим окном. Панель, Telegram и диагностика доступны при ошибке чтения.

Общая модель сохраняет порядок первых вхождений, `StickerBase.id` или хеш стабильного URI. Оригинал берётся из `currentImage()` с резервным источником в базовой модели. Плагин не запрашивает новые страницы и не отправляет стикеры в чаты.

**Предложение для Plugin API.** Добавить в `PluginContext` асинхронный `favouriteStickers(callback)` со снимком загруженных элементов, признаком полноты и непрозрачным ключом аккаунта. Для каждого элемента нужны стабильный ID, ревизия и `openImage(preview)` с потоком байтов через загрузчик мода. При смене аккаунта старые ссылки на элементы должны становиться недействительными. Это позволит обойтись без внутренних имён и передачи подписанных URL.

В памяти остаётся до 12 МиБ миниатюр. В приватном дисковом кэше хранятся миниатюры, файлы экспорта для сверки и недавние оригиналы общим объёмом до 96 МиБ. Ключ включает хеш текущего аккаунта, ID стикера и версию изображения. Если определить аккаунт не удалось, используется отдельная область для одного окна. Файлы заменяются атомарно и проверяются по контрольной сумме. Записи без обращений больше 14 дней удаляются при индексации или чтении. Одновременные запросы одного оригинала объединяются.

Видимые миниатюры загружаются раньше анимаций и соседних рядов. У сетки четыре рабочих потока, на устройствах с малым объёмом памяти — два. Увеличенное превью сразу показывает доступную миниатюру, затем отдельный поток загружает оригинал. Видимые GIF и Animated WebP зацикливаются в уменьшенном разрешении и приостанавливаются при прокрутке. Одновременно воспроизводятся до 12 анимаций, на устройствах с малым объёмом памяти — до трёх. Лимиты для сетки составляют 4 МиБ на одну анимацию и 10 МиБ сжатых данных суммарно. Для остальных остаётся неподвижное превью.

До сетевого запроса TT2TG ищет файл по точному адресу в кэше Fresco. Загрузчик принимает HTTPS на стандартном порту 443, проверяет результат DNS, ограничивает файлы 16 МиБ и допускает до трёх перенаправлений на исходный сервер или известные CDN. Локальная диагностика показывает диапазон размеров изображений, HTTP-статусы, попадания в кэш, форматы, объём данных и категории ошибок. В отчёт не попадают URL, идентификаторы пользователей, тексты исключений и токены.

### Конвертация

Статические PNG, JPEG и WebP преобразуются в WebP до 512 КиБ с сохранением пропорций. Для коротких GIF, Animated WebP и MP4 экспериментальная конвертация использует MediaCodec отдельно для цвета и маски VP9, затем объединяет потоки в WebM через BlockAdditional. Нужен совместимый кодек с гибким вводом YUV и корректными временными метками. Плагин снижает битрейт и частоту кадров, чтобы уложиться в 256 КиБ. При публикации пропускаются APNG, исходный WebM, слишком большие кадры, неподдерживаемые кодеки и ролики вне диапазона 67–60 000 мс. Ролики длиннее трёх секунд по умолчанию пропускаются. Обрезка или ускорение включаются по выбору пользователя. Скачивание оригинала доступно отдельно.

### Telegram

**Проверить подключение** проверяет публичный адрес по HTTPS, затем вызывает getMe, getWebhookInfo и getUpdates без подтверждения обновлений у отдельного бота. Обычные запросы используют JSON, а отправка файлов — multipart. Отчёт показывает этапы, длительность, классы исключений, HTTP-статусы и коды Telegram. Храните токен в тайне. TT2TG использует имя из getMe без проверки окончания.

Укажите только начало адреса. Окончание `_by_<bot_username>` требует [createNewStickerSet](https://core.telegram.org/bots/api#createnewstickerset). Перед созданием TT2TG сверяет адрес с показанной ссылкой. Случайные символы не добавляются. [InputSticker](https://core.telegram.org/bots/api#inputsticker) принимает существующий `file_id`. Копия использует порядок исходного списка, форматы и доступный [эмодзи](https://core.telegram.org/bots/api#sticker). Telegram возвращает только одно необязательное поле эмодзи. Если оно пустое, используется настройка плагина. Полный список эмодзи и ключевых слов восстановить нельзя.

TT2TG загружает файлы по очереди и создаёт набор из первых 1–50 подходящих стикеров одним запросом. Остальные добавляет по одному. [addStickerToSet](https://core.telegram.org/bots/api#addstickertoset) может вернуть успех для дубликата. TT2TG читает [состав](https://core.telegram.org/bots/api#getstickerset) перед пополнением и после каждых десяти добавлений или остатка группы. Ограничение для обычного набора — 120.

В [Bot API](https://core.telegram.org/bots/api#uploadstickerfile) загрузка возвращает File, а после публикации приходит Sticker. API не обещает одинаковых идентификаторов на этих этапах. На телефоне наблюдались и одинаковые байты при разных ID, и разные байты. Точная причина на стороне Telegram неизвестна. TT2TG проверяет `file_unique_id`, затем при необходимости через [getFile](https://core.telegram.org/bots/api#getfile) сравнивает SHA-256 отправленного файла, обеих копий Telegram и всех пикселей статических WebP с учётом размеров. Отдельный кадр анимации, позиция и рост счётчика не доказывают совпадение.

Очередь сохраняет порядок, режим, эмодзи, полученные идентификаторы и состояние до изменяющего запроса. При потере ответа плагин читает набор, не дублируя запись. При экспорте сверяются новые файлы. Старые pending и review проверяются при открытии, обновлении и уведомлении Android о подключении. Сверка продолжается с сохранённой позиции, сначала по одному кандидату на запись. Сохраняются отпечатки проверенных файлов. Ошибки 400 и 404 для того же файла откладывают повторную проверку на 15 минут. Для временных ошибок чтения предусмотрена одна повторная попытка с задержкой. При 429 действует пауза Telegram. Публикацию остатка продолжает пользователь. Подтверждённые соответствия переносятся в копию только после проверки нужного элемента.

Проверка ссылки не резервирует адрес. Даже если getStickerSet не находит набор, Telegram может отклонить короткое имя при создании. В этом случае можно оставить прежнее название и выбрать другой адрес. Удаление одной записи из TT2TG работает локально. Для удаления набора в Telegram плагин показывает актуальные сведения и после отдельного подтверждения вызывает [deleteStickerSet](https://core.telegram.org/bots/api#deletestickerset) один раз. Эта операция доступна только боту, создавшему набор.

Для Telegram нужен личный бот. Токен хранится в памяти, если не выбрано шифрованное хранение. Android Keystore не изолирует плагин от кода в том же процессе. В локальных настройках сохраняются идентификаторы Telegram, названия наборов, хеши и соответствия. TT2TG не читает данные входа TikTok.

### Редактирование набора

При открытии редактора, возврате в приложение и перед записью TT2TG читает [состав Telegram](https://core.telegram.org/bots/api#getstickerset). Локальная история хранит подтверждённые соответствия отдельно для каждого набора. Пропажа стикера из состава не стирает его историю и не запускает повторную отправку. При возвращении того же `file_unique_id` связь снова становится активной. Файл с другим идентификатором автоматически не привязывается к старому источнику только по позиции или эмодзи.

Для [удаления](https://core.telegram.org/bots/api#deletestickerfromset) и [перестановки](https://core.telegram.org/bots/api#setstickerpositioninset) используются актуальные `file_id`. При сортировке плагин оставляет на месте наибольшую общую подпоследовательность и перемещает остальные стикеры по одному. Перед сохранением сравниваются состав, порядок и название. Длинные серии дополнительно сверяются через каждые десять операций. Запросы не образуют атомарную транзакцию. Если операция прервалась, плагин читает фактический результат без автоматического повтора записи.

Плагин запрещает удаление последнего стикера и его [замену](https://core.telegram.org/bots/api#replacestickerinset), поскольку Telegram описывает замену как удаление, добавление и перестановку. Поведение при удалении последнего элемента в Bot API отдельно не определено. Для [эмодзи](https://core.telegram.org/bots/api#setstickeremojilist) редактор заменяет весь список одним значением. [Смена названия](https://core.telegram.org/bots/api#setstickersettitle) сохраняет короткий адрес.

### Источники и сравнение

- [MargyT](https://git.narez.xyz/narezany/MargyT) и его [Stickers.java](https://git.narez.xyz/narezany/MargyT/src/branch/main/inject/java/cat/narezany/margyt/Stickers.java) описывают работу с MessageListStickerClickAbility и StickerTemplate на уровне мода. [tiktokmi](https://github.com/fuckramochka/tiktokmi/tree/67ccb08/inject/java/mi/tiktokmi) также ищет адреса в шаблоне сообщения. Длина адреса не гарантирует, что найден оригинал.
- [TiktokSF](https://github.com/samrat1games/TiktokSF/blob/9aa219d/inject/java/cat/narezany/margyt/FavouriteStickers.java) читает коллекцию из репозитория в версии 47.2.41. У неё другие методы доступа и класс состояния. TT2TG использует сигнатуры целевого APK. Исходный код этих проектов в плагин не включён.
- [Документация MargyT](https://git.narez.xyz/narezany/MargyT/src/branch/main/docs/plugins.md) и [cloud_badges](https://github.com/skb8/cloud_badges/tree/1ee3690) относятся к другим поколениям API. Для cloud_badges нужен API 5 и базовый класс MargyPlugin.
- [Telegram Bot API](https://core.telegram.org/bots/api#stickers) позволяет назначить владельца и дополнять набор. Предел — 120 элементов. [Импорт через клиент](https://core.telegram.org/import-stickers) не предусматривает аналогичной синхронизации через бота. См. [требования Telegram](https://core.telegram.org/stickers) и [поддержку кодеков Android](https://developer.android.com/media/platform/supported-formats).

## English

[TT2TG](../README.en.md) · [Русский](#русский)

### Favourites and caching

The host loads a single DEX through its plugin manager. The compile-time stubs in `api/` are excluded from the package. The separate 2.49/2.50 companion app does not load TT2TG. The host checks the exact `tiktok` string before startup and scopes `PluginContext.prefs()` to the plugin ID. There is no official favourites callback in API 3.

The public classes and methods that vary between builds are listed in `targets.csv`. The adapter reads the current `getFavouriteStickersFlow()` snapshot via the same path as `BasicFavouriteStickerPageCell.U5` (47.9.3) or `K6` (48.3.3). Internal names may change. Unknown versions disable reads. Cache failures fall back to HTTPS and failed account lookup limits caching to the current window. The UI, Telegram and diagnostics remain available if a read fails.

The shared model preserves first-seen order and uses `StickerBase.id` or a digest of a stable URI. Originals come from `currentImage()` with a base image fallback. TT2TG never forces pagination or sends stickers to chats.

**Proposed Plugin API.** Add an asynchronous `PluginContext.favouriteStickers(callback)` returning a snapshot of loaded items, a completeness flag and an opaque account key. Each item should expose a stable ID, a revision and `openImage(preview)` to stream bytes through the host loader. Invalidate old handles on account changes. This would eliminate the need for internal class names and signed URLs.

The plugin keeps up to 12 MiB of decoded thumbnails in memory. A private 96 MiB disk cache holds thumbnails, exported files for comparison and recently used originals. Entries are scoped by a hash of the current account and identified by sticker ID and media revision. If account lookup fails, entries have a unique scope for that window. Files use atomic replacement and checksums. Old entries are removed after 14 days of inactivity on indexing or lookup. A shared fetch serves concurrent requests for the same original.

Visible thumbnails have priority over animation and nearby rows. The grid uses four workers, or two on low-memory devices. A dedicated worker opens the original over the cached thumbnail. Visible GIF and animated WebP previews loop at reduced resolution. Autoplay pauses during scrolling. There are limits of 12 simultaneous animations (three on low-memory devices), 4 MiB per grid animation and 10 MiB of compressed animation data overall. A still preview remains for other items.

An exact URL lookup in TikTok's encoded Fresco cache precedes a network request. The downloader accepts standard HTTPS port 443, checks DNS results, limits each file to 16 MiB and follows up to three redirects to the original host or recognised CDNs. The local report summarises image dimensions, HTTP status, cache hits, formats, byte counts and failure categories. It excludes URLs, user identifiers, exception messages and bot tokens.

### Conversion

Static PNG, JPEG and WebP use aspect-preserving Android WebP conversion up to 512 KiB. Experimental short GIF, animated WebP and MP4 conversion uses MediaCodec twice for VP9 colour and mask, then muxes WebM BlockAdditional alpha. The two streams need flexible YUV input, compatible frame timestamps and a functioning VP9 encoder. The plugin tests decreasing rates against 256 KiB. APNG, WebM input, oversized frames, unsupported codecs and clips outside 67–60000 ms are skipped for publication. Clips longer than three seconds are skipped by default. Choose trimming or speeding up explicitly. Original download is independent.

### Telegram

**Check connection** probes the public HTTPS endpoint, then calls getMe, getWebhookInfo and a non-acknowledging getUpdates request on a dedicated bot. Ordinary calls use JSON. Only file uploads use multipart. The report lists stages, durations, exception classes, HTTP statuses and Telegram codes. Keep your token private. TT2TG uses the username returned by getMe without checking the ending.

Enter only the prefix. [createNewStickerSet](https://core.telegram.org/bots/api#createnewstickerset) requires `_by_<bot_username>`. TT2TG compares the name against the link preview before creating the set. It never adds random characters. Copies reuse Telegram [InputSticker](https://core.telegram.org/bots/api#inputsticker) file IDs, order, formats and the [optional emoji](https://core.telegram.org/bots/api#sticker) or the configured default. Telegram does not expose a complete emoji or keyword list here.

TT2TG uploads in selection order and creates the first 1–50 eligible stickers together. It appends the rest individually. [addStickerToSet](https://core.telegram.org/bots/api#addstickertoset) can succeed without adding a duplicate. TT2TG reads [membership](https://core.telegram.org/bots/api#getstickerset) before appending, after each group of ten and after the final partial group. A regular pack holds 120.

[uploadStickerFile](https://core.telegram.org/bots/api#uploadstickerfile) returns a File while membership returns Sticker objects. The API does not guarantee identity across publication. Device reports showed both identical and different bytes under changed IDs. The server-side cause is unknown. TT2TG checks `file_unique_id`, then uses [getFile](https://core.telegram.org/bots/api#getfile) when needed to compare SHA-256 of the sent file, both Telegram documents and full static WebP pixel data with dimensions. A single animation frame, position or count increase cannot prove a match.

The queue saves order, animation mode, emoji, file references and state before each mutation. An ambiguous response triggers reads without replaying the write. Export verifies new files. Older pending and review items are checked on open, refresh and supported Android reconnect notifications. Verification resumes at a saved cursor, starting with one candidate per item. File fingerprints are cached. Responses with status 400 or 404 defer another attempt with the same file reference for 15 minutes. Temporary read failures get one delayed retry. Rate limits respect Telegram’s retry interval. Users resume remaining writes explicitly. Copies inherit local mappings only for verified members.

Checking a link does not reserve the address. Telegram can reject a short name during creation even if getStickerSet finds no set. Keep the display title and choose a different link. Removing one record from TT2TG works locally. To delete a set in Telegram, the plugin shows current pack details and calls [deleteStickerSet](https://core.telegram.org/bots/api#deletestickerset) once after separate confirmation. Only the bot that created the set can delete it.

Only the personal bot talks to api.telegram.org. A token is held in memory unless encrypted storage is selected. Android Keystore cannot isolate a plugin from other code in its host process. Local preferences contain account IDs, set names, hashes and mappings. No TikTok credentials are read. Telegram transport errors are reduced to fixed messages.

### Pack editing

TT2TG reads [Telegram membership](https://core.telegram.org/bots/api#getstickerset) when the editor opens, when the app returns to the foreground and before saving. Verified source mappings are scoped to a pack. Removing a sticker preserves its history without triggering an upload. If the same `file_unique_id` returns, the mapping becomes active again. Position or emoji alone cannot establish that a new file belongs to a previous source.

[Deletion](https://core.telegram.org/bots/api#deletestickerfromset) and [reordering](https://core.telegram.org/bots/api#setstickerpositioninset) use fresh `file_id` values. Reordering keeps a longest common subsequence in place and moves each remaining item once. TT2TG compares membership, order and title before saving and checks long batches after every ten operations. Writes are not atomic. After an interruption the plugin reads the actual result without automatically replaying writes.

The editor protects the last sticker from removal and [replacement](https://core.telegram.org/bots/api#replacestickerinset). Telegram describes replacement as removal, addition and repositioning. The Bot API does not specify what happens when the last sticker is removed. Editing [emoji](https://core.telegram.org/bots/api#setstickeremojilist) replaces the entire list with a single value. [Renaming](https://core.telegram.org/bots/api#setstickersettitle) preserves the pack address.

### Source comparison

- [MargyT](https://git.narez.xyz/narezany/MargyT) and its [Stickers.java](https://git.narez.xyz/narezany/MargyT/src/branch/main/inject/java/cat/narezany/margyt/Stickers.java) describe mod-side interception of MessageListStickerClickAbility and StickerTemplate. [tiktokmi](https://github.com/fuckramochka/tiktokmi/tree/67ccb08/inject/java/mi/tiktokmi) also looks for URLs inside the template. URL length is insufficient evidence of an original.
- [TiktokSF](https://github.com/samrat1games/TiktokSF/blob/9aa219d/inject/java/cat/narezany/margyt/FavouriteStickers.java) shows a repository approach for 47.2.41. Its getter and state class differ. The adapter here uses the supplied binary's signatures. No upstream source is bundled.
- Current [MargyT plugin docs](https://git.narez.xyz/narezany/MargyT/src/branch/main/docs/plugins.md) and [cloud_badges](https://github.com/skb8/cloud_badges/tree/1ee3690) target different API generations. The latter asks for API 5 and extends MargyPlugin.
- [Telegram Bot API](https://core.telegram.org/bots/api#stickers) supplies ownership and incremental adds. A set holds up to 120. [Telegram's import intent](https://core.telegram.org/import-stickers) relies on the Telegram client and does not provide equivalent bot-managed sync. See [format requirements](https://core.telegram.org/stickers) and [Android codec availability](https://developer.android.com/media/platform/supported-formats).
