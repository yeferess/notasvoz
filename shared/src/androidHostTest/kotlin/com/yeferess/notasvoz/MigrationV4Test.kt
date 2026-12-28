package com.yeferess.notasvoz

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.yeferess.notasvoz.db.NotasVozDatabase
import com.yeferess.notasvoz.finance.FinanceRepository
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Migración 3 → 4 (T006, SC-004, Principio I). La base versión 3 se arma con el esquema de la
 * feature 1 más `1.sqm` y `2.sqm`.
 */
class MigrationV4Test {
    private fun versionThree(): JdbcSqliteDriver {
        val d = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        d.execute(null, """
            CREATE TABLE capture (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source TEXT NOT NULL CHECK (source IN ('VOICE', 'KEYBOARD')),
                status TEXT NOT NULL CHECK (status IN ('RECORDING', 'PENDING', 'PROCESSED', 'DISCARDED')),
                text TEXT,
                audio_file TEXT,
                audio_duration_ms INTEGER,
                created_at INTEGER NOT NULL,
                status_changed_at INTEGER
            )""".trimIndent(), 0)
        d.execute(null, "CREATE TABLE keyboard_draft (id INTEGER PRIMARY KEY CHECK (id = 1), text TEXT NOT NULL, updated_at INTEGER NOT NULL)", 0)
        d.execute(null, "CREATE TABLE app_setting (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)", 0)
        NotasVozDatabase.Schema.migrate(d, 2, 3)
        // 15-dic-2025 12:00 UTC: la fecha local es 15-dic en cualquier zona de América.
        val t = 1765800000000L
        d.execute(null, "INSERT INTO capture(source, status, text, created_at, legacy) VALUES ('KEYBOARD', 'PROCESSED', 'gasté 20 mil', $t, 0)", 0)
        fun op(type: String, amount: String, account: String, target: String, date: String, state: String) =
            d.execute(null, """INSERT INTO operation(capture_id, position, type, amount, account, target_account, category,
                description, date, confidence, missing, review_state, review_changed_at)
                VALUES (1, 0, '$type', $amount, $account, $target, 'Comida', 'x', $date, 0.9, '', '$state', 1)""", 0)
        op("GASTO", "20000", "'Nequi'", "NULL", "'2025-12-14'", "ACCEPTED")          // 1: movimiento válido
        op("GASTO", "15000", "'Nequi'", "NULL", "NULL", "AUTO_UNREVIEWED")           // 2: sin fecha → fecha de la nota
        op("GASTO", "NULL", "'Nequi'", "NULL", "'2025-12-14'", "AUTO_UNREVIEWED")    // 3: sin monto → revisión
        op("GASTO", "5000", "'Cuenta X'", "NULL", "'2025-12-14'", "ACCEPTED")        // 4: cuenta inexistente → revisión
        op("TRANSFERENCIA", "1000", "'Nequi'", "'Nequi'", "'2025-12-14'", "ACCEPTED") // 5: mismo destino → revisión
        op("NOTA", "NULL", "NULL", "NULL", "NULL", "ACCEPTED")                       // 6: nota, no se toca
        d.execute(null, "INSERT INTO app_setting(key, value) VALUES ('speech_language', 'es-CO')", 0)
        return d
    }

    @Test
    fun keepsNotesAndOperationsAndAddsFinance() {
        val d = versionThree()
        NotasVozDatabase.Schema.migrate(d, 3, 4)
        val db = NotasVozDatabase(d)
        assertEquals(1, db.captureQueries.countAll().executeAsOne())
        assertEquals(6, db.interpretationQueries.selectOperationsForCapture(1).executeAsList().size)
        assertEquals("es-CO", db.settingsQueries.get("speech_language").executeAsOne())
        val acc = FinanceRepository(db).accounts()
        assertEquals(5, acc.size)
        assertTrue(acc.all { it.initialBalance == 0L && !it.archived })
    }

    @Test
    fun fillsMissingDateWithNoteDate() {
        val d = versionThree()
        NotasVozDatabase.Schema.migrate(d, 3, 4)
        val db = NotasVozDatabase(d)
        val ops = db.interpretationQueries.selectOperationsForCapture(1).executeAsList()
        assertEquals("2025-12-15", ops[1].date)
    }

    @Test
    fun invalidRegisteredOperationsGoToReview() {
        val d = versionThree()
        NotasVozDatabase.Schema.migrate(d, 3, 4)
        val ops = NotasVozDatabase(d).interpretationQueries.selectOperationsForCapture(1).executeAsList()
        assertEquals(listOf("ACCEPTED", "AUTO_UNREVIEWED", "PENDING_REVIEW", "PENDING_REVIEW", "PENDING_REVIEW", "ACCEPTED"), ops.map { it.review_state })
        assertEquals("monto", ops[2].missing)
        assertEquals("cuenta", ops[3].missing)
        assertEquals("cuenta_destino", ops[4].missing)
    }

    @Test
    fun viewHasOneMovementPerValidOperation() {
        val d = versionThree()
        NotasVozDatabase.Schema.migrate(d, 3, 4)
        val repo = FinanceRepository(NotasVozDatabase(d))
        val m = repo.movementsUpTo(LocalDate(2025, 12, 31))
        assertEquals(2, m.size)
        assertEquals(-35000, repo.balance(repo.accounts().first { it.name == "Nequi" }.id, LocalDate(2025, 12, 31)))
    }

    @Test
    fun categoriesGetKindAndColor() {
        val d = versionThree()
        NotasVozDatabase.Schema.migrate(d, 3, 4)
        val cats = NotasVozDatabase(d).catalogQueries.selectCategories().executeAsList()
        assertEquals("INGRESO", cats.first { it.name == "Salario" }.kind)
        assertEquals(cats.indices.map { it.toLong() % 12 }, cats.map { it.color })
    }

    @Test
    fun freshInstallMatchesMigratedSchema() {
        val db = NotasVozDatabase(createTestDriver())
        val cats = db.catalogQueries.selectCategories().executeAsList()
        assertEquals("INGRESO", cats.first { it.name == "Salario" }.kind)
        assertEquals(cats.indices.map { it.toLong() }, cats.map { it.color })
        assertEquals(5L, NotasVozDatabase.Schema.version)
    }

    /** v5: sin hora → hora local de la nota, solo si la operación es del mismo día de la nota. */
    @Test
    fun operationsWithoutTimeGetNoteTime() {
        val d = versionThree()
        d.execute(null, """INSERT INTO operation(capture_id, position, type, amount, account, category, description, date,
            confidence, missing, review_state, review_changed_at)
            VALUES (1, 1, 'RECORDATORIO', NULL, NULL, NULL, 'x', NULL, 0.9, '', 'ACCEPTED', 1)""", 0)
        NotasVozDatabase.Schema.migrate(d, 3, NotasVozDatabase.Schema.version)
        val local = java.time.Instant.ofEpochMilli(1765800000000L).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
        val expected = "%02d:%02d".format(local.hour, local.minute)
        val ops = NotasVozDatabase(d).interpretationQueries.selectOperationsForCapture(1).executeAsList().associateBy { it.id }
        assertEquals(null, ops.getValue(1).time)      // otro día: no se inventa la hora
        assertEquals(expected, ops.getValue(2).time)  // mismo día de la nota
        assertEquals(expected, ops.getValue(6).time)  // nota
        assertEquals(null, ops.getValue(7).time)      // recordatorio: sin tocar
    }
}
