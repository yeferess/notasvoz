package com.yeferess.notasvoz.ui

import androidx.lifecycle.ViewModel
import com.yeferess.notasvoz.catalog.CatalogError
import com.yeferess.notasvoz.catalog.CatalogKind
import com.yeferess.notasvoz.catalog.CatalogRepository
import com.yeferess.notasvoz.catalog.CatalogResult
import com.yeferess.notasvoz.finance.BudgetRepository
import com.yeferess.notasvoz.finance.Currency
import com.yeferess.notasvoz.finance.Dashboard
import com.yeferess.notasvoz.finance.DashboardService
import com.yeferess.notasvoz.finance.FinanceRepository
import com.yeferess.notasvoz.finance.Ledger
import com.yeferess.notasvoz.finance.ManualError
import com.yeferess.notasvoz.finance.ManualResult
import com.yeferess.notasvoz.finance.Period
import com.yeferess.notasvoz.finance.model.AccountInfo
import com.yeferess.notasvoz.finance.model.BudgetRow
import com.yeferess.notasvoz.finance.model.CategoryInfo
import com.yeferess.notasvoz.finance.model.Movement
import com.yeferess.notasvoz.finance.model.MovementKind
import com.yeferess.notasvoz.finance.model.YearMonthKey
import com.yeferess.notasvoz.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock

/** Formulario de ajuste o transferencia manual (contracts/ui-finanzas.md §Formularios, FR-021). */
data class ManualForm(
    val kind: MovementKind,
    /** Id del movimiento manual que se edita; nulo = nuevo. */
    val editingId: Long? = null,
    val accountId: Long?,
    val targetId: Long? = null,
    /** Ajuste nuevo: saldo real. Ajuste editado: diferencia guardada. Transferencia: monto. */
    val amount: String = "",
    val date: String,
    val description: String = "",
    /** Saldo calculado de la cuenta en la fecha (solo ajustes). */
    val calculated: Long? = null,
    val error: String? = null,
    val confirmDelete: Boolean = false,
)

/** Datos de Ajustes → finanzas. */
data class FinanceSettingsUi(
    val balancesToday: Map<Long, Long> = emptyMap(),
    val message: String? = null,
    /** Categoría cuyo borrado espera elegir a dónde pasar sus operaciones (FR-011). */
    val reassignFor: Long? = null,
)

data class FinanceUiState(
    val period: Period,
    val today: LocalDate,
    val currency: Currency = Currency.DEFAULT,
    val dashboard: Dashboard? = null,
    val accounts: List<AccountInfo> = emptyList(),
    val categories: List<CategoryInfo> = emptyList(),
    val budgets: List<BudgetRow> = emptyList(),
    /** Movimientos del periodo, más recientes primero. */
    val movements: List<Movement> = emptyList(),
    val filterAccount: Long? = null,
    val filterCategory: Long? = null,
    val noticeDismissed: Boolean = false,
    val manual: ManualForm? = null,
    val currencyLocked: Boolean = false,
    /** Instalación nueva sin moneda: diálogo de primera apertura (FR-018). */
    val askCurrency: Boolean = false,
    val settings: FinanceSettingsUi = FinanceSettingsUi(),
) {
    val visibleMovements: List<Movement>
        get() = movements.filter {
            (filterAccount == null || it.accountId == filterAccount || it.targetAccountId == filterAccount) &&
                (filterCategory == null || it.categoryId == filterCategory)
        }

    fun accountName(id: Long?): String? = accounts.firstOrNull { it.id == id }?.name

    fun category(id: Long?): CategoryInfo? = categories.firstOrNull { it.id == id }

    val activeAccounts: List<AccountInfo> get() = accounts.filterNot { it.archived }

    val currentMonth: YearMonthKey get() = YearMonthKey.of(today)
}

/**
 * Inicio, Movimientos, formularios manuales y Ajustes de finanzas (feature 3). Todo se recalcula
 * desde la base cuando algo cambia; nada se guarda como saldo (FR-005).
 */
