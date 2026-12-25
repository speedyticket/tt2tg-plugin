**English** · [Русский](GUIDE.ru.md) · [Project overview](README.en.md)

# TT2TG on your phone

For Android 10 or later and public builds of TikTok MC with Plugin API 3. Install 0.5.2 over 0.5.0 or 0.5.1 and restart TikTok. Keep the existing plugin and app data. The interface is in Russian.

## First test without Telegram

1. Download [TT2TG-48.3.3.mtp](https://github.com/speedyticket/tt2tg-plugin/releases/latest/download/TT2TG-48.3.3.mtp) for TikTok MC 2.0.0 or [TT2TG-47.9.3.mtp](https://github.com/speedyticket/tt2tg-plugin/releases/latest/download/TT2TG-47.9.3.mtp) for MC 1.0.6 Beta. The unversioned `TT2TG.mtp` is identical to the 48.3.3 package. Leave the file packed.
2. In TikTok, open **Settings and privacy → Mod settings → Plugins → Install plugin**. Choose the file, check the name and enable TT2TG. Restart TikTok if prompted.
3. In messages open the emoji panel, switch to ⭐ and scroll through your favourites. Avoid tapping stickers in the chat.
4. Return to **Plugins**. Open the **TT2TG** row near the bottom and tap the circular arrow. The plugin shows the part of the list TikTok has loaded. Scroll ⭐ again if needed.
5. Long press an item to preview it. Tap to select it in TT2TG, then tap the down arrow. Check the original under **Downloads → TT2TG**, including motion and transparency. Tap multiple items in order or use **Выбрать все** to select all items in the current filter.

If thumbnails stay blank or show an error, scroll the grid, long press one sticker and open **Settings → Advanced → Diagnostics → Copy** (gear → **Дополнительно → Диагностика → Скопировать**). Copy the report before refreshing. A line containing **попытка HTTPS** means a network request was attempted. An HTTP status means the server responded. The report contains counters, sizes, statuses and error categories. Never share messages, tokens or media links. If incompatible, disable TT2TG and restart TikTok.

## After updating TikTok MC

The message `written for TikTok …` means the loader stopped the plugin because the versions differ. Use **Install plugin** to update in place. Long-pressing removes the plugin. Check the toggle and restart TikTok.

If TT2TG opens without favourites, check your packs and Telegram connection. Open favourites in Messages, return and refresh. If the problem persists, open **Settings → Дополнительно → Диагностика**. Keep the lines showing TikTok version, API, profile, read stage and cache status. Leave your history intact.

## Cache and animations

- Open the plugin twice and compare **Settings → Дополнительно → Диагностика**. Times for the list, first thumbnail, first screen and enlarged preview are in milliseconds. A dash means no completed measurement. The report lists memory, disk and TikTok cache hits, HTTPS attempts and bytes received. Scroll intervals measure the time between list callbacks and give a rough indication of smoothness. The **Сверка** section groups unresolved items across all packs by cause.
- **Settings → Дополнительно → Хранилище и кэш** shows memory and disk usage. Clearing removes only TT2TG cached files for all accounts. Toggle **Автовоспроизведение** separately. Grid animation pauses while scrolling and defaults to off on low-memory devices.
- Long press an animated item and select **Тест WebM** without Telegram. For a long clip choose the first three seconds or speed up. Check duration, size, codec and transparency. Tap **Сохранить** and **Открыть**. Inspect motion and edges against a contrasting background. Diagnostics include the last conversion. The down arrow always saves the original.

## Personal bot

Connect a bot only if you trust the mod and all its extensions. They share a process and can access a token in use even with Android Keystore. Saving is off by default. In memory-only mode reconnect after the process ends.

1. Open [@BotFather](https://t.me/BotFather) in Telegram, send /newbot and pick a name and a username available in BotFather. Use a dedicated bot without other clients or a webhook.
2. In TT2TG, open **Settings → Telegram → Подключить бота**. Paste your token. To reconnect automatically, select Keystore storage. Tap **Проверить**.
3. TT2TG checks HTTPS, getMe, getWebhookInfo and getUpdates. On failure, copy the report via **Settings → Дополнительно → Диагностика → Скопировать**. Never share the token. Use **Telegram → Сменить бота** to change bots. After checking a new token, verify the bot name and username. Tap **Открыть**, then **Start** in Telegram. Return to TikTok and tap **Проверить** within five minutes. The plugin checks your one-time code on request. Verify the profile and numeric Telegram ID. Confirm only your own account.
4. If the bot is busy or has a webhook, use a separate bot. TT2TG leaves existing connections intact. Revoke a leaked token with /revoke in BotFather.

## Publishing and adding stickers

1. Select stickers in publication order and tap **Создать набор**. If a pack is already active, use the selector below the heading and choose **Создать набор**.
2. Enter the title, address prefix and emoji. For ExampleBot, entering `memes` previews `https://t.me/addstickers/memes_by_ExampleBot`. Telegram requires the grey suffix. If the link is taken, tap a suggestion or type another prefix and approve the new preview.
3. For additions, check the active title, open **Новые**, select stickers and tap **Добавить**. TT2TG remembers the pack, emoji and long animation policy. Change the latter two in settings. Each pack holds up to 120 stickers. You can create another pack for the rest.
4. After stopping, open the selector and tap **three-dot menu → Продолжить экспорт** beside the pack. If files still need uploading, open favourites in the same TikTok account and refresh the list. Observe any wait time shown by Telegram.

## Pack editor

Tap the name above the grid to open **Мои наборы**. Tap a pack to select it or the checked pack to open its editor. To edit another pack without switching, use **three-dot menu → Редактировать**. The editor includes stickers added directly in Telegram. The **В наборе** tab on the main screen shows only stickers linked to your TikTok favourites. Bots can edit packs they created.

- Tap a sticker to enlarge it. Long-press to remove it, replace it with a TikTok favourite or replace its emoji list with one new emoji. WebM supports short animated previews. TGS uses thumbnails.
- Tap **Выбрать**, select stickers and confirm removal. This changes the pack for everyone and leaves TikTok favourites intact. The editor protects the last sticker from removal or replacement.
- Tap **Порядок**, hold a sticker and drag it. Choose **Сохранить** (Save) or **Отмена** (Cancel). If membership or order changed before saving, repeat the move on the refreshed grid.
- Use the three-dot menu to rename the pack, open it or copy its link. Renaming keeps the address unchanged.

Removed stickers remain under **Все** (All) while they are in your favourites. They stay out of **Новые** (New). To add one back, select it manually.

Bulk edits run in steps. If interrupted, wait for any Telegram cooldown to end and refresh the pack. Check the remaining stickers before trying again. Avoid editing in another client while saving.

## Changing a link

Open **Мои наборы → three-dot menu → Создать копию**. Enter a new prefix and check the preview. TT2TG uses current Telegram membership, so there is no need to reselect stickers. The source and its link remain intact. Check the active pack after creation. People using the old link will need the new one.

## When verification takes longer

Avoid resending the same files. Reopening TT2TG or refreshing the pack checks membership again. Open the editor to browse the pack. If automatic matching remains impossible, open **pack menu → Ещё → Сверить вручную**. Tap either sticker to zoom in. If the source is missing, check your TikTok account and tap **Повторить загрузку**. Confirm only known matches. One frame cannot prove identical animations. **Пропустить без подтверждения** excludes an item from automatic selection. Older history has a separate recovery tool in the menu.

## If Telegram displays a stale pack

[Telegram explains](https://bugs.telegram.org/c/39647) that changes can take up to an hour. The Bot API has no documented way to refresh an installed pack on demand. Check the exact link in another client if necessary. Keep the pack intact. For optional archive instructions, open the editor’s **three-dot menu → В Telegram старый состав?**.

## Removing one pack

Open **Мои наборы → pack menu → Ещё**. If you have cleared your history, use **Подключить по ссылке** for an existing set created by this bot.

- **Убрать из TT2TG** removes only this local record and its history. If the set has already been deleted in Telegram, **Обновить состав** offers the same option.
- **Удалить из Telegram** fetches the current title, short name and sticker count. Check the address. **Удалить для всех** permanently deletes the set for everyone. Its link may remain unavailable.
- If deletion is unconfirmed, TT2TG keeps the local record. Use **Обновить** to check the result. The plugin never retries deletion automatically.
