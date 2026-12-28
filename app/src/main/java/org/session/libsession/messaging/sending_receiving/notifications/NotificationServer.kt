package org.session.libsession.messaging.sending_receiving.notifications

enum class NotificationServer(val url: String, val publicKey: String) {
    // Grouplair: our own push server (spns + firebase notifier) on push.grouplair.com, onionreq X25519 key
    LATEST("https://push.grouplair.com", "027db021145b3ee30debe64e308e6e55fd22468ece79eef451f4ce771fe22565"),
    LEGACY("https://live.apns.getsession.org", "642a6585919742e5a2d4dc51244964fbcd8bcab2b75612407de58b810740d049")
}
