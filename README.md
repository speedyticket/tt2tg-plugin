# TT2TG for Android

TT2TG 0.2.0 is a **device-test build** of a TikTok MC user plugin. It reads the loaded favourites snapshot, saves original files to Downloads and can send selected stickers to a personal Telegram bot. No service, browser login, APK replacement or separate companion app is required by the design.

[Установка, BotFather и проверка на телефоне](GUIDE.ru.md)

## Target and evidence

The supplied APK identifies itself as com.zhiliaoapp.musically 47.9.3, mod 1.0.6 Beta (built 2026-11-22). Its Plugin.API is 3. Plugins.supported returns true. The external com.rezvorck.tiktokplugin 2.49 APK is independent. All 12 pages of the supplied guide were reviewed. Its 47.1.4 example is stale. TT2TG targets 47.9.3 and Android 10+ specifically.

The host provides com.ss.android.ugc.aweme.ttp.plugin.Plugin, host(), onStart(Context), onStop(), activity callbacks, onScreen(Activity,String) and PluginContext. The latter exposes screen(), prefs(), addSettingsRow(String,String,Tapped), offer(String,Tapped), showWindow(String,String), progress(String,int), progressGone(), away(String,Runnable) and fetch(String). Tapped.tapped() takes no arguments. Only the compile-time surface used here is in api/. No favourites callback exists in that surface.

The read-only adapter follows the references in BasicFavouriteStickerPageCell.U5, classes51.dex. X.085z.LLLLZI() returns a repository implementing X.0DNN. getFavouriteStickersFlow(), X.03i7.getValue() and X.0E3z.LIZ() expose its current list. It keeps first-seen order, identifies entries by StickerBase.id or a digest of a non-query image URI and reads StickerItem.currentImage().urlList, with stickerBase.image as fallback. currentThumbnail is only for display. It never uses a chat, a captured screen or a thumbnail as the exported file. Actual CDN access and the exact list returned at runtime remain unverified. The repository has separate refresh and loadMore methods. The plugin never forces those calls. Open and scroll favourites in TikTok first. A future host API could expose paged favourites with stable IDs and original media streams.

### Source comparison

- [MargyT](https://git.narez.xyz/narezany/MargyT) and its [Stickers.java](https://git.narez.xyz/narezany/MargyT/src/branch/main/inject/java/cat/narezany/margyt/Stickers.java) describe mod-side interception of MessageListStickerClickAbility and StickerTemplate. [tiktokmi](https://github.com/fuckramochka/tiktokmi/tree/67ccb08/inject/java/mi/tiktokmi) also looks for URLs inside the template. URL length is insufficient evidence of an original.
- [TiktokSF](https://github.com/samrat1games/TiktokSF/blob/9aa219d/inject/java/cat/narezany/margyt/FavouriteStickers.java) shows a repository approach for 47.2.41. Its getter and state class differ. The adapter here uses the supplied binary's signatures. No upstream source is bundled.
- Current [MargyT plugin docs](https://git.narez.xyz/narezany/MargyT/src/branch/main/docs/plugins.md) and [cloud_badges](https://github.com/skb8/cloud_badges/tree/1ee3690) target different API generations. The latter asks for API 5 and extends MargyPlugin.
- [Telegram Bot API](https://core.telegram.org/bots/api#stickers) supplies ownership and incremental adds. TT2TG creates a regular set with one sticker, then appends individually, checking membership after writes. A set holds up to 120. [Telegram's import intent](https://core.telegram.org/import-stickers) relies on the Telegram client and does not provide equivalent bot-managed sync. See [format requirements](https://core.telegram.org/stickers) and [Android codec availability](https://developer.android.com/media/platform/supported-formats).

## Build and verification

Use PowerShell 7 on Windows and JDK 21 via JAVA_HOME or a local .tools/jdk-21* directory. Development used Microsoft OpenJDK 21.0.13. The build downloads missing Android 35 stubs, Google R8 8.7.18 and optional test-only org.json into .tools, then checks SHA-256. It compiles host headers separately, invokes D8 only on plugin classes and writes dist/TT2TG.mtp. No APK, SDK installation, Python or signing key is needed to rebuild.

```powershell
./build.ps1 -Test
./checks/webm.ps1 -FFmpeg ffmpeg
```

The second command is optional and requires a desktop FFmpeg with libvpx. It checks the Java WebM writer independently of Android. The ZIP contains three root entries. Host unpack limits are 64 entries, 64 KiB for manifest, 16 MiB for DEX and 1 MiB for icon.

| Evidence | Status |
| --- | --- |
| Real device | User confirmed 0.1.0 installed, opened and listed 49 unique entries, with no working previews. No ADB device for 0.2.0. No live bot messages or publications. |
| Local checks | DEX inspection, package build, 1,500 synthetic IDs with repeated rows, original/preview separation, URL policy, media signatures, code expiry and private sender matching, mocked request fields, per-set history, manual deletion and pending reconciliation. Independent libvpx decode of 10 generated VP9 frames preserved alpha. |
| Needs a phone | Update from 0.1.0, settings lifetime, actual favourites and CDN, MediaStore, Android rendering, memory use, VP9 encoder, Keystore, Telegram binding and real pack creation and updates. |
| Limits | Loaded pages only. No chat hooks, arbitrary APK support, silent restore, automatic destructive sync, per-item emoji editor or ZIP export. Preview grid uses stills. Long press uses Android ImageDecoder. Format filters cover classified media only. |

Static PNG, JPEG and WebP use aspect-preserving Android WebP conversion up to 512 KiB. Experimental short GIF, animated WebP and MP4 conversion uses MediaCodec twice for VP9 colour and mask, then muxes WebM BlockAdditional alpha. The two streams need flexible YUV input, compatible frame timestamps and a functioning VP9 encoder. The plugin tests decreasing rates against 256 KiB. APNG, WebM input, oversized frames, unsupported codecs and clips outside 67–3000 ms are skipped for publication. Original download is independent. Downloads require recognised signatures, an allowed HTTPS host and at most 16 MiB each. Up to three redirects are checked individually.

Version 0.2.0 tries the host's encoded Fresco disk cache first for each supplied HTTPS URL, using the request key factory and normal/small stores identified in the 47.9.3 DEX. It never enumerates files. Unlisted domains are eligible for local cache lookup only. Cache misses use the Android HTTPS client for allowed domains. An unavailable thumbnail falls back to original bytes. The local report covers model counts and declared dimensions, unique preview outcomes, cache and HTTP activity, recognised types, byte counts and fixed error categories. It excludes URLs, exception messages and user identifiers. HTTP tests use simulated responses. The cause on the reported phone remains undetermined until runtime diagnostics are available.

Only the personal bot talks to api.telegram.org. A token is held in memory unless encrypted storage is selected. Android Keystore cannot isolate a plugin from other code in its host process. Local preferences contain account IDs, set names, hashes and mappings. No TikTok credentials are read. Telegram transport errors are reduced to fixed messages. After process loss, reopen the collection and choose new items again. Recovery relies on Telegram file_unique_id and locally saved mappings. An uncertain addition can require manual reconciliation. Keep a dedicated bot and avoid concurrent edits.

The previous implementation is preserved locally in legacy/mini-app at 2a1317f.
