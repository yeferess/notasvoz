package com.yeferess.notasvoz.platform

import app.cash.sqldelight.db.SqlDriver

/** Crea el driver SQLite de cada plataforma para `NotasVozDatabase`. */
expect class DatabaseDriverFactory {
    fun create(): SqlDriver
}

internal const val DATABASE_NAME = "notasvoz.db"
