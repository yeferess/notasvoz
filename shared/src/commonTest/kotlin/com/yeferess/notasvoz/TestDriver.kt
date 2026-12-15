package com.yeferess.notasvoz

import app.cash.sqldelight.db.SqlDriver
import com.yeferess.notasvoz.db.NotasVozDatabase

/** Driver SQLite en memoria con el esquema ya creado. */
expect fun createTestDriver(): SqlDriver

fun createTestDatabase(driver: SqlDriver = createTestDriver()): NotasVozDatabase =
    NotasVozDatabase(driver)
