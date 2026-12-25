package eu.kanade.tachiyomi.data.gemini

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

@Inject
@SingleIn(AppScope::class)
class GeminiPreferences(
    preferenceStore: PreferenceStore,
) {

    /** The user's own key. Private, so that it stays out of backups unless those are asked to include such things. */
    val apiKey: Preference<String> = preferenceStore.getString(Preference.privateKey("gemini_api_key"), "")

    val sortsLibrary: Preference<Boolean> = preferenceStore.getBoolean("pref_gemini_sorts_library", true)

    /** The model that answered last, remembered because Google retires them. */
    val model: Preference<String> = preferenceStore.getString(Preference.appStateKey("gemini_model"), "")

    /** Ids of the comics that have been given a place, so that only new ones need another. */
    val placed: Preference<Set<String>> = preferenceStore.getStringSet(
        Preference.appStateKey("gemini_placed"),
        emptySet(),
    )

    /** What is known about the comics, as JSON, so that each only has to be asked about once. */
    val facts: Preference<String> = preferenceStore.getString(Preference.appStateKey("gemini_facts"), "")

    /** A sort of the whole library that hasn't been finished, because Gemini couldn't be reached for one. */
    val isSortPending: Preference<Boolean> = preferenceStore.getBoolean(
        Preference.appStateKey("gemini_sort_pending"),
        false,
    )

    /** The [BoxPlan.VERSION] that the library was sorted by. */
    val sortedBy: Preference<Int> = preferenceStore.getInt(Preference.appStateKey("gemini_sorted_by"), 0)

    /** Ids of the categories that were made for the boxes, as opposed to ones the user made. */
    val madeCategories: Preference<Set<String>> = preferenceStore.getStringSet(
        Preference.appStateKey("gemini_made_categories"),
        emptySet(),
    )

    /** How the library was before it was last sorted, as JSON. Empty when there's nothing to go back to. */
    val undo: Preference<String> = preferenceStore.getString(Preference.appStateKey("gemini_undo"), "")

    val isActive: Boolean
        get() = sortsLibrary.get() && apiKey.get().isNotBlank()

    fun isActiveAsFlow(): Flow<Boolean> {
        return combine(sortsLibrary.changes(), apiKey.changes()) { sorts, key -> sorts && key.isNotBlank() }
    }
}
