package com.yeferess.notasvoz.catalog

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.yeferess.notasvoz.db.NotasVozDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.coroutines.CoroutineContext

/** Lista editable: cuentas o categorías (data-model.md `account` / `category`). */
enum class CatalogKind(val max: Int) { ACCOUNT(50), CATEGORY(100) }

data class CatalogEntry(val id: Long, val name: String)

enum class CatalogError { EMPTY, TOO_LONG, DUPLICATE, LIMIT_REACHED, NOT_FOUND }

sealed interface CatalogResult {
    data object Ok : CatalogResult
    data class Error(val reason: CatalogError) : CatalogResult
}

/**
 * Cuentas y categorías que se envían al servicio (FR-022). Renombrar o quitar no toca las
 * operaciones guardadas, que guardan el nombre como texto (FR-023).
 */
class CatalogRepository(private val db: NotasVozDatabase) {
    private val q get() = db.catalogQueries

    fun accounts(): List<String> = q.selectAccounts().executeAsList().map { it.name }

    fun categories(): List<String> = q.selectCategories().executeAsList().map { it.name }

    fun entries(kind: CatalogKind): List<CatalogEntry> = when (kind) {
        CatalogKind.ACCOUNT -> q.selectAccounts().executeAsList().map { CatalogEntry(it.id, it.name) }
        CatalogKind.CATEGORY -> q.selectCategories().executeAsList().map { CatalogEntry(it.id, it.name) }
    }

    fun observe(kind: CatalogKind, context: CoroutineContext = Dispatchers.Default): Flow<List<CatalogEntry>> =
        when (kind) {
            CatalogKind.ACCOUNT -> q.selectAccounts().asFlow().mapToList(context).map { l -> l.map { CatalogEntry(it.id, it.name) } }
            CatalogKind.CATEGORY -> q.selectCategories().asFlow().mapToList(context).map { l -> l.map { CatalogEntry(it.id, it.name) } }
        }

    fun add(kind: CatalogKind, raw: String): CatalogResult = db.transactionWithResult {
        val current = entries(kind)
        if (current.size >= kind.max) return@transactionWithResult CatalogResult.Error(CatalogError.LIMIT_REACHED)
        val name = check(raw, current, exceptId = null) ?: return@transactionWithResult err(raw, current, null)
        when (kind) {
            CatalogKind.ACCOUNT -> q.insertAccount(name)
            CatalogKind.CATEGORY -> q.insertCategory(name)
        }
        CatalogResult.Ok
    }

    fun rename(kind: CatalogKind, id: Long, raw: String): CatalogResult = db.transactionWithResult {
        val current = entries(kind)
        if (current.none { it.id == id }) return@transactionWithResult CatalogResult.Error(CatalogError.NOT_FOUND)
        val name = check(raw, current, exceptId = id) ?: return@transactionWithResult err(raw, current, id)
        when (kind) {
            CatalogKind.ACCOUNT -> q.renameAccount(name, id)
            CatalogKind.CATEGORY -> q.renameCategory(name, id)
        }
        CatalogResult.Ok
    }

    fun remove(kind: CatalogKind, id: Long) = when (kind) {
        CatalogKind.ACCOUNT -> q.deleteAccount(id)
        CatalogKind.CATEGORY -> q.deleteCategory(id)
    }

    /** Mueve una entrada a [toIndex] y renumera el orden. */
    fun move(kind: CatalogKind, id: Long, toIndex: Int) = db.transaction {
        val list = entries(kind).toMutableList()
        val from = list.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return@transaction
        val e = list.removeAt(from)
        list.add(toIndex.coerceIn(0, list.size), e)
        list.forEachIndexed { i, it ->
            when (kind) {
                CatalogKind.ACCOUNT -> q.setAccountPosition(i.toLong(), it.id)
                CatalogKind.CATEGORY -> q.setCategoryPosition(i.toLong(), it.id)
            }
        }
    }

    private fun check(raw: String, current: List<CatalogEntry>, exceptId: Long?): String? {
        val name = normalize(raw)
        if (name.isEmpty() || name.length > NAME_MAX) return null
        if (current.any { it.id != exceptId && it.name.lowercase() == name.lowercase() }) return null
        return name
    }

    private fun err(raw: String, current: List<CatalogEntry>, exceptId: Long?): CatalogResult.Error {
        val name = normalize(raw)
        return CatalogResult.Error(
            when {
                name.isEmpty() -> CatalogError.EMPTY
                name.length > NAME_MAX -> CatalogError.TOO_LONG
                else -> CatalogError.DUPLICATE
            },
        )
    }

    companion object {
        const val NAME_MAX = 40

        fun normalize(raw: String): String = raw.trim().replace(Regex("""\s+"""), " ")
    }
}
