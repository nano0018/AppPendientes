package com.dacif.pendientes

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Interoperabilidad con scripts/Protect-Pendientes.ps1 (.NET): test-pendientes.enc.json se generó con
 * ese script y la clave test-publica.pem (claves SOLO de prueba, versionadas a propósito).
 */
class CryptoInteropTest {
    private fun res(name: String) = javaClass.classLoader.getResource(name)!!.readText()
    private val pem = res("test-privada.pem")
    private val sobre = res("test-pendientes.enc.json")

    @Test fun descifraLoGeneradoPorPowerShell() {
        val plano = decryptEnvelope(sobre, pem)
        assertEquals(Json.parseToJsonElement(res("test-pendientes.json")), Json.parseToJsonElement(plano) as JsonElement)
        assertEquals(4, parseExport(plano).pendientes.size)
    }

    @Test fun sobreAlteradoFalla() {
        val env = AppJson.decodeFromString(Envelope.serializer(), sobre)
        val bytes = java.util.Base64.getDecoder().decode(env.ct)
        bytes[5] = (bytes[5].toInt() xor 1).toByte()
        val alterado = AppJson.encodeToString(Envelope.serializer(), env.copy(ct = java.util.Base64.getEncoder().encodeToString(bytes)))
        assertFailsWith<Exception> { decryptEnvelope(alterado, pem) }
    }

    @Test fun validaClaves() {
        assertTrue(isValidPrivateKey(pem))
        assertFalse(isValidPrivateKey(res("test-publica.pem")))
        assertFalse(isValidPrivateKey("basura"))
    }

    @Test fun controladorImportaSobreYExigeCifradoEnSync() {
        val dir = Files.createTempDirectory("pend").toFile()
        val programados = mutableMapOf<String, Int>()
        val scheduler = object : ReminderScheduler {
            override fun schedule(id: String, title: String, body: String, times: List<kotlinx.datetime.Instant>) { programados[id] = times.size }
            override fun cancel(id: String) { programados.remove(id) }
            override fun notifyNow(title: String, body: String) = true
        }
        var guardada: String? = null
        val secrets = object : SecretStore {
            override fun save(privateKeyPem: String) { guardada = privateKeyPem }
            override fun load() = guardada
            override fun clear() { guardada = null }
        }
        val c = PendientesController(PendientesStore(File(dir, "estado.json").path), scheduler, secrets)

        assertFalse(c.importarTexto(sobre).ok) // sin clave
        assertTrue(c.guardarClave(pem).ok)
        val r = c.importarTexto(sobre)
        assertTrue(r.ok, r.mensaje)
        assertEquals(4, c.estado.value.pendientes.size)

        // Persistencia: un store nuevo lee lo mismo del disco.
        assertEquals(4, PendientesStore(File(dir, "estado.json").path).state.value.pendientes.size)

        // Marcar hecho y reimportar no lo desmarca ni duplica.
        c.alternar("lote12-informe-mensual-octubre")
        assertTrue(c.importarTexto(sobre).ok)
        assertEquals(4, c.estado.value.pendientes.size)
        assertTrue(c.estado.value.pendientes.first { it.id == "lote12-informe-mensual-octubre" }.hecho)
        dir.deleteRecursively()
    }

    private fun File(dir: java.io.File, name: String) = java.io.File(dir, name)
}
