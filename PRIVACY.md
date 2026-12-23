# ReedFlow Privacy Policy

*Last updated: December 23, 2026*

ReedFlow (`app.huashan.reedflow`) is an independent, open-source Android RSS reader built with privacy as a core principle.

## 1. Data Collection

**ReedFlow does not collect, sell, or share any personal data.**

- There is **no analytics**, **no telemetry**, **no advertising**, and **no third-party tracking SDK** inside ReedFlow.
- All your subscriptions, articles, read states, bookmarks, and preferences are stored locally in an SQLite database on your device.

## 2. Account Credentials & Third-Party Services

If you choose to connect an external sync or read-later service (such as Miniflux, Feedbin, Inoreader, Readwise Reader, Instapaper, Raindrop.io, Wallabag, or a custom webhook):

- Your credentials and API tokens are encrypted using **Android Keystore** and stored strictly on your device.
- Network requests are sent **directly** from your device to the third-party service you configure. ReedFlow has no backend server of its own and never proxies or logs your credentials or reading history.
- Use of any third-party service is governed by that service's own privacy policy.

## 3. Crash Reports

If ReedFlow crashes, diagnostic stack traces are saved **only locally on your device**. Nothing is uploaded automatically. You may optionally view, copy, and share a crash report yourself when filing a bug report.

## 4. Downloadable Fonts

When you choose to download optional reading fonts inside the app, ReedFlow fetches the font file directly from its published open-source host (such as GitHub Releases or Google Fonts) and verifies its SHA-256 checksum locally.

## 5. Children's Privacy

ReedFlow is not directed to children under 13 and does not knowingly collect personal information from anyone.

## 6. Contact

If you have any questions about this Privacy Policy, please contact:

- Email: `geekhuashan@gmail.com`
- Source code: https://github.com/geekhuashan/reedflow
