package com.example.offload.data.remote

import android.content.Context
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL

internal fun saveHubPairing(context: Context, contents: String): String? {
    val qr = Uri.parse(contents)
    if (qr.scheme != "offloadx" || qr.host != "pair") return null
    val address = qr.getQueryParameter("address") ?: return null
    val token = qr.getQueryParameter("token") ?: return null
    if (!token.matches(Regex("[A-Za-z0-9_-]{43}"))) return null
    val origin = pairedOrigin(normalizeHubAddress(address)) ?: return null
    context.getSharedPreferences("OffloadXPrefs", Context.MODE_PRIVATE).edit()
        .putString("hub_ip", origin)
        .putString("paired_hub", origin)
        .putString("hub_token", token)
        .apply()
    return origin
}

internal fun pairedOrigin(destination: String): String? {
    val url = runCatching { URL(destination) }.getOrNull() ?: return null
    val host = url.host.lowercase()
    if (url.userInfo != null || host.isEmpty() || url.port == 0 || url.port > 65535) return null
    val localIp = host.matches(Regex("""(?:[0-9]{1,3}\.){3}[0-9]{1,3}""")) &&
        host.split('.').all { it.toInt() in 0..255 }
    if (url.protocol != "https" && !(url.protocol == "http" && localIp)) return null
    val port = if (url.port == -1 || url.port == url.defaultPort) "" else ":${url.port}"
    return "${url.protocol}://$host$port"
}

internal fun hubToken(context: Context, destination: String): String? {
    val origin = pairedOrigin(destination) ?: return null
    val prefs = context.getSharedPreferences("OffloadXPrefs", Context.MODE_PRIVATE)
    return prefs.getString("hub_token", null)?.takeIf {
        origin == prefs.getString("paired_hub", null)
    }
}

internal fun authorizeHubConnection(context: Context, connection: HttpURLConnection) {
    connection.instanceFollowRedirects = false
    hubToken(context, connection.url.toString())?.let {
        connection.setRequestProperty("Authorization", "Bearer $it")
    }
}
