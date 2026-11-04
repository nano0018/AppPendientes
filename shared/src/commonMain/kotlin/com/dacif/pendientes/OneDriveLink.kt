package com.dacif.pendientes

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Convierte un enlace "compartir" de OneDrive en uno de descarga directa. */
object OneDriveLink {
    @OptIn(ExperimentalEncodingApi::class)
    fun toDirectDownload(shared: String): String {
        val url = shared.trim()
        val lower = url.lowercase()
        return when {
            // Enlaces ya directos o de la API: no se tocan.
            "download=1" in lower || "/root/content" in lower || "/download.aspx" in lower -> url
            // OneDrive empresarial / SharePoint: basta con pedir la descarga.
            ".sharepoint.com" in lower -> url + (if ('?' in url) "&" else "?") + "download=1"
            // OneDrive personal (1drv.ms / onedrive.live.com): API de "shares" con el enlace codificado.
            "1drv.ms" in lower || "onedrive.live.com" in lower -> {
                val token = Base64.UrlSafe.encode(url.encodeToByteArray()).trimEnd('=')
                "https://api.onedrive.com/v1.0/shares/u!$token/root/content"
            }
            else -> url
        }
    }
}
