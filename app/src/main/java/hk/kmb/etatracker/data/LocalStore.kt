package hk.kmb.etatracker.data

import android.content.Context
import org.json.JSONArray

class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getFavorites(): List<String> = readList(KEY_FAVORITES)

    fun toggleFavorite(route: String): List<String> {
        val clean = route.trim().uppercase()
        if (clean.isEmpty()) return getFavorites()
        val current = getFavorites().toMutableList()
        if (current.contains(clean)) {
            current.remove(clean)
        } else {
            current.add(0, clean)
        }
        writeList(KEY_FAVORITES, current)
        return current
    }

    fun getRecentSearches(): List<String> = readList(KEY_RECENT)

    fun addRecentSearch(route: String): List<String> {
        val clean = route.trim().uppercase()
        if (clean.isEmpty()) return getRecentSearches()
        val current = getRecentSearches().toMutableList()
        current.remove(clean)
        current.add(0, clean)
        val trimmed = current.take(MAX_RECENT)
        writeList(KEY_RECENT, trimmed)
        return trimmed
    }

    fun getLastRoute(): String? = prefs.getString(KEY_LAST_ROUTE, null)

    fun setLastRoute(route: String) {
        prefs.edit().putString(KEY_LAST_ROUTE, route.trim().uppercase()).apply()
    }

    private fun readList(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i).trim().uppercase()
                    if (value.isNotEmpty() && !contains(value)) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeList(key: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "kmb_eta_prefs"
        private const val KEY_FAVORITES = "favorite_routes"
        private const val KEY_RECENT = "recent_routes"
        private const val KEY_LAST_ROUTE = "last_route"
        private const val MAX_RECENT = 10
    }
}
