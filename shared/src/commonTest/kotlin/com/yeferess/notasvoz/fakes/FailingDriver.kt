package com.yeferess.notasvoz.fakes

import app.cash.sqldelight.Query
import app.cash.sqldelight.Transacter
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement

/**
 * Envuelve un driver real y, con [failWrites] activo, hace fallar las escrituras como lo hace
 * SQLite cuando el disco está lleno.
 */
class FailingDriver(private val delegate: SqlDriver) : SqlDriver by delegate {
    var failWrites = false

    override fun execute(
        identifier: Int?,
        sql: String,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<Long> {
        if (failWrites && sql.trimStart().let { it.startsWith("INSERT", true) || it.startsWith("UPDATE", true) }) {
            throw IllegalStateException("database or disk is full (code 13 SQLITE_FULL)")
        }
        return delegate.execute(identifier, sql, parameters, binders)
    }

    override fun <R> executeQuery(
        identifier: Int?,
        sql: String,
        mapper: (SqlCursor) -> QueryResult<R>,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<R> = delegate.executeQuery(identifier, sql, mapper, parameters, binders)

    override fun newTransaction(): QueryResult<Transacter.Transaction> = delegate.newTransaction()
    override fun currentTransaction(): Transacter.Transaction? = delegate.currentTransaction()
    override fun addListener(vararg queryKeys: String, listener: Query.Listener) = delegate.addListener(*queryKeys, listener = listener)
    override fun removeListener(vararg queryKeys: String, listener: Query.Listener) = delegate.removeListener(*queryKeys, listener = listener)
    override fun notifyListeners(vararg queryKeys: String) = delegate.notifyListeners(*queryKeys)
    override fun close() = delegate.close()
}
