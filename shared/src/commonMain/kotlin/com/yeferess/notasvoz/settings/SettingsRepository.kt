package com.yeferess.notasvoz.settings

import com.yeferess.notasvoz.db.NotasVozDatabase

/** Ajustes del usuario como pares clave-valor en la base local (data-model.md, `app_setting`). */
class SettingsRepository(db: NotasVozDatabase) {
    private val q = db.settingsQueries

    fun get(key: String): String? = q.get(key).executeAsOneOrNull()

    fun put(key: String, value: String) = q.put(key, value)

    fun remove(key: String) = q.remove(key)
}
