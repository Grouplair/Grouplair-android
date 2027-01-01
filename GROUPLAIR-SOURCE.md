# Grouplair for Android — source code

Grouplair is a fork of Session for Android 1.33.9 (GPLv3, see LICENSE) and stays on the Session network.
This archive is the complete source of Grouplair 1.33.9 (version code 500). The list of changes is at
https://grouplair.com/changelog.

Not included (private to the publisher, needed only for official builds):
- `app/google-services.json` (Firebase project for push notifications in the `play` flavor). Build the
  `website` flavor without it, or add your own Firebase project.
- Release signing keys and passwords (pass your own with `-PSESSION_STORE_FILE=...` etc., see RELEASE.md).

Build: JDK 21, Android SDK, then `./gradlew :app:assembleWebsiteDebug`.

`artwork/status-emoji/` holds the drawings that `app/src/main/res/raw/status_*.webp` were rendered from.
Addresses of public services (grouplair.com, the push server) are part of the program and therefore included; they give no access to anything.

The name Grouplair and the Grouplair logo may not be used by others. The license covers the code only.
If you publish your own version, use a different name and logo.
