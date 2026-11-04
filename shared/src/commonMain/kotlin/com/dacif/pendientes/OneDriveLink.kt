package com.dacif.pendientes

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Convierte un enlace "compartir" de OneDrive en uno de descarga directa. */
object OneDriveLink {
    /** OneDrive personal, formato nuevo: https://1drv.ms/u/c/<cid>/<token>?e=... */
    private val nuevoCorto = Regex("""^https?://1drv\.ms/[a-z]/c/([0-9a-fA-F]+)/([^?#/]+)""", RegexOption.IGNORE_CASE)

    /** Destino de la redirección del anterior: https://onedrive.live.com/:u:/g/personal/<CID>/<token>?... */
    private val nuevoLargo = Regex(
        """^https?://(?:onedrive\.live\.com|my\.microsoftpersonalcontent\.com)/:[a-z]:/g/personal/([0-9a-fA-F]+)/([^?#/]+)""",
        RegexOption.IGNORE_CASE,
    )

    @OptIn(ExperimentalEncodingApi::class)
    fun toDirectDownload(shared: String): String {
        val url = shared.trim()
        val lower = url.lowercase()

        (nuevoCorto.find(url) ?: nuevoLargo.find(url))?.let { m ->
            // Desde la migración de OneDrive personal a SharePoint, la API "shares" de api.onedrive.com
            // pide autenticación (HTTP 401). Esta ruta descarga el archivo compartido sin iniciar sesión.
            val (cid, token) = m.destructured
            return "https://my.microsoftpersonalcontent.com/personal/${cid.lowercase()}/_layouts/15/download.aspx?share=$token"
        }

        return when {
            // Enlaces ya directos o de la API: no se tocan.
            "download=1" in lower || "/root/content" in lower || "/download.aspx" in lower -> url
            // OneDrive empresarial / SharePoint: basta con pedir la descarga.
            ".sharepoint.com" in lower -> url + (if ('?' in url) "&" else "?") + "download=1"
            // OneDrive personal, formato antiguo (1drv.ms/u/s!...): API de "shares".
            "1drv.ms" in lower || "onedrive.live.com" in lower -> {
                val token = Base64.UrlSafe.encode(url.encodeToByteArray()).trimEnd('=')
                "https://api.onedrive.com/v1.0/shares/u!$token/root/content"
            }
            else -> url
        }
    }
}
