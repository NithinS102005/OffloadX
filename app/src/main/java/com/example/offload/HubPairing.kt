package com.example.offload

import android.content.Context
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL

internal fun saveHubPairing(context: Context, contents: String): String? {
    val qr = Uri.parse(contents)
    if (qr.scheme != "offloadx" || qr.host != "pair") return null
    val address = qr.getQueryParameter("address") ?: return null
    val token = qr.getQueryParameter("token") ?: return null
    if (!token.matches(Regex("[A-Za-z0-9_-]{43}")) ||
        !address.matches(Regex("""(?:[0-9]{1,3}\.){3}[0-9]{1,3}:[0-9]{1,5}"""))
    ) return null
    val url = URL("http://$address")
    if (url.port !in 1..65535 || url.host.split('.').any { it.toInt() !in 0..255 }) return null
    context.getSharedPreferences("OffloadXPrefs", Context.MODE_PRIVATE).edit()
        .putString("hub_ip", address)
        .putString("paired_hub", "http://$address")
        .putString("hub_token", token)
        .apply()
    return address
}

internal fun hubToken(context: Context, destination: String): String? {
    val url = runCatching { URL(destination) }.getOrNull() ?: return null
    val prefs = context.getSharedPreferences("OffloadXPrefs", Context.MODE_PRIVATE)
    return prefs.getString("hub_token", null)?.takeIf {
        url.userInfo == null && "${url.protocol}://${url.host}:${url.port}" == prefs.getString("paired_hub", null)
    }
}

internal fun authorizeHubConnection(context: Context, connection: HttpURLConnection) {
    connection.instanceFollowRedirects = false
    hubToken(context, connection.url.toString())?.let {
        connection.setRequestProperty("Authorization", "Bearer $it")
    }
}
