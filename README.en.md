[Русский](README.md) · **English**

# TT2TG

TT2TG is an Android plugin for moving your favourite TikTok MC stickers to Telegram. Save the original files to your phone, create a sticker pack or add to an existing one.

**[Download for TikTok 48.3.3](https://github.com/speedyticket/tt2tg-plugin/releases/latest/download/TT2TG-48.3.3.mtp)** · [User guide](GUIDE.en.md) · [All releases](https://github.com/speedyticket/tt2tg-plugin/releases)

## Features

- Save original sticker files to your device.
- Preserve animation and transparency.
- Create Telegram sticker packs and add to existing ones.
- Select multiple stickers at once and automatically skip duplicates.
- Manage multiple packs.
- Delete, replace and reorder stickers in a full-screen editor.

TT2TG runs directly on your phone. You don’t need a computer or a server of your own.

## Install and get started

Requires Android 10 or later and a public build of TikTok MC with Plugin API 3. The official TikTok app cannot load plugins. The plugin interface is in Russian.

| TikTok MC | TikTok | Download |
| --- | --- | --- |
| 2.0.0 | 48.3.3 | [TT2TG-48.3.3.mtp](https://github.com/speedyticket/tt2tg-plugin/releases/latest/download/TT2TG-48.3.3.mtp) |
| 1.0.6 Beta | 47.9.3 | [TT2TG-47.9.3.mtp](https://github.com/speedyticket/tt2tg-plugin/releases/latest/download/TT2TG-47.9.3.mtp) |

Match the file to your exact TikTok version. Both APKs passed interface checks. The update to 48.3.3 still needs on-device verification.

1. In TikTok MC, go to **Settings and privacy → Mod settings → Plugins → Install plugin**.
2. Select the downloaded `.mtp` file, enable the plugin and restart TikTok. Keep your app data when upgrading.
3. Open **TT2TG** in the plugins menu. If stickers are missing, open your favourites in the emoji panel in Messages, scroll through them and refresh TT2TG. The plugin can only read pages TikTok has loaded.
4. Select stickers in the order you want. Tap the down arrow to save the originals to **Downloads → TT2TG**. This works without Telegram.

## Publish to Telegram

Connect a personal bot using the [BotFather guide](GUIDE.en.md#personal-bot). Tap **Создать набор** (Create pack), enter a title and choose a link prefix. The preview includes the required bot username suffix.

- To add stickers, check the active pack above the grid, select stickers under **Новые** (New) and tap **Добавить** (Add).
- To open the [editor](GUIDE.en.md#pack-editor), tap the pack name above the grid, then the pack with the check mark. Use **В наборе** (In pack) to remove imported stickers directly from the main screen.
- To change the link, go to **Мои наборы → pack menu → Создать копию** (Create copy). The original pack keeps its link.
- Each pack holds up to 120 stickers. Animations longer than three seconds are skipped by default. Choose trimming or faster playback in settings.

If the pack in TT2TG already shows your new stickers, avoid resending them. [Telegram can take up to an hour to refresh a pack](https://bugs.telegram.org/c/39647).

## Security

Use a dedicated bot and keep its token private. The plugin runs inside TikTok MC. Other code in that process can access the token during use, even if you store it with Android Keystore.

[Architecture](docs/ARCHITECTURE.md#english) · [Build instructions](docs/BUILDING.md#english)
