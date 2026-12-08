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

        return ReaderPreferences(
            appearanceMode = appearance,
            readerFontChoice = ReaderFontChoice.fromId(prefs.getString("reader_font", ReaderFontChoice.LXGW_WENKAI.id)),
            readerFontSizeSp = prefs.getFloat("reader_font_size_sp", 17.5f).coerceIn(13f, 24f),
            bionicReadingEnabled = prefs.getBoolean("bionic_reading", false),
            autoFullTextEnabled = prefs.getBoolean("auto_full_text", false),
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
            .putFloat("reader_font_size_sp", next.readerFontSizeSp.coerceIn(13f, 24f))
            .putBoolean("bionic_reading", next.bionicReadingEnabled)
            .putBoolean("auto_full_text", next.autoFullTextEnabled)
            .putBoolean("sync_changed_content", next.syncChangedContent)
            .putBoolean("use_miniflux_fetch_content", next.useMinifluxFetchContent)
            .putString("swipe_right", next.swipeRightAction.id)
            .putString("swipe_left", next.swipeLeftAction.id)
            .putInt("sync_interval_min", next.syncIntervalMinutes)
            .apply()
        _state.value = next
    }
}
