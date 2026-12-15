package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.db.NotasVozDatabase
import kotlin.time.Instant

/** Borrador del campo de teclado: sobrevive al cierre de la app (FR-028, research R13). */
class DraftRepository(private val db: NotasVozDatabase) {
    private val q get() = db.keyboardDraftQueries

    fun load(): String = q.select().executeAsOneOrNull().orEmpty()

    fun save(text: String, at: Instant) = q.upsert(text, at.toEpochMilliseconds())

    fun clear(at: Instant) = q.clear(at.toEpochMilliseconds())
}
