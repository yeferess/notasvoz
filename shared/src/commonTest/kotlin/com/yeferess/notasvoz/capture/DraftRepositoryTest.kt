package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.createTestDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class DraftRepositoryTest {
    private val at = Instant.fromEpochMilliseconds(1_000)

    @Test
    fun sin_borrador_devuelve_vacio() {
        assertEquals("", DraftRepository(createTestDatabase()).load())
    }

    @Test
    fun guardar_y_leer_el_borrador() {
        val drafts = DraftRepository(createTestDatabase())
        drafts.save("compré pan", at)
        assertEquals("compré pan", drafts.load())
        drafts.save("compré pan y leche", at)
        assertEquals("compré pan y leche", drafts.load())
    }

    @Test
    fun la_tabla_nunca_tiene_mas_de_una_fila() {
        val db = createTestDatabase()
        val drafts = DraftRepository(db)
        repeat(5) { drafts.save("v$it", at) }
        drafts.clear(at)
        drafts.save("final", at)
        assertEquals(1L, db.keyboardDraftQueries.count().executeAsOne())
        assertEquals("final", drafts.load())
    }
}
