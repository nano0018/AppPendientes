package com.dacif.pendientes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MergerTest {
    private fun dto(id: String, title: String = "T $id", status: String = "pendiente", due: String? = null) =
        PendienteDto(id = id, categoria = "Lote 13", title = title, status = status, due = due)

    @Test fun agregaNuevos() {
        val r = Merger.merge(emptyList(), listOf(dto("a"), dto("b")))
        assertEquals(listOf("a", "b"), r.map { it.id })
        assertTrue(r.all { it.status == STATUS_PENDIENTE && it.remoteStatus == STATUS_PENDIENTE })
    }

    @Test fun reimportarNoDuplica() {
        val primera = Merger.merge(emptyList(), listOf(dto("a")))
        val segunda = Merger.merge(primera, listOf(dto("a"), dto("a")))
        assertEquals(1, segunda.size)
    }

    @Test fun actualizaCamposRemotos() {
        val local = Merger.merge(emptyList(), listOf(dto("a", title = "Viejo", due = "2026-11-10")))
        val r = Merger.merge(local, listOf(dto("a", title = "Nuevo", due = "2026-11-20")))
        assertEquals("Nuevo", r.single().title)
        assertEquals("2026-11-20", r.single().due)
    }

    @Test fun hechoLocalSeConservaSiRemotoNoCambia() {
        val local = Merger.merge(emptyList(), listOf(dto("a"))).map { it.copy(status = STATUS_HECHO) }
        val r = Merger.merge(local, listOf(dto("a", status = "pendiente")))
        assertEquals(STATUS_HECHO, r.single().status)
    }

    @Test fun remotoQueCambiaDeEstadoGana() {
        // Marcado hecho en el JSON → se cierra aunque localmente siga pendiente.
        val local = Merger.merge(emptyList(), listOf(dto("a")))
        val r = Merger.merge(local, listOf(dto("a", status = "hecho")))
        assertEquals(STATUS_HECHO, r.single().status)
        // Y si luego Claude lo reabre, se reabre.
        val r2 = Merger.merge(r, listOf(dto("a", status = "pendiente")))
        assertEquals(STATUS_PENDIENTE, r2.single().status)
    }

    @Test fun conservaLocalesAusentesYManuales() {
        val manual = Pendiente(id = "manual-1", categoria = "Lote 12", title = "Mío", manual = true)
        val local = Merger.merge(listOf(manual), listOf(dto("a")))
        val r = Merger.merge(local, listOf(dto("b"), PendienteDto(id = "manual-1", title = "Pisado")))
        assertEquals(setOf("manual-1", "a", "b"), r.map { it.id }.toSet())
        assertEquals("Mío", r.first { it.id == "manual-1" }.title)
    }

    @Test fun normalizaValores() {
        val r = Merger.merge(emptyList(), listOf(PendienteDto(id = "x", title = "X", priority = "ALTA", status = "Done", categoria = "")))
        assertEquals("alta", r.single().priority)
        assertEquals(STATUS_HECHO, r.single().status)
        assertEquals("Otros FENOGE", r.single().categoria)
    }
}
