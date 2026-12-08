package app.huashan.reedflow.data

import android.content.Context
import app.huashan.reedflow.model.ReaderPreferences
import app.huashan.reedflow.model.SwipeAction
import app.huashan.reedflow.ui.theme.AppearanceMode
import app.huashan.reedflow.ui.theme.ReaderFontChoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesStore(context: Context) {

    private val prefs = context.getSharedPreferences("reedflow_preferences", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<ReaderPreferences> = _state.asStateFlow()

    private fun load(): ReaderPreferences {
        val appearance = runCatching {
            AppearanceMode.valueOf(prefs.getString("appearance", AppearanceMode.SYSTEM.name)!!)
        }.getOrDefault(AppearanceMode.SYSTEM)

        val rawSavedSize = prefs.getFloat("reader_font_size_sp", 20.5f)
        val migratedSize = if (!prefs.getBoolean("migrated_font_scale_v2", false)) {
            val upgraded = if (rawSavedSize <= 18.5f) 20.5f else rawSavedSize
            prefs.edit()
                .putFloat("reader_font_size_sp", upgraded)
                .putBoolean("migrated_font_scale_v2", true)
                .apply()
            upgraded
        } else {
            rawSavedSize
        }

        return ReaderPreferences(
            appearanceMode = appearance,
            readerFontChoice = ReaderFontChoice.fromId(prefs.getString("reader_font", ReaderFontChoice.LXGW_WENKAI.id)),
            readerFontSizeSp = migratedSize.coerceIn(15f, 30f),
            bionicReadingEnabled = prefs.getBoolean("bionic_reading", false),
            autoFullTextEnabled = prefs.getBoolean("auto_full_text", false),
            markReadOnOpen = prefs.getBoolean("mark_read_on_open", true),
            markReadOnScroll = prefs.getBoolean("mark_read_on_scroll", false),
            syncChangedContent = prefs.getBoolean("sync_changed_content", true),
            useMinifluxFetchContent = prefs.getBoolean("use_miniflux_fetch_content", true),
            swipeRightAction = SwipeAction.fromId(prefs.getString("swipe_right", SwipeAction.TOGGLE_READ.id)),
            swipeLeftAction = SwipeAction.fromId(prefs.getString("swipe_left", SwipeAction.TOGGLE_STAR.id)),
            syncIntervalMinutes = prefs.getInt("sync_interval_min", 30)
        )
    }

    fun update(transform: (ReaderPreferences) -> ReaderPreferences) {
        val next = transform(_state.value)
        prefs.edit()
            .putString("appearance", next.appearanceMode.name)
            .putString("reader_font", next.readerFontChoice.id)
            .putFloat("reader_font_size_sp", next.readerFontSizeSp.coerceIn(15f, 30f))
            .putBoolean("bionic_reading", next.bionicReadingEnabled)
            .putBoolean("auto_full_text", next.autoFullTextEnabled)
            .putBoolean("mark_read_on_open", next.markReadOnOpen)
            .putBoolean("mark_read_on_scroll", next.markReadOnScroll)
            .putBoolean("sync_changed_content", next.syncChangedContent)
            .putBoolean("use_miniflux_fetch_content", next.useMinifluxFetchContent)
            .putString("swipe_right", next.swipeRightAction.id)
            .putString("swipe_left", next.swipeLeftAction.id)
            .putInt("sync_interval_min", next.syncIntervalMinutes)
            .apply()
        _state.value = next
    }
}
