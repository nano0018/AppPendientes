package com.dacif.pendientes

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LogicTest {
    private val hoy = LocalDate(2026, 11, 4)
    private fun p(id: String, due: String? = null, pri: String = "media", status: String = STATUS_PENDIENTE, remindAt: String? = null) =
        Pendiente(id = id, categoria = "Lote 13", title = id, due = due, priority = pri, status = status, remindAt = remindAt)

    @Test fun atencionOrdenaYFiltra() {
        val items = listOf(
            p("lejano", "2026-12-30"),
            p("vencido", "2026-11-01"),
            p("hoy", "2026-11-04"),
            p("semana", "2026-11-09"),
            p("alta-sin-fecha", pri = "alta"),
            p("hecho-vencido", "2026-10-01", status = STATUS_HECHO),
        )
        val a = atencionHoy(items, hoy)
        assertEquals(listOf("vencido", "hoy", "semana", "alta-sin-fecha"), a.map { it.pendiente.id })
        assertEquals("Venció hace 3 días", a[0].etiqueta)
        assertEquals(Nivel.CRITICO, a[1].nivel)
        assertEquals("Vence en 5 días (09/11/2026)", a[2].etiqueta)
    }

    @Test fun ordenCategoria() {
        val r = ordenarCategoria(listOf(p("b", pri = "baja"), p("h", pri = "alta", status = STATUS_HECHO), p("a2", "2026-11-20", "alta"), p("a1", "2026-11-10", "alta")), hoy)
        assertEquals(listOf("a1", "a2", "b", "h"), r.map { it.id })
    }

    @Test fun recordatoriosPorDefecto() {
        val tz = TimeZone.of("America/Bogota")
        val now = Instant.parse("2026-11-04T12:00:00Z")
        val t = reminderTimes(p("x", "2026-11-10"), 8, now, tz)
        assertEquals(listOf(Instant.parse("2026-11-09T13:00:00Z"), Instant.parse("2026-11-10T13:00:00Z")), t)
    }

    @Test fun recordatorioExplicitoYPasados() {
        val tz = TimeZone.of("America/Bogota")
        val now = Instant.parse("2026-11-04T12:00:00Z")
        assertEquals(listOf(Instant.parse("2026-11-05T14:30:00Z")), reminderTimes(p("x", "2026-11-10", remindAt = "2026-11-05T09:30:00-05:00"), 8, now, tz))
        assertEquals(listOf(Instant.parse("2026-11-05T14:30:00Z")), reminderTimes(p("x", remindAt = "2026-11-05T09:30"), 8, now, tz))
        assertTrue(reminderTimes(p("x", "2026-11-01"), 8, now, tz).isEmpty())
        assertTrue(reminderTimes(p("x", "2026-11-10", status = STATUS_HECHO), 8, now, tz).isEmpty())
        // Vence mañana: solo queda el aviso del día del vencimiento si el de hoy a las 8 ya pasó.
        val nueveAm = Instant.parse("2026-11-04T14:00:00Z") // 09:00 en Bogotá
        assertEquals(listOf(Instant.parse("2026-11-05T13:00:00Z")), reminderTimes(p("x", "2026-11-05"), 8, nueveAm, tz))
    }

    @Test fun resumenDiario() {
        val r = resumenDelDia(
            listOf(p("v1", "2026-11-01"), p("v2", "2026-11-03"), p("hoy", "2026-11-04"), p("sem", "2026-11-08"),
                p("lejos", "2026-12-20"), p("hecho", "2026-11-04", status = STATUS_HECHO)),
            hoy,
        )!!
        assertEquals("Pendientes de hoy (5 abiertos)", r.titulo)
        assertEquals("2 vencidos · 1 para hoy · 1 esta semana", r.texto)
        assertEquals("Venció hace 3 días: v1", r.lineas.first())
        assertEquals(4, r.lineas.size)
        assertEquals(null, resumenDelDia(listOf(p("lejos", "2026-12-20")), hoy))
        assertEquals("1 de prioridad alta", resumenDelDia(listOf(p("a", pri = "alta")), hoy)!!.texto)
    }

    @Test fun horaDelResumen() {
        val tz = TimeZone.of("America/Bogota")
        // 07:00 en Bogotá → hoy a las 08:00; 09:00 → mañana a las 08:00.
        assertEquals(Instant.parse("2026-11-04T13:00:00Z"), proximoResumen(Instant.parse("2026-11-04T12:00:00Z"), 8, tz))
        assertEquals(Instant.parse("2026-11-05T13:00:00Z"), proximoResumen(Instant.parse("2026-11-04T14:00:00Z"), 8, tz))
    }

    @Test fun enlacesOneDrive() {
        assertEquals(
            "https://contoso.sharepoint.com/:u:/g/personal/x/EAbc?e=123&download=1",
            OneDriveLink.toDirectDownload("https://contoso.sharepoint.com/:u:/g/personal/x/EAbc?e=123"),
        )
        // Ejemplo de la documentación de Microsoft Graph ("Encoding sharing URLs").
        assertEquals(
            "https://api.onedrive.com/v1.0/shares/u!aHR0cHM6Ly9vbmVkcml2ZS5saXZlLmNvbS9yZWRpcj9yZXNpZD0xMjMxMjQ0MTkzOTEyITEyJmF1dGhLZXk9MTIwMTkxOSExMjkyMSEx/root/content",
            OneDriveLink.toDirectDownload("https://onedrive.live.com/redir?resid=1231244193912!12&authKey=1201919!12921!1"),
        )
        // OneDrive personal, formato nuevo (corto y tras la redirección).
        val esperado = "https://my.microsoftpersonalcontent.com/personal/ed4877b92b4032d6/_layouts/15/download.aspx?share=IQCiaG8k9Ql7RaJs7SbD_trOAfQ-3FST5IKSMwNAahbDN70"
        assertEquals(esperado, OneDriveLink.toDirectDownload("https://1drv.ms/u/c/ed4877b92b4032d6/IQCiaG8k9Ql7RaJs7SbD_trOAfQ-3FST5IKSMwNAahbDN70?e=SIAxVY"))
        assertEquals(esperado, OneDriveLink.toDirectDownload("https://onedrive.live.com/:u:/g/personal/ED4877B92B4032D6/IQCiaG8k9Ql7RaJs7SbD_trOAfQ-3FST5IKSMwNAahbDN70?resid=X&e=SIAxVY"))
        assertEquals("https://x.org/a.json", OneDriveLink.toDirectDownload(" https://x.org/a.json "))
        val ya = "https://contoso.sharepoint.com/a?download=1"
        assertEquals(ya, OneDriveLink.toDirectDownload(ya))
    }

    @Test fun parseaArchivoYLista() {
        val completo = """{"version":1,"generadoEn":"2026-11-04T08:00:00-05:00","extra":true,
            "pendientes":[{"id":"a","title":"A","categoria":"Lote 12","due":null,"priority":null}]}"""
        val f = parseExport(completo)
        assertEquals("a", f.pendientes.single().id)
        assertEquals("media", f.pendientes.single().priority)
        assertEquals(1, parseExport("""[{"id":"b","title":"B"}]""").pendientes.size)
    }
}
