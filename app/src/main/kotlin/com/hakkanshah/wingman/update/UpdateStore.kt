package com.hakkanshah.wingman.update

import android.content.Context
import androidx.core.content.edit
import com.hakkanshah.wingman.core.update.Release
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json

/**
 * What the updater has to remember. It is separate from the settings and written at once, because installing an
 * update ends the app without warning.
 */
@Singleton
class UpdateStore @Inject constructor(@ApplicationContext context: Context) {
    private val p = context.getSharedPreferences("update", Context.MODE_PRIVATE)

    /** Install new versions without asking, where Android allows it. */
    var auto by flag("auto", true)

    /** The offer to set updates up has been answered. */
    var offered by flag("offered", false)

    /** The user has asked to install, and was sent to Android's settings to allow it. */
    var wanted by flag("wanted", false)
    var checkedAt by time("checked")

    /** When the user started an install inside the app, so that it can open again afterwards. */
    var startedAt by time("started")

    /** The version a notification was last shown for. Each one is announced once. */
    var announced by text("announced")

    /** The version Android would not install quietly. It is left for the user to install. */
    var refused by text("refused")

    /** The newest version known. Kept after it is installed, for its notes. */
    var release: Release?
        get() = p.getString("release", null)?.let { runCatching { Json.decodeFromString<Release>(it) }.getOrNull() }
        set(r) = p.edit(commit = true) { if (r == null) remove("release") else putString("release", Json.encodeToString(r)) }

    fun clear() = p.edit(commit = true) { clear() }

    private fun flag(key: String, default: Boolean) = Kept({ p.getBoolean(key, default) }) { v -> p.edit(commit = true) { putBoolean(key, v) } }
    private fun time(key: String) = Kept({ p.getLong(key, 0) }) { v -> p.edit(commit = true) { putLong(key, v) } }
    private fun text(key: String) = Kept({ p.getString(key, null).orEmpty() }) { v -> p.edit(commit = true) { putString(key, v) } }

    private class Kept<T>(val get: () -> T, val set: (T) -> Unit) {
        operator fun getValue(of: Any?, property: Any?): T = get()
        operator fun setValue(of: Any?, property: Any?, value: T) = set(value)
    }
}
