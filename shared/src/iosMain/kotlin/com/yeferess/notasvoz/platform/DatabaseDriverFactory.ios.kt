package com.yeferess.notasvoz.platform

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.yeferess.notasvoz.db.NotasVozDatabase

actual class DatabaseDriverFactory {
    actual fun create(): SqlDriver = NativeSqliteDriver(NotasVozDatabase.Schema, DATABASE_NAME)
}
