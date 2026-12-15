package com.yeferess.notasvoz.platform

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.yeferess.notasvoz.db.NotasVozDatabase

actual class DatabaseDriverFactory(private val context: Context) {
    actual fun create(): SqlDriver =
        AndroidSqliteDriver(NotasVozDatabase.Schema, context, DATABASE_NAME)
}
