**English** · [Русский](README.ru.md)

# TT2TG for Android

[Download TT2TG.mtp](https://github.com/speedyticket/tt2tg-plugin/releases/latest/download/TT2TG.mtp) · [Installation and BotFather](GUIDE.en.md) · [Releases](https://github.com/speedyticket/tt2tg-plugin/releases)

TT2TG is a user plugin for **TikTok MC 1.0.6 Beta, TikTok 47.9.3, Plugin API 3** on Android 10+. It reads the loaded favourites, saves originals to Downloads and can publish selected stickers to sets owned by your Telegram account. It runs on your phone. The interface is currently in Russian.

**0.3.5** allows screenshots of server previews and adds a guide for refreshing a stale pack in Telegram. Install over 0.3.4 and restart TikTok. Open **Наборы → your pack → Состав с сервера → В Telegram старый состав?**.

## How it works

The host loads a single DEX through its plugin manager. The compile-time stubs in `api/` are excluded from the package. The separate 2.49 APK is independent. There is no official favourites callback in API 3.

The adapter follows `BasicFavouriteStickerPageCell.U5` in the target APK. It reads `getFavouriteStickersFlow()` via `X.085z.LLLLZI()`, unwraps the current value and preserves first-seen order. It uses `StickerBase.id` or a digest of a stable image URI. It reads originals from `currentImage()` with a base image fallback. Thumbnails are display-only. Open and scroll favourites first. TT2TG never forces pagination or sends stickers to a chat.

The plugin keeps up to 12 MiB of decoded thumbnails in memory. A private 96 MiB disk cache holds thumbnails and recently used originals. Entries are scoped by a hash of the current account and identified by sticker ID and media revision. If account lookup fails, entries have a unique scope for that window. Files use atomic replacement and checksums. Old entries are removed after 14 days of inactivity on indexing or lookup. A shared fetch serves concurrent requests for the same original.

Visible thumbnails have priority over animation and nearby rows. The grid uses four workers, or two on low-memory devices. A dedicated worker opens the original over the cached thumbnail. Visible GIF and animated WebP previews loop at reduced resolution. Autoplay pauses during scrolling. There are limits of 12 simultaneous animations (three on low-memory devices), 4 MiB per grid animation and 10 MiB of compressed animation data overall. A still preview remains for other items.

An exact URL lookup in TikTok's encoded Fresco cache precedes a network request. The downloader accepts standard HTTPS port 443, checks DNS results, limits each file to 16 MiB and follows up to three redirects to the original host or recognised CDNs. The local report summarises image dimensions, HTTP status, cache hits, formats, byte counts and failure categories. It excludes URLs, user identifiers, exception messages and bot tokens.

### Telegram

**Check connection** probes the public HTTPS endpoint, then calls getMe, getWebhookInfo and a non-acknowledging getUpdates request on a dedicated bot. Ordinary calls use JSON. Only file uploads use multipart. The report lists stages, durations, exception classes, HTTP statuses and Telegram codes. Keep your token private. TT2TG uses the username returned by getMe without checking the ending.

Bot-managed set names must end in `_by_<bot_username>` under the [Bot API](https://core.telegram.org/bots/api#createnewstickerset). The [Android import intent](https://github.com/DrKLO/TelegramStickersImport) creates a new set every time. For a manually chosen short name, use Telegram's own sticker tools. A set created outside the bot cannot be maintained by TT2TG through that bot.

[addStickerToSet](https://core.telegram.org/bots/api#addstickertoset) can succeed for a duplicate without changing the set. TT2TG checks the short name and contents via [getStickerSet](https://core.telegram.org/bots/api#getstickerset). TT2TG checks for growth and a matching identifier or file. If identifiers differ, it uses [getFile](https://core.telegram.org/bots/api#getfile) to verify SHA-256 and, when needed, compare both Telegram copies and the full decoded pixels of static WebP images. After an accepted addition and two reads showing the same new entry, the queue can continue while holding the unmatched item for review. Deferred items stay out of confirmed counts and repeated sends. A count increase alone never proves a match.

Checking a link does not reserve the address. Telegram can reject a short name during creation even if getStickerSet finds no set. Keep the display title and choose a different link. Removing one record from TT2TG works locally. To delete a set in Telegram, the plugin shows current pack details and calls [deleteStickerSet](https://core.telegram.org/bots/api#deletestickerset) once after separate confirmation. Only the bot that created the set can delete it.

### Source comparison

- [MargyT](https://git.narez.xyz/narezany/MargyT) and its [Stickers.java](https://git.narez.xyz/narezany/MargyT/src/branch/main/inject/java/cat/narezany/margyt/Stickers.java) describe mod-side interception of MessageListStickerClickAbility and StickerTemplate. [tiktokmi](https://github.com/fuckramochka/tiktokmi/tree/67ccb08/inject/java/mi/tiktokmi) also looks for URLs inside the template. URL length is insufficient evidence of an original.
- [TiktokSF](https://github.com/samrat1games/TiktokSF/blob/9aa219d/inject/java/cat/narezany/margyt/FavouriteStickers.java) shows a repository approach for 47.2.41. Its getter and state class differ. The adapter here uses the supplied binary's signatures. No upstream source is bundled.
- Current [MargyT plugin docs](https://git.narez.xyz/narezany/MargyT/src/branch/main/docs/plugins.md) and [cloud_badges](https://github.com/skb8/cloud_badges/tree/1ee3690) target different API generations. The latter asks for API 5 and extends MargyPlugin.
- [Telegram Bot API](https://core.telegram.org/bots/api#stickers) supplies ownership and incremental adds. TT2TG creates a regular set with one sticker, then appends individually, checking membership after writes. A set holds up to 120. [Telegram's import intent](https://core.telegram.org/import-stickers) relies on the Telegram client and does not provide equivalent bot-managed sync. See [format requirements](https://core.telegram.org/stickers) and [Android codec availability](https://developer.android.com/media/platform/supported-formats).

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
| Device | 0.3.0 connected to Telegram, created a pack, cached media and played animated previews. Later additions did not appear in the Telegram client. |
| Automated | 49 pairs of signed links on a simulated regional CDN, 1,500 synthetic IDs with duplicates, redirects, privacy checks, real HTTPS transfer and desktop PNG decoding, simulated Telegram writes, delayed reads, concurrent edits, duplicates, interruption recovery and animation preferences. Independent libvpx decoding preserved the alpha mask in 10 VP9 frames. |
| Pending on Android | 0.3.5 screenshots, pack previews and file comparison, deletion, additions, legacy history checks, animation preferences after restart, MediaStore and Android VP9 output. |
| Limits | Only loaded pages. Format filters may need to download originals. No automatic destructive sync. |

Static PNG, JPEG and WebP use aspect-preserving Android WebP conversion up to 512 KiB. Experimental short GIF, animated WebP and MP4 conversion uses MediaCodec twice for VP9 colour and mask, then muxes WebM BlockAdditional alpha. The two streams need flexible YUV input, compatible frame timestamps and a functioning VP9 encoder. The plugin tests decreasing rates against 256 KiB. APNG, WebM input, oversized frames, unsupported codecs and clips outside 67–60000 ms are skipped for publication. Clips longer than three seconds are skipped by default. Choose trimming or speeding up explicitly. Original download is independent.

Only the personal bot talks to api.telegram.org. A token is held in memory unless encrypted storage is selected. Android Keystore cannot isolate a plugin from other code in its host process. Local preferences contain account IDs, set names, hashes and mappings. No TikTok credentials are read. Telegram transport errors are reduced to fixed messages. After process loss, reopen the collection and choose new items again. Recovery relies on Telegram data and locally saved mappings. An uncertain addition can require manual reconciliation. Keep a dedicated bot and avoid concurrent edits.
