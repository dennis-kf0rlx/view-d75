package org.dsh.d75settings.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * App-private persistence for favorites + last session state (PLAN §4 storage rules).
 * Values/callsigns are never stored here — only UI curation state. Nothing is logged.
 */

private val Context.d75DataStore: DataStore<Preferences> by preferencesDataStore(name = "d75_settings")

data class Prefs(
    val favorites: Set<String> = emptySet(),
    /** Serialized section order (comma-separated Section ids); empty ⇒ use default order. */
    val sectionOrder: String = "",
    val hiddenSections: Set<String> = emptySet(),
    val collapsedSections: Set<String> = emptySet(),
    val collapsedSubgroups: Set<String> = emptySet(),
    val bannerDismissed: Boolean = false,
    val simulateVerifyFailure: Boolean = false,
    /** True once the app has run at least once (drives first-run default favorites). */
    val initialized: Boolean = false,
)

class PrefsRepository(private val dataStore: DataStore<Preferences>) {

    val prefs: Flow<Prefs> = dataStore.data.map { p ->
        Prefs(
            favorites = p[KEY_FAVORITES] ?: emptySet(),
            sectionOrder = p[KEY_SECTION_ORDER] ?: "",
            hiddenSections = p[KEY_HIDDEN_SECTIONS] ?: emptySet(),
            collapsedSections = p[KEY_COLLAPSED_SECTIONS] ?: emptySet(),
            collapsedSubgroups = p[KEY_COLLAPSED_SUBGROUPS] ?: emptySet(),
            bannerDismissed = p[KEY_BANNER_DISMISSED] ?: false,
            simulateVerifyFailure = p[KEY_SIMULATE_VERIFY_FAILURE] ?: false,
            initialized = p[KEY_INITIALIZED] ?: false,
        )
    }

    suspend fun setFavorites(ids: Set<String>) = dataStore.edit { it[KEY_FAVORITES] = ids }

    suspend fun setSectionOrder(serialized: String) = dataStore.edit { it[KEY_SECTION_ORDER] = serialized }

    suspend fun setHiddenSections(ids: Set<String>) = dataStore.edit { it[KEY_HIDDEN_SECTIONS] = ids }

    suspend fun setCollapsedSections(ids: Set<String>) = dataStore.edit { it[KEY_COLLAPSED_SECTIONS] = ids }

    suspend fun setCollapsedSubgroups(ids: Set<String>) = dataStore.edit { it[KEY_COLLAPSED_SUBGROUPS] = ids }

    suspend fun setBannerDismissed(dismissed: Boolean) = dataStore.edit { it[KEY_BANNER_DISMISSED] = dismissed }

    suspend fun setSimulateVerifyFailure(fail: Boolean) = dataStore.edit { it[KEY_SIMULATE_VERIFY_FAILURE] = fail }

    suspend fun setInitialized(initialized: Boolean) = dataStore.edit { it[KEY_INITIALIZED] = initialized }

    companion object {
        private val KEY_FAVORITES = stringSetPreferencesKey("favorites")
        private val KEY_SECTION_ORDER = stringPreferencesKey("section_order")
        private val KEY_HIDDEN_SECTIONS = stringSetPreferencesKey("hidden_sections")
        private val KEY_COLLAPSED_SECTIONS = stringSetPreferencesKey("collapsed_sections")
        private val KEY_COLLAPSED_SUBGROUPS = stringSetPreferencesKey("collapsed_subgroups")
        private val KEY_BANNER_DISMISSED = booleanPreferencesKey("banner_dismissed")
        private val KEY_SIMULATE_VERIFY_FAILURE = booleanPreferencesKey("simulate_verify_failure")
        private val KEY_INITIALIZED = booleanPreferencesKey("initialized")

        fun create(context: Context): PrefsRepository = PrefsRepository(context.d75DataStore)
    }
}
