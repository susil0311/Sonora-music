package moe.susil.sonora.data.listentogether

import android.net.Uri

/** QR payload contains a public code/address only. Pairing still requires SAS approval. */
internal object NearbyInvite {
    fun url(code: String, address: String): String = Uri.Builder()
        .scheme("sonora").authority("nearby").appendPath(code).appendQueryParameter("address", address).build().toString()

    fun parse(value: String): NearbyEndpoint? {
        if (value.length > 256) return null
        return runCatching {
            val uri = Uri.parse(value.trim())
            if (uri.scheme != "sonora" || uri.host != "nearby" || uri.pathSegments.size != 1) return@runCatching null
            manualNearbyEndpoint(uri.pathSegments.single(), uri.getQueryParameter("address").orEmpty())
        }.getOrNull()
    }
}
