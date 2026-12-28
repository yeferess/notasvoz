package com.yeferess.notasvoz

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.yeferess.notasvoz.capture.CaptureRepository
import com.yeferess.notasvoz.catalog.CatalogRepository
import com.yeferess.notasvoz.db.NotasVozDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Migración 2 → 3 (T011, FR-022, FR-026, Principio I). La base versión 2 se arma con el esquema
 * original de la feature 1 más `1.sqm`.
 */
class MigrationV3Test {
    private fun versionTwo(): JdbcSqliteDriver {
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
        d.execute(null, "CREATE INDEX capture_status_created ON capture(status, created_at DESC)", 0)
        d.execute(null, "CREATE TABLE keyboard_draft (id INTEGER PRIMARY KEY CHECK (id = 1), text TEXT NOT NULL, updated_at INTEGER NOT NULL)", 0)
        d.execute(null, "CREATE TABLE app_setting (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)", 0)
        d.execute(null, "INSERT INTO capture(source, status, text, created_at) VALUES ('KEYBOARD', 'PENDING', 'gasté 20 mil en almuerzo', 1000)", 0)
        d.execute(null, "INSERT INTO capture(source, status, text, audio_file, created_at) VALUES ('VOICE', 'PENDING', NULL, 'a.wav', 2000)", 0)
        d.execute(null, "INSERT INTO capture(source, status, text, created_at, status_changed_at) VALUES ('KEYBOARD', 'PROCESSED', 'vieja', 500, 600)", 0)
        d.execute(null, "INSERT INTO app_setting(key, value) VALUES ('speech_language', 'es-CO')", 0)
        return d
    }

    @Test
    fun migratesWithoutLosingNotesAndMarksThemLegacy() {
        val d = versionTwo()
        NotasVozDatabase.Schema.migrate(d, 2, 3)
        val db = NotasVozDatabase(d)
        val repo = CaptureRepository(db)

        val all = db.captureQueries.countAll().executeAsOne()
        assertEquals(3, all)
        assertEquals(2, repo.inbox().size)
        assertTrue(repo.inbox().all { it.legacy })
        assertEquals("gasté 20 mil en almuerzo", repo.inbox().first { it.source.name == "KEYBOARD" }.text)
        assertEquals("es-CO", db.settingsQueries.get("speech_language").executeAsOne())
    }

    @Test
    fun seedsInitialAccountsAndCategories() {
        val d = versionTwo()
        // Hasta la versión actual: las consultas generadas leen las columnas de la feature 3.
        NotasVozDatabase.Schema.migrate(d, 2, NotasVozDatabase.Schema.version)
        val catalog = CatalogRepository(NotasVozDatabase(d))
        assertEquals(listOf("Nequi", "Bancolombia", "Davivienda", "Daviplata", "Efectivo"), catalog.accounts())
        assertEquals(
            listOf("Comida", "Mercado", "Transporte", "Servicios", "Arriendo", "Salud", "Ropa", "Entretenimiento", "Mascotas", "Universidad", "Salario"),
            catalog.categories(),
        )
    }

    @Test
    fun freshInstallHasSameCatalogAndNoLegacy() {
        val d = createTestDriver()
        val db = NotasVozDatabase(d)
        assertEquals(5, CatalogRepository(db).accounts().size)
        assertEquals(11, CatalogRepository(db).categories().size)
        assertEquals(5L, NotasVozDatabase.Schema.version)
    }
}
