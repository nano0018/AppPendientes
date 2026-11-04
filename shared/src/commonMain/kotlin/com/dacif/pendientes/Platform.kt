package com.dacif.pendientes

/** Descarga un recurso de texto (sigue redirecciones). Lanza excepción si falla. */
expect fun httpGetText(url: String): String

/** Descifra un sobre [Envelope] con la clave privada PKCS#8 en PEM. Lanza excepción si no es válido. */
expect fun decryptEnvelope(envelopeJson: String, privateKeyPem: String): String

/** true si el PEM es una clave privada RSA PKCS#8 utilizable. */
expect fun isValidPrivateKey(privateKeyPem: String): Boolean

expect fun readFileOrNull(path: String): String?

/**
 * Escribe en un temporal y lo renombra, para no dejar el archivo a medias.
 * [text] se evalúa dentro del bloqueo, así la última escritura siempre lleva el estado más reciente.
 */
expect fun writeFileAtomic(path: String, text: () -> String)
