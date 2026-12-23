**English** · [Русский](GUIDE.ru.md) · [Project overview](README.md)

# TT2TG on your phone

For TikTok MC 1.0.6 Beta, TikTok 47.9.3, API 3 and Android 10 or newer. Install 0.2.1 over the prior version and restart TikTok. Keep your existing installation and app data. The plugin interface is in Russian.

## First test without Telegram

1. Save [TT2TG.mtp](https://github.com/speedyticket/tt2tg-plugin/releases/latest/download/TT2TG.mtp) to your phone. Leave it packed.
2. In TikTok, open **Settings and privacy → Mod settings → Plugins → Install plugin**. Choose the file, check the name and enable TT2TG. Restart TikTok if prompted.
3. In messages open the emoji panel, switch to ⭐ and scroll through your favourites. Avoid tapping stickers in the chat.
4. Return to **Plugins**. Open the **TT2TG** row near the bottom and tap the circular arrow. The plugin shows the part of the list TikTok has loaded. Scroll ⭐ again if needed.
5. Long press an item to preview it. Tap to select it in TT2TG, then tap the down arrow. Check the original under **Downloads → TT2TG**, including motion and transparency. Tap multiple items in order or use **Выбрать все** to select all items in the current filter.

If thumbnails stay blank or show an error, scroll the grid, long press one sticker and open **Settings → Diagnostics → Copy** (gear → **Диагностика → Скопировать**). Copy the report before refreshing. A line containing **попытка HTTPS** means a network request was attempted. An HTTP status means the server responded. The report contains counters, sizes, statuses and error categories. Never share messages, tokens or media links. If incompatible, disable TT2TG and restart TikTok.

## Personal bot

Connect a bot only if you trust the mod and all its extensions. They share a process and can access a token in use even with Android Keystore. Saving is off by default. In memory-only mode reconnect after the process ends.

1. Open [@BotFather](https://t.me/BotFather) in Telegram, send /newbot and pick a name and a unique username ending in bot. Use a dedicated bot without other clients or a webhook.
2. In TT2TG, open **Settings → Подключить или сменить бота**. Paste your token. To reconnect automatically, select Keystore storage. Tap **Проверить**.
3. Check the bot name and username. Tap **Открыть**, then **Start** in Telegram. Return to TikTok and tap **Проверить** within five minutes. The plugin checks your one-time code on request. Verify the profile and numeric Telegram ID. Confirm only your own account.
4. If the bot is busy or has a webhook, use a separate bot. TT2TG leaves existing connections intact. Revoke a leaked token with /revoke in BotFather.

## Publishing and adding stickers

- Select items. Tap the **pack icon with a plus → Новый набор**. Enter a title, check the short name ending in `_by_botusername` and choose an emoji. Tap **Проверить** to review. Only **Опубликовать** starts sending media to Telegram. Pack links can be shared.
- For an existing set, open the pack list, choose your pack and tap **Выбрать новые**. Review, tap **В Telegram** and confirm. TT2TG remembers the last pack and appends stickers. Creating another pack when full needs a separate confirmation.
- Completed items are deselected. Check the set before retrying remaining items. **Стоп** stops after the current operation. After a restart, select the pack and new items again. Verify any unconfirmed addition manually.
- Items removed by hand are excluded from automatic selection using local history. Explicitly selecting one triggers a warning. A history reset or link import cannot recover all mappings. Check the set manually.
- Format filters work after the original is read. If a codec or format is unsupported, use the down arrow to save the original. Animations are never silently flattened for publication.
- **Settings → Отключить и удалить данные** removes local preferences and history. Downloads and Telegram sets remain. Install updates over the existing plugin with the same ID, `speedyticket.tt2tg`, and check settings after restarting.
