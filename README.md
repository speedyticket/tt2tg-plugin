**English** · [Русский](README.ru.md)

# TT2TG for Android

[Download TT2TG.mtp](https://github.com/speedyticket/tt2tg-plugin/releases/latest/download/TT2TG.mtp) · [Installation and BotFather](GUIDE.en.md) · [Releases](https://github.com/speedyticket/tt2tg-plugin/releases)

TT2TG is a user plugin for **TikTok MC 1.0.6 Beta, TikTok 47.9.3, Plugin API 3** on Android 10+. It reads the loaded favourites, saves originals to Downloads and can publish selected stickers to sets owned by your Telegram account. It runs on your phone. The interface is currently in Russian.

**0.4.0** remembers the active pack. Select stickers and tap **Добавить**. To change the link, open **Мои наборы → pack menu → Создать копию**. Install over 0.3.5 and restart TikTok without clearing data.

## How it works

The host loads a single DEX through its plugin manager. The compile-time stubs in `api/` are excluded from the package. The separate 2.49 APK is independent. There is no official favourites callback in API 3.

The adapter follows `BasicFavouriteStickerPageCell.U5` in the target APK. It reads `getFavouriteStickersFlow()` via `X.085z.LLLLZI()`, unwraps the current value and preserves first-seen order. It uses `StickerBase.id` or a digest of a stable image URI. It reads originals from `currentImage()` with a base image fallback. Thumbnails are display-only. Open and scroll favourites first. TT2TG never forces pagination or sends stickers to a chat. Version 47.9.3 contains internal `refreshFavouriteStickers` and `loadMoreFavouriteStickers` methods. They depend on repository state, panel parameters and a Kotlin continuation. API 3 provides no public pagination contract or completion signal. The plugin reads the current snapshot until safe pagination can be verified on a device.

The plugin keeps up to 12 MiB of decoded thumbnails in memory. A private 96 MiB disk cache holds thumbnails and recently used originals. Entries are scoped by a hash of the current account and identified by sticker ID and media revision. If account lookup fails, entries have a unique scope for that window. Files use atomic replacement and checksums. Old entries are removed after 14 days of inactivity on indexing or lookup. A shared fetch serves concurrent requests for the same original.

Visible thumbnails have priority over animation and nearby rows. The grid uses four workers, or two on low-memory devices. A dedicated worker opens the original over the cached thumbnail. Visible GIF and animated WebP previews loop at reduced resolution. Autoplay pauses during scrolling. There are limits of 12 simultaneous animations (three on low-memory devices), 4 MiB per grid animation and 10 MiB of compressed animation data overall. A still preview remains for other items.

An exact URL lookup in TikTok's encoded Fresco cache precedes a network request. The downloader accepts standard HTTPS port 443, checks DNS results, limits each file to 16 MiB and follows up to three redirects to the original host or recognised CDNs. The local report summarises image dimensions, HTTP status, cache hits, formats, byte counts and failure categories. It excludes URLs, user identifiers, exception messages and bot tokens.

### Telegram

**Check connection** probes the public HTTPS endpoint, then calls getMe, getWebhookInfo and a non-acknowledging getUpdates request on a dedicated bot. Ordinary calls use JSON. Only file uploads use multipart. The report lists stages, durations, exception classes, HTTP statuses and Telegram codes. Keep your token private. TT2TG uses the username returned by getMe without checking the ending.

Enter only the prefix. [createNewStickerSet](https://core.telegram.org/bots/api#createnewstickerset) requires `_by_<bot_username>`. TT2TG compares the name against the link preview before creating the set. It never adds random characters. Copies reuse Telegram [InputSticker](https://core.telegram.org/bots/api#inputsticker) file IDs, order, formats and the [optional emoji](https://core.telegram.org/bots/api#sticker) or the configured default. Telegram does not expose a complete emoji or keyword list here.

TT2TG uploads in selection order and creates the first 1–50 eligible stickers together. It appends the rest individually. [addStickerToSet](https://core.telegram.org/bots/api#addstickertoset) can succeed without adding a duplicate. TT2TG reads [membership](https://core.telegram.org/bots/api#getstickerset) before appending, after each group of ten and after the final partial group. A regular pack holds 120.

| Scenario | 0.3.5 | 0.4.0 | Saved |
| --- | ---: | ---: | ---: |
| Create 42 | 167 | 44 | 123 |
| Create 51 | 203 | 55 | 148 |
| Append 42 | 169 | 90 | 79 |

Measured in `checks/BatchCheck.java` with a simulated API and unchanged IDs. Counts include uploads, writes and membership reads. Address lookup adds one request to both create paths. Retries and verification downloads vary with Telegram responses.

[uploadStickerFile](https://core.telegram.org/bots/api#uploadstickerfile) returns a File while membership returns Sticker objects. The API does not guarantee identity across publication. Device reports showed both identical and different bytes under changed IDs. The server-side cause is unknown. TT2TG checks `file_unique_id`, then uses [getFile](https://core.telegram.org/bots/api#getfile) when needed to compare SHA-256 of the sent file, both Telegram documents and full static WebP pixel data with dimensions. A single animation frame, position or count increase cannot prove a match.

The queue saves order, animation mode, emoji, file references and state before each mutation. An ambiguous response triggers reads without replaying the write. Older pending and review items go through the same checks after export, on open, refresh and supported Android reconnect notifications. Temporary read failures get one delayed retry. Rate limits respect Telegram’s retry interval. Users resume remaining writes explicitly. Copies inherit local mappings only for verified members.

Checking a link does not reserve the address. Telegram can reject a short name during creation even if getStickerSet finds no set. Keep the display title and choose a different link. Removing one record from TT2TG works locally. To delete a set in Telegram, the plugin shows current pack details and calls [deleteStickerSet](https://core.telegram.org/bots/api#deletestickerset) once after separate confirmation. Only the bot that created the set can delete it.

### Source comparison

- [MargyT](https://git.narez.xyz/narezany/MargyT) and its [Stickers.java](https://git.narez.xyz/narezany/MargyT/src/branch/main/inject/java/cat/narezany/margyt/Stickers.java) describe mod-side interception of MessageListStickerClickAbility and StickerTemplate. [tiktokmi](https://github.com/fuckramochka/tiktokmi/tree/67ccb08/inject/java/mi/tiktokmi) also looks for URLs inside the template. URL length is insufficient evidence of an original.
- [TiktokSF](https://github.com/samrat1games/TiktokSF/blob/9aa219d/inject/java/cat/narezany/margyt/FavouriteStickers.java) shows a repository approach for 47.2.41. Its getter and state class differ. The adapter here uses the supplied binary's signatures. No upstream source is bundled.
- Current [MargyT plugin docs](https://git.narez.xyz/narezany/MargyT/src/branch/main/docs/plugins.md) and [cloud_badges](https://github.com/skb8/cloud_badges/tree/1ee3690) target different API generations. The latter asks for API 5 and extends MargyPlugin.
- [Telegram Bot API](https://core.telegram.org/bots/api#stickers) supplies ownership and incremental adds. A set holds up to 120. [Telegram's import intent](https://core.telegram.org/import-stickers) relies on the Telegram client and does not provide equivalent bot-managed sync. See [format requirements](https://core.telegram.org/stickers) and [Android codec availability](https://developer.android.com/media/platform/supported-formats).

## Build and verification

Use PowerShell 7 on Windows and JDK 21 via JAVA_HOME or a local .tools/jdk-21* directory. Development used Microsoft OpenJDK 21.0.13. The build downloads missing Android 35 stubs, Google R8 8.7.18 and optional test-only org.json into .tools, then checks SHA-256. It compiles host headers separately, invokes D8 only on plugin classes and writes dist/TT2TG.mtp. No APK, SDK installation, Python or signing key is needed to rebuild.

```powershell
./build.ps1 -Test
./build.ps1 -LiveTest
./checks/webm.ps1 -FFmpeg ffmpeg
```

The first command runs offline tests after dependency setup. The optional second command also probes api.telegram.org without a token and downloads and decodes the published project icon using Windows network settings. The optional third command checks the Java WebM writer using desktop FFmpeg with libvpx. The ZIP contains three root entries. Host unpack limits are 64 entries, 64 KiB for manifest, 16 MiB for DEX and 1 MiB for icon.

| Evidence | Status |
| --- | --- |
| Device | Favourites, animations, creation and additions worked in previous builds. [Telegram can show stale results for up to an hour](https://bugs.telegram.org/c/39647). |
| Automated | 49 pairs of signed links on a simulated regional CDN, 1,500 synthetic IDs with duplicates, redirects, privacy checks, real HTTPS transfer and desktop PNG decoding, simulated Telegram writes, delayed reads, concurrent edits, duplicates, interruption recovery and animation preferences. Independent libvpx decoding preserved the alpha mask in 10 VP9 frames. |
| Pending on Android | Upgrading from 0.3.5, form layout, mixed-format copy, process restart and delayed client refresh. |
| Limits | Only loaded pages. Format filters may need to download originals. No automatic destructive sync. |

Static PNG, JPEG and WebP use aspect-preserving Android WebP conversion up to 512 KiB. Experimental short GIF, animated WebP and MP4 conversion uses MediaCodec twice for VP9 colour and mask, then muxes WebM BlockAdditional alpha. The two streams need flexible YUV input, compatible frame timestamps and a functioning VP9 encoder. The plugin tests decreasing rates against 256 KiB. APNG, WebM input, oversized frames, unsupported codecs and clips outside 67–60000 ms are skipped for publication. Clips longer than three seconds are skipped by default. Choose trimming or speeding up explicitly. Original download is independent.

Only the personal bot talks to api.telegram.org. A token is held in memory unless encrypted storage is selected. Android Keystore cannot isolate a plugin from other code in its host process. Local preferences contain account IDs, set names, hashes and mappings. No TikTok credentials are read. Telegram transport errors are reduced to fixed messages.
