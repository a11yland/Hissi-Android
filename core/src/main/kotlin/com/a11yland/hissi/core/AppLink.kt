package com.a11yland.hissi.core

import java.net.URI

// The one public link into the app: https://hissi.app/app, the address on
// printed QR codes. It opens the station search — the counterpart of
// AppDeepLink.search on iOS. The manifest's intent filter names the same
// address; this check stands on its own because the activity is exported and
// any app can start it with any data.
object AppLink {
    fun opensSearch(url: String?): Boolean {
        val uri = url?.let { runCatching { URI(it) }.getOrNull() } ?: return false
        // Parameters (campaign tags) don't matter.
        return uri.scheme == "https" && uri.host.equals("hissi.app", ignoreCase = true) && uri.path?.removeSuffix("/") == "/app"
    }
}
