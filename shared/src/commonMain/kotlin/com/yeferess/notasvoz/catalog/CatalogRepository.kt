package com.yeferess.notasvoz.catalog

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.yeferess.notasvoz.db.NotasVozDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.yeferess.notasvoz.finance.model.YearMonthKey
import kotlin.coroutines.CoroutineContext

/** Lista editable: cuentas o categorías (data-model.md `account` / `category`). */
enum class CatalogKind(val max: Int) { ACCOUNT(50), CATEGORY(100) }

/**
 * Entrada de una lista. Los campos de la feature 3 (data-model.md `account`, `category`) tienen
 * valores por defecto para no romper la 2b.
 */
data class CatalogEntry(
    val id: Long,
    val name: String,
    val archived: Boolean = false,
    /** Solo cuentas: saldo antes del primer movimiento, en unidad mínima. */
    val initialBalance: Long = 0,
    /** Solo categorías: "GASTO" o "INGRESO". */
    val kind: String = "GASTO",
    /** Solo categorías: índice de la paleta 0..11 (research R9). */
    val color: Int = 0,
)

enum class CatalogError { EMPTY, TOO_LONG, DUPLICATE, LIMIT_REACHED, NOT_FOUND, HAS_MOVEMENTS, NEEDS_REASSIGN }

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

    /** Cuentas activas: las que se envían al servicio y se aceptan al confirmar (FR-009, FR-023). */
    fun accounts(): List<String> = q.selectActiveAccounts().executeAsList().map { it.name }

    fun categories(): List<String> = q.selectActiveCategories().executeAsList().map { it.name }

    fun entries(kind: CatalogKind): List<CatalogEntry> = when (kind) {
        CatalogKind.ACCOUNT -> q.selectAccounts().executeAsList().map(::accountEntry)
        CatalogKind.CATEGORY -> q.selectCategories().executeAsList().map(::categoryEntry)
    }

    fun observe(kind: CatalogKind, context: CoroutineContext = Dispatchers.Default): Flow<List<CatalogEntry>> =
        when (kind) {
            CatalogKind.ACCOUNT -> q.selectAccounts().asFlow().mapToList(context).map { l -> l.map(::accountEntry) }
            CatalogKind.CATEGORY -> q.selectCategories().asFlow().mapToList(context).map { l -> l.map(::categoryEntry) }
        }

    fun add(kind: CatalogKind, raw: String): CatalogResult = db.transactionWithResult {
        val current = entries(kind)
        if (current.size >= kind.max) return@transactionWithResult CatalogResult.Error(CatalogError.LIMIT_REACHED)
        val name = check(raw, current, exceptId = null) ?: return@transactionWithResult err(raw, current, null)
        when (kind) {
            CatalogKind.ACCOUNT -> q.insertAccount(name)
            CatalogKind.CATEGORY -> q.insertCategoryFull(name, "GASTO", freeColor().toLong())
        }
        CatalogResult.Ok
    }

    /**
     * Crea la categoría de una operación aceptada si aún no existe, con el tipo de la operación y
     * el primer color libre (FR-010, FR-011). Devuelve falso si ya existía o no cabe.
     */
    fun ensureCategory(raw: String, kind: String): Boolean = db.transactionWithResult {
        val current = entries(CatalogKind.CATEGORY)
        val name = normalize(raw)
        if (name.isEmpty() || name.length > NAME_MAX) return@transactionWithResult false
        val existing = current.firstOrNull { it.name.equals(name, ignoreCase = true) }
        // Aceptada una vez, deja de ser "nueva" en todas las operaciones que la usan (spec 2b, US3 escenario 4).
        q.clearNewCategoryFlag(name)
        if (existing != null) {
            if (existing.archived) q.setCategoryArchived(0, existing.id)
            return@transactionWithResult false
        }
        if (current.size >= CatalogKind.CATEGORY.max) return@transactionWithResult false
        q.insertCategoryFull(name, kind, freeColor().toLong())
        true
    }

    /** Primer índice de la paleta que no usa ninguna categoría activa; si todos se usan, se repite (R9). */
    fun freeColor(): Int {
        val used = q.usedCategoryColors().executeAsList().map { it.toInt() }.toSet()
        return (0 until PALETTE).firstOrNull { it !in used } ?: (used.size % PALETTE)
    }

    fun setCategoryKind(id: Long, kind: String) = q.setCategoryKind(kind, id)

    fun setCategoryColor(id: Long, color: Int) {
        require(color in 0 until PALETTE)
        q.setCategoryColor(color.toLong(), id)
    }

    /**
     * Archiva o desarchiva (FR-009). Una cuenta archivada conserva sus movimientos y sale de la IA;
     * una categoría archivada pierde su tope desde [currentMonth] (research R8).
     */
    fun setArchived(kind: CatalogKind, id: Long, archived: Boolean, currentMonth: YearMonthKey) = db.transaction {
        val flag = if (archived) 1L else 0L
        when (kind) {
            CatalogKind.ACCOUNT -> q.setAccountArchived(flag, id)
            CatalogKind.CATEGORY -> {
                q.setCategoryArchived(flag, id)
                if (archived) db.financeQueries.upsertBudget(id, currentMonth.toString(), 0)
            }
        }
    }

    /** Borra una cuenta solo si no tiene movimientos de nota ni manuales (FR-009). */
    fun deleteAccount(id: Long): CatalogResult = db.transactionWithResult {
        if (db.financeQueries.countMovementsForAccount(id).executeAsOne() > 0) {
            return@transactionWithResult CatalogResult.Error(CatalogError.HAS_MOVEMENTS)
        }
        q.deleteAccount(id)
        CatalogResult.Ok
    }

    /**
     * Borra una categoría. Si alguna operación la usa, sus operaciones pasan a [reassignTo] (FR-011);
     * sin destino devuelve NEEDS_REASSIGN. Sus topes se borran.
     */
    fun deleteCategory(id: Long, reassignTo: Long? = null): CatalogResult = db.transactionWithResult {
        val all = entries(CatalogKind.CATEGORY)
        val cat = all.firstOrNull { it.id == id } ?: return@transactionWithResult CatalogResult.Error(CatalogError.NOT_FOUND)
        val used = db.financeQueries.countOperationsWithCategory(cat.name).executeAsOne() > 0
        if (used) {
            val target = all.firstOrNull { it.id == reassignTo && it.id != id }
                ?: return@transactionWithResult CatalogResult.Error(CatalogError.NEEDS_REASSIGN)
            db.financeQueries.reassignCategory(target.name, cat.name)
        }
        db.financeQueries.deleteBudgetsForCategory(id)
        q.deleteCategory(id)
        CatalogResult.Ok
    }

    fun rename(kind: CatalogKind, id: Long, raw: String): CatalogResult = db.transactionWithResult {
        val current = entries(kind)
        if (current.none { it.id == id }) return@transactionWithResult CatalogResult.Error(CatalogError.NOT_FOUND)
        val name = check(raw, current, exceptId = id) ?: return@transactionWithResult err(raw, current, id)
        val old = current.first { it.id == id }.name
        // En cascada y en la misma transacción: las operaciones guardan el nombre (research R2).
        when (kind) {
            CatalogKind.ACCOUNT -> {
                q.renameAccount(name, id)
                q.renameAccountInOperations(name, old)
                q.renameTargetAccountInOperations(name, old)
            }
            CatalogKind.CATEGORY -> {
                q.renameCategory(name, id)
                q.renameCategoryInOperations(name, old)
            }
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
        const val PALETTE = 12

        private fun accountEntry(a: com.yeferess.notasvoz.db.Account) =
            CatalogEntry(a.id, a.name, archived = a.archived != 0L, initialBalance = a.initial_balance)

        private fun categoryEntry(c: com.yeferess.notasvoz.db.Category) =
            CatalogEntry(c.id, c.name, archived = c.archived != 0L, kind = c.kind, color = c.color.toInt())

        fun normalize(raw: String): String = raw.trim().replace(Regex("""\s+"""), " ")
    }
}
