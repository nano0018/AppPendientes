package com.dacif.pendientes

import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.interfaces.RSAPrivateKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

actual fun httpGetText(url: String): String {
    var current = url
    repeat(6) {
        val conn = (URI(current).toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Pendientes/1.0")
            setRequestProperty("Accept", "application/json, */*")
        }
        try {
            when (val code = conn.responseCode) {
                in 200..299 -> return conn.inputStream.use { it.readBytes().decodeToString() }
                in 300..399 -> {
                    val loc = conn.getHeaderField("Location") ?: error("Redirección sin destino (HTTP $code)")
                    current = URI(current).resolve(loc).toString()
                }
                else -> error("HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }
    error("Demasiadas redirecciones")
}

private fun pemToPrivateKey(pem: String): PrivateKey {
    require("BEGIN RSA PRIVATE KEY" !in pem) { "Clave en formato PKCS#1; se requiere PKCS#8 (BEGIN PRIVATE KEY)" }
    val body = pem.lineSequence()
        .filterNot { it.startsWith("-----") }
        .joinToString("") { it.trim() }
    return KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(body)))
}

/** RSA-OAEP con SHA-256 tanto en el hash como en MGF1, igual que RSAEncryptionPadding.OaepSHA256 de .NET. */
private val OAEP_SHA256 = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT)

actual fun decryptEnvelope(envelopeJson: String, privateKeyPem: String): String {
    val env = AppJson.decodeFromString(Envelope.serializer(), envelopeJson)
    require(env.v == 1 && env.alg == ENVELOPE_ALG) { "Sobre no soportado: v=${env.v} alg=${env.alg}" }
    val b64 = Base64.getDecoder()

    val rsa = Cipher.getInstance("RSA/ECB/OAEPPadding")
    rsa.init(Cipher.DECRYPT_MODE, pemToPrivateKey(privateKeyPem), OAEP_SHA256)
    val aesKey = rsa.doFinal(b64.decode(env.ek))
    require(aesKey.size == 32) { "Clave AES de tamaño inesperado" }

    // ct = texto cifrado || tag de 16 bytes, que es lo que espera AES/GCM/NoPadding.
    val gcm = Cipher.getInstance("AES/GCM/NoPadding")
    gcm.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, b64.decode(env.iv)))
    return gcm.doFinal(b64.decode(env.ct)).decodeToString()
}

actual fun isValidPrivateKey(privateKeyPem: String): Boolean =
    runCatching { (pemToPrivateKey(privateKeyPem) as RSAPrivateKey).modulus.bitLength() >= 2048 }.getOrDefault(false)

actual fun readFileOrNull(path: String): String? =
    File(path).takeIf { it.isFile }?.readText(Charsets.UTF_8)

private val writeLock = Any()

actual fun writeFileAtomic(path: String, text: () -> String) {
    synchronized(writeLock) {
        val target = File(path)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text(), Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            // En Windows renameTo falla si el destino existe.
            target.delete()
            check(tmp.renameTo(target)) { "No se pudo guardar $path" }
        }
    }
}