class FinanceViewModel(
    private val finance: FinanceRepository,
    private val budgets: BudgetRepository,
    private val dashboard: DashboardService,
    private val catalog: CatalogRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val zone: TimeZone,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
) : ViewModel(scope) {
    private fun today(): LocalDate = clock.now().toLocalDateTime(zone).date

    private val _state = MutableStateFlow(FinanceUiState(period = Period.monthOf(today()), today = today()))
    val state: StateFlow<FinanceUiState> = _state.asStateFlow()

    private var refreshJob: Job? = null

    init {
        finance.changes().onEach { refresh() }.launchIn(scope)
    }

    /** Recalcula el periodo elegido; una vuelta nueva cancela la anterior. */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val period = _state.value.period
            val today = today()
            val data = withContext(io) {
                val dash = dashboard.build(period, today)
                val snapAll = finance.snapshot(maxOf(period.end, today))
                val todayMovements = snapAll.movements.filter { it.date <= today }
                Loaded(
                    dash = dash,
                    accounts = snapAll.accounts,
                    categories = dashboard.categories(),
                    budgets = budgets.all(),
                    movements = snapAll.movements.filter { it.date in period },
                    balances = snapAll.accounts.associate { it.id to Ledger.balance(it, todayMovements, today) },
                    locked = finance.hasMovements(),
                    currency = settings.currency(),
                )
            }
            _state.update {
                it.copy(
                    today = today, dashboard = data.dash, accounts = data.accounts, categories = data.categories,
                    budgets = data.budgets, movements = data.movements, currencyLocked = data.locked,
                    currency = data.currency ?: Currency.DEFAULT, askCurrency = data.currency == null,
                    settings = it.settings.copy(balancesToday = data.balances),
                )
            }
        }
    }

    private class Loaded(
        val dash: Dashboard,
        val accounts: List<AccountInfo>,
        val categories: List<CategoryInfo>,
        val budgets: List<BudgetRow>,
        val movements: List<Movement>,
        val balances: Map<Long, Long>,
        val locked: Boolean,
        val currency: Currency?,
    )

    // ------------------------------------------------------------ periodo y filtros (FR-015, FR-017)

    fun onPrevious() = setPeriod(_state.value.period.previous())

    fun onNext() = setPeriod(_state.value.period.next())

    fun onMonthMode() {
        val p = _state.value.period
        setPeriod(if (p is Period.Year) Period.Month(p.year, if (p.year == today().year) today().month.ordinal + 1 else 12) else p)
    }

    fun onYearMode() = setPeriod(Period.Year(_state.value.period.start.year))

    private fun setPeriod(p: Period) {
        _state.update { it.copy(period = p) }
        refresh()
    }

    fun onFilterAccount(id: Long?) = _state.update { it.copy(filterAccount = id) }

    fun onFilterCategory(id: Long?) = _state.update { it.copy(filterCategory = id) }

    fun onDismissNotice() = _state.update { it.copy(noticeDismissed = true) }

    // ------------------------------------------------------------ formularios manuales (FR-008, FR-021)

    fun onNewAdjustment(accountId: Long? = null) {
        val acc = accountId ?: _state.value.activeAccounts.firstOrNull()?.id
        _state.update { it.copy(manual = ManualForm(MovementKind.AJUSTE, accountId = acc, date = today().toString())) }
        updateCalculated()
    }

    fun onNewTransfer() {
        val a = _state.value.activeAccounts
        _state.update {
            it.copy(manual = ManualForm(MovementKind.TRANSFERENCIA, accountId = a.getOrNull(0)?.id, targetId = a.getOrNull(1)?.id, date = today().toString()))
        }
    }

    fun onOpenManual(id: Long) {
        scope.launch {
            val m = withContext(io) { finance.manual(id) } ?: return@launch
            val c = _state.value.currency
            _state.update {
                it.copy(
                    manual = ManualForm(
                        kind = m.kind, editingId = m.sourceId, accountId = m.accountId, targetId = m.targetAccountId,
                        amount = c.toInput(m.amount), date = m.date.toString(), description = m.description.orEmpty(),
                    ),
                )
            }
            updateCalculated()
        }
    }

    fun onManualChange(form: ManualForm) {
        val before = _state.value.manual
        _state.update { it.copy(manual = form.copy(error = null)) }
        if (before == null || before.accountId != form.accountId || before.date != form.date) updateCalculated()
    }

    fun onCloseManual() = _state.update { it.copy(manual = null) }

    /** Saldo que deja el ajuste editado o saldo calculado antes de un ajuste nuevo. */
    private fun updateCalculated() {
        val f = _state.value.manual ?: return
        if (f.kind != MovementKind.AJUSTE) return
        val acc = f.accountId ?: return
        val date = runCatching { LocalDate.parse(f.date.trim()) }.getOrNull() ?: return
        scope.launch {
            val b = withContext(io) { finance.balance(acc, date) }
            _state.update { s -> s.copy(manual = s.manual?.let { if (it.accountId == acc) it.copy(calculated = b) else it }) }
        }
    }

    fun onSaveManual() {
        val f = _state.value.manual ?: return
        val c = _state.value.currency
        val date = runCatching { LocalDate.parse(f.date.trim()) }.getOrNull()
            ?: return setManualError(FinanceTexts.BAD_DATE)
        val acc = f.accountId ?: return setManualError(FinanceTexts.PICK_ACCOUNT)
        val description = f.description.trim().ifEmpty { null }
        scope.launch {
            val r = withContext(io) {
                when {
                    f.kind == MovementKind.AJUSTE && f.editingId == null -> {
                        val real = c.parseInput(f.amount, allowNegative = true) ?: return@withContext ManualResult.Invalid(ManualError.AMOUNT)
                        finance.adjustTo(acc, real, date, description, clock.now())
                    }
                    f.kind == MovementKind.AJUSTE -> {
                        val diff = c.parseInput(f.amount, allowNegative = true) ?: return@withContext ManualResult.Invalid(ManualError.AMOUNT)
                        finance.updateManual(f.editingId!!, diff, acc, null, date, description)
                    }
                    else -> {
                        val amount = c.parseInput(f.amount) ?: return@withContext ManualResult.Invalid(ManualError.AMOUNT)
                        val target = f.targetId ?: return@withContext ManualResult.Invalid(ManualError.ACCOUNT)
                        if (f.editingId == null) finance.transfer(amount, acc, target, date, description, clock.now())
                        else finance.updateManual(f.editingId, amount, acc, target, date, description)
                    }
                }
            }
            when (r) {
                ManualResult.Saved -> onCloseManual()
                ManualResult.NoChange -> setManualError(FinanceTexts.ALREADY_MATCHES)
                is ManualResult.Invalid -> setManualError(
                    when (r.reason) {
                        ManualError.AMOUNT -> FinanceTexts.BAD_AMOUNT
                        ManualError.SAME_ACCOUNT -> FinanceTexts.SAME_ACCOUNT
                        ManualError.ACCOUNT -> FinanceTexts.PICK_ACCOUNT
                        ManualError.DESCRIPTION -> FinanceTexts.DESCRIPTION_TOO_LONG
                    },
                )
            }
        }
    }

    private fun setManualError(text: String) = _state.update { s -> s.copy(manual = s.manual?.copy(error = text)) }

    fun onAskDeleteManual() = _state.update { s -> s.copy(manual = s.manual?.copy(confirmDelete = true)) }

    fun onCancelDeleteManual() = _state.update { s -> s.copy(manual = s.manual?.copy(confirmDelete = false)) }

    fun onDeleteManual() {
        val id = _state.value.manual?.editingId ?: return
        scope.launch {
            withContext(io) { finance.deleteManual(id) }
            onCloseManual()
        }
    }

    // ------------------------------------------------------------ Ajustes (FR-007, FR-009 a FR-012, FR-018)

    private fun message(text: String?) = _state.update { it.copy(settings = it.settings.copy(message = text)) }

    fun onClearMessage() = message(null)

    private fun catalogMessage(r: CatalogResult): Boolean {
        val e = (r as? CatalogResult.Error)?.reason
        message(e?.let(FinanceTexts::catalogError))
        return r == CatalogResult.Ok
    }

    fun onAdd(kind: CatalogKind, name: String): Boolean = catalogMessage(catalog.add(kind, name))

    fun onRename(kind: CatalogKind, id: Long, name: String): Boolean = catalogMessage(catalog.rename(kind, id, name))

    /** "Saldo de hoy" o saldo inicial, según [isToday] (FR-007). */
    fun onSetBalance(accountId: Long, text: String, isToday: Boolean): Boolean {
        val v = _state.value.currency.parseInput(text, allowNegative = true) ?: run { message(FinanceTexts.BAD_AMOUNT); return false }
        val ok = if (isToday) finance.setTodayBalance(accountId, v, today()) else finance.setInitialBalance(accountId, v)
        if (!ok) message(FinanceTexts.BAD_AMOUNT)
        return ok
    }

    fun onArchive(kind: CatalogKind, id: Long, archived: Boolean) {
        scope.launch { withContext(io) { catalog.setArchived(kind, id, archived, YearMonthKey.of(today())) } }
    }

    fun onDeleteAccount(id: Long): Boolean = catalogMessage(catalog.deleteAccount(id))

    /** Sin operaciones se borra; con operaciones pide a dónde pasarlas (FR-011). */
    fun onDeleteCategory(id: Long, reassignTo: Long? = null): Boolean {
        val r = catalog.deleteCategory(id, reassignTo)
        if (r == CatalogResult.Error(CatalogError.NEEDS_REASSIGN)) {
            _state.update { it.copy(settings = it.settings.copy(reassignFor = id, message = null)) }
            return false
        }
        _state.update { it.copy(settings = it.settings.copy(reassignFor = null)) }
        return catalogMessage(r)
    }

    fun onCancelReassign() = _state.update { it.copy(settings = it.settings.copy(reassignFor = null)) }

    fun onCategoryKind(id: Long, kind: String) {
        scope.launch { withContext(io) { catalog.setCategoryKind(id, kind) } }
    }

    fun onCategoryColor(id: Long, color: Int) {
        scope.launch { withContext(io) { catalog.setCategoryColor(id, color) } }
    }

    /** Tope global ([categoryId] nulo) o por categoría, desde el mes actual; vacío = sin tope (FR-012). */
    fun onSetBudget(categoryId: Long?, text: String): Boolean {
        val amount = if (text.isBlank()) 0L else _state.value.currency.parseInput(text) ?: run { message(FinanceTexts.BAD_AMOUNT); return false }
        val ok = budgets.set(categoryId, YearMonthKey.of(today()), amount)
        message(if (ok) null else FinanceTexts.BAD_AMOUNT)
        return ok
    }

    fun limitFor(categoryId: Long?): Long = com.yeferess.notasvoz.finance.BudgetRules.limitFor(_state.value.budgets, categoryId, YearMonthKey.of(today()))

    fun onChooseCurrency(c: Currency) {
        scope.launch {
            val ok = withContext(io) { settings.setCurrency(c, finance.hasMovements()) }
            if (!ok) message(FinanceTexts.CURRENCY_LOCKED)
            _state.update { it.copy(askCurrency = false) }
        }
    }
}
