# Grouplair for Android

An alternative Android app for [Session](https://getsession.org), with a searchable group list and a built-in moderation bot. Grouplair stays on the Session network, so you can chat with everyone on Session.

[Get it on Google Play](https://play.google.com/store/apps/details?id=com.grouplair.android) · [Website](https://grouplair.com) · [Changelog](https://grouplair.com/changelog)

Grouplair is an independent fork of [Session for Android](https://github.com/session-foundation/session-android) 1.33.9. It is not affiliated with or endorsed by the Session Technology Foundation.

## What it adds

- **Group list**: search for groups and join from inside the app
- **Moderation bot**: set your own rules and let the bot apply them in your group
- **Multiple accounts**: up to 5 in one app
- **Large videos**: compressed on your device so they fit
- **Automatic media downloads**

## How it works

Messages travel over the Session network, using Session's encryption and onion routing. The group list, the bot and push notifications run on Grouplair's own servers. The server code is not part of this repository.

The bot is optional. In groups that use it, the bot is a member and reads messages to moderate them. It does not keep messages or media, except the quoted text of a report until that report has been handled.

## Build

You need JDK 21 and the Android SDK.

```
./gradlew :app:assembleWebsiteDebug
```

The `play` flavor needs your own Firebase project (`app/google-services.json`). That file and the release signing keys are not included. See [GROUPLAIR-SOURCE.md](GROUPLAIR-SOURCE.md) for details and [ARCHITECTURE.md](ARCHITECTURE.md) for how the code is organized.

`RELEASE.md`, `FDROID_RELEASE.md` and most of `scripts/` come from Session and describe its release process.

## About this repository

Each commit is a snapshot of the source of a released version. For the history before the fork, see the [Session repository](https://github.com/session-foundation/session-android).

Found a bug or have an idea? Open an issue.

## License

Copyright 2011 Whisper Systems

Copyright 2013-2017 Open Whisper Systems

Copyright 2019-2024 The Oxen Project

Copyright 2024-2025 Session Technology Foundation

Changes since the fork: Copyright 2026 Grouplair

Licensed under the [GPLv3](LICENSE). The license covers the code only: the name Grouplair and the Grouplair logo may not be used by others. If you publish your own version, use a different name and logo.

This project uses [Lucide Icon Font](https://lucide.dev/), which is licensed under the [ISC License](third_party_licenses/LucideLicense.txt).
