**English** · [Русский](GUIDE.ru.md) · [Project overview](README.md)

# TT2TG on your phone

For TikTok MC 1.0.6 Beta, TikTok 47.9.3, API 3 and Android 10 or newer. Install 0.3.5 over 0.3.4 and restart TikTok. Keep your existing installation and app data. The plugin interface is in Russian.

## First test without Telegram

1. Save [TT2TG.mtp](https://github.com/speedyticket/tt2tg-plugin/releases/latest/download/TT2TG.mtp) to your phone. Leave it packed.
2. In TikTok, open **Settings and privacy → Mod settings → Plugins → Install plugin**. Choose the file, check the name and enable TT2TG. Restart TikTok if prompted.
3. In messages open the emoji panel, switch to ⭐ and scroll through your favourites. Avoid tapping stickers in the chat.
4. Return to **Plugins**. Open the **TT2TG** row near the bottom and tap the circular arrow. The plugin shows the part of the list TikTok has loaded. Scroll ⭐ again if needed.
5. Long press an item to preview it. Tap to select it in TT2TG, then tap the down arrow. Check the original under **Downloads → TT2TG**, including motion and transparency. Tap multiple items in order or use **Выбрать все** to select all items in the current filter.

If thumbnails stay blank or show an error, scroll the grid, long press one sticker and open **Settings → Diagnostics → Copy** (gear → **Диагностика → Скопировать**). Copy the report before refreshing. A line containing **попытка HTTPS** means a network request was attempted. An HTTP status means the server responded. The report contains counters, sizes, statuses and error categories. Never share messages, tokens or media links. If incompatible, disable TT2TG and restart TikTok.

## Cache and animations

- Open the plugin twice and compare **Settings → Диагностика**. Times for the list, first thumbnail, first screen and enlarged preview are in milliseconds. A dash means no completed measurement. The report lists memory, disk and TikTok cache hits, HTTPS attempts and bytes received.
- **Settings → Кэш и очистка** shows memory and disk usage. Clearing removes only TT2TG cached files for all accounts. Toggle **Автопроигрывание** separately. Grid animation pauses while scrolling and defaults to off on low-memory devices.
- Long press an animated item and select **Тест WebM** without Telegram. For a long clip choose the first three seconds or speed up. Check duration, size, codec and transparency. Tap **Сохранить** and **Открыть**. Inspect motion and edges against a contrasting background. Diagnostics include the last conversion. The down arrow always saves the original.

## Personal bot

Connect a bot only if you trust the mod and all its extensions. They share a process and can access a token in use even with Android Keystore. Saving is off by default. In memory-only mode reconnect after the process ends.

1. Open [@BotFather](https://t.me/BotFather) in Telegram, send /newbot and pick a name and a username available in BotFather. Use a dedicated bot without other clients or a webhook.
2. In TT2TG, open **Settings → Проверить подключение**. Paste your token. To reconnect automatically, select Keystore storage. Tap **Проверить**.
3. TT2TG checks HTTPS, getMe, getWebhookInfo and getUpdates. On failure, copy the report via **Settings → Диагностика → Скопировать**. Never share the token. Use **Подключить или сменить бота** to change bots. After checking a new token, verify the bot name and username. Tap **Открыть**, then **Start** in Telegram. Return to TikTok and tap **Проверить** within five minutes. The plugin checks your one-time code on request. Verify the profile and numeric Telegram ID. Confirm only your own account.
4. If the bot is busy or has a webhook, use a separate bot. TT2TG leaves existing connections intact. Revoke a leaked token with /revoke in BotFather.

## Publishing and adding stickers

- Select stickers and tap the **pack icon with a plus → Новый набор**. Enter a display title and emoji. Keep the suggested link or type a prefix. TT2TG adds `_by_botusername` automatically. **Проверить** looks up the link before uploading. **Опубликовать** confirms creation using the displayed link.
- If the set exists, connect it or tap **Другой адрес**. If Telegram rejects the address during creation, tap **Другой адрес → Проверить**. Your title, emoji and selection stay in the form. Confirm publication again. Clearing history or the cache cannot free an address.
- Open **Settings → Дольше 3 с** to skip (default), trim or speed up long clips. Changing this option in either export dialog immediately updates the same saved preference, even if you close the dialog.
- For an existing set, open the pack list, choose your pack and tap **Выбрать новые**. Review, tap **В Telegram** and confirm. TT2TG remembers the last pack and appends stickers. Creating another pack when full needs a separate confirmation.
- Use **Наборы → your pack → Обновить** to fetch the current set. Check the short name, count out of 120 and last sync time. Use **Открыть в Telegram** to open the pack. Confirmed additions can take time to appear in the client.
- **Сверить историю 0.3.0** is available for loaded favourites with legacy records. They stay out of automatic selection and the in-pack filter until verified. After confirmation, TT2TG replaces the selection and uploads files for comparison without publishing. Review any remaining selection. Different conversion settings can produce different files. Deselect unwanted items before exporting.
- **Стоп** stops after the current operation. Confirmed items and duplicates are deselected. Use **Обновить** to reconcile uncertain results without sending another publication request. Check the pack manually before clearing any unresolved operation. **Settings → Диагностика → Скопировать** copies export counts, control reads and skip reasons by selection number. The report stays in memory until the next operation or process exit.
- Items removed by hand are excluded from automatic selection using local history. Explicitly selecting one triggers a warning. A history reset or link import cannot recover all mappings. Check the set manually.
- Format filters inspect unknown originals automatically, which uses bandwidth. If a codec or format is unsupported, use the down arrow to save the original. Animations are never silently flattened for publication.
- **Settings → Отключить и удалить данные** removes local preferences and history. Downloads and Telegram sets remain. Install updates over the existing plugin with the same ID, `speedyticket.tt2tg`, and check settings after restarting.

## If the Telegram client shows an old pack

1. Keep your local history. Open **Наборы → your pack → Состав с сервера** and check the short name and count. TT2TG reads the list and previews directly from Telegram. The last page opens first. Videos appear as still frames.
2. If the client shows fewer stickers, copy the link from that screen and open it in a different Telegram client. If only the Android client is out of date, open Telegram’s sticker settings, tap ⋮ beside the set and choose **Archive** or **Hide**. Wait for the Undo button to disappear. Return to TT2TG, tap **Открыть в Telegram** and add the pack again. Skip this step if archiving is unavailable. Never choose **Delete for everyone** to refresh a set.
3. Tap **Сверить вручную** to compare unresolved uploads with the indicated pack positions. Tap **Это один и тот же стикер** only for a clear match. Check video playback in Telegram as well. **Пропустить без подтверждения** excludes the item from automatic selection. Select it again from **Все** if needed.
4. After restarting, select the remaining stickers and check the destination before publishing. Confirmed and deferred items are excluded from repeated sends. An uncertain write without a match or a missing count increase pauses the queue for review.

Screenshots are enabled for server previews and enlarged stickers. Hide the title and short name before sharing if you want to keep the link private. Capture protection remains enabled for manual comparisons and token entry.

## Removing one pack

Open **Наборы → your pack**. If you have cleared your history, use **Подключить по ссылке** for an existing set created by this bot.

- **Убрать из TT2TG** removes only this local record and its history. If the set has already been deleted in Telegram, **Обновить** offers the same option.
- **Удалить из Telegram** fetches the current title, short name and sticker count. Check the address. **Удалить для всех** permanently deletes the set for everyone. Its link may remain unavailable.
- If deletion is unconfirmed, TT2TG keeps the local record. Use **Обновить** to check the result. The plugin never retries deletion automatically.
