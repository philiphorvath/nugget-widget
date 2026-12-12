# 💡 Nugget Widget

Android home-screen widget that adds a nugget to the 💡 Nuggets database in Notion.

- Tap **💡 Nugget**: a small dialog opens with the keyboard up. Type, optionally pick themes, Save.
- Tap the **mic**: dictate straight into the dialog.
- **Share** text from any app → *Nugget*: the shared text lands in the dialog.

What gets written:

| Notion property | Value |
|---|---|
| Nugget (title) | First line of your text (cut at 200 characters) |
| Raw Text | Full text, when it is longer than the title |
| Theme | Themes you picked (options are read live from the database) |
| Status | Raw |

Unsaved text is kept as a draft if you close the dialog by accident.

## Install

1. On your phone, open the **Releases** page of this repo and download `NuggetWidget.apk` from the latest release.
2. Open it and allow "install unknown apps" for your browser when Android asks.
3. For automatic updates, add this repo URL to [Obtainium](https://github.com/ImranR98/Obtainium).

Every push to `main` builds a new APK and publishes it as a release.

## Setup (once)

1. Go to <https://www.notion.so/profile/integrations> → **New integration** (internal), workspace = yours. Copy the secret (`ntn_…`).
2. In Notion, open 💡 Nuggets → `•••` → **Connections** → add that integration.
3. Open the **Nugget** app, paste the secret, keep the prefilled database ID, tap **Save & test**.
4. Long-press the home screen → **Widgets** → **Nugget**.

The secret is stored only on the phone, in the app's private storage.

## Notes

- `app/signing.keystore` is created by the first CI run and committed on purpose so every CI build carries the same signature and installs as an update. It protects no data. Don't reuse it for anything else.
- No third-party dependencies: plain Android framework + Notion REST API (`Notion-Version: 2022-06-28`).
