package com.yeferess.notasvoz.settings

import com.yeferess.notasvoz.db.NotasVozDatabase
import com.yeferess.notasvoz.finance.Currency

/** Ajustes del usuario como pares clave-valor en la base local (data-model.md, `app_setting`). */
class SettingsRepository(db: NotasVozDatabase) {
    private val q = db.settingsQueries

    fun get(key: String): String? = q.get(key).executeAsOneOrNull()

    fun put(key: String, value: String) = q.put(key, value)

    fun remove(key: String) = q.remove(key)

    /** Moneda única (data-model.md §app_setting `currency`); nula hasta elegirla (FR-018). */
    fun currency(): Currency? = Currency.of(get(CURRENCY))

    /** Instalaciones con notas previas quedan en COP sin preguntar (research R6). */
    fun ensureDefaultCurrency(hasNotes: Boolean) {
        if (currency() == null && hasNotes) put(CURRENCY, Currency.DEFAULT.code)
    }

    /** Se elige al primer uso; con movimientos ya no se puede cambiar (FR-018). */
    fun setCurrency(c: Currency, hasMovements: Boolean): Boolean {
        if (hasMovements && currency() != null && currency() != c) return false
        put(CURRENCY, c.code)
        return true
    }

    companion object {
        const val CURRENCY = "currency"
    }
}
