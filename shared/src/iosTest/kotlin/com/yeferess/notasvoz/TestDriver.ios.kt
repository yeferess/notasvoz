package com.yeferess.notasvoz

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.inMemoryDriver
import com.yeferess.notasvoz.db.NotasVozDatabase

actual fun createTestDriver(): SqlDriver = inMemoryDriver(NotasVozDatabase.Schema)
