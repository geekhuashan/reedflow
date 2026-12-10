package app.huashan.reedflow.data

import android.content.Context
import app.huashan.reedflow.model.ArticleSortOrder
import app.huashan.reedflow.model.ReaderPreferences
import app.huashan.reedflow.model.ReadwiseSaveLocation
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

        val hasCustomSizeFlag = prefs.contains("use_default_font_size")
        val useDefaultSize = if (hasCustomSizeFlag) {
            prefs.getBoolean("use_default_font_size", true)
        } else {
            kotlin.math.abs(migratedSize - ReaderPreferences.DEFAULT_FONT_SIZE_SP) < 0.2f
        }

        val storedFontId = prefs.getString("reader_font", null)
        val readerFontId = if (!prefs.getBoolean("reader_source_han_default", false)) {
            val migrated = if (storedFontId == ReaderFontChoice.LXGW_WENKAI.id) null else storedFontId
            prefs.edit().putString("reader_font", migrated).putBoolean("reader_source_han_default", true).apply()
            migrated
        } else {
            storedFontId
        }
        return ReaderPreferences(
            appearanceMode = appearance,
            readerFontChoice = ReaderFontChoice.fromId(readerFontId),
            readerLatinFontChoice = ReaderFontChoice.latinFromId(prefs.getString("reader_latin_font", null)),
            readerImportedCjkFontId = prefs.getString("reader_imported_cjk_font", null),
            readerImportedLatinFontId = prefs.getString("reader_imported_latin_font", null),
            readerBodyBold = prefs.getBoolean("reader_body_bold", false),
            readerBodyItalic = prefs.getBoolean("reader_body_italic", false),
            readerFontSizeSp = migratedSize.coerceIn(14f, 30f),
            useDefaultFontSize = useDefaultSize,
            readerLineSpacing = prefs.getFloat("reader_line_spacing", ReaderPreferences.DEFAULT_LINE_SPACING).coerceIn(1.2f, 2.2f),
            autoHideReaderBars = prefs.getBoolean("auto_hide_reader_bars", true),
            coloredLinks = prefs.getBoolean("colored_links", false),
            increaseContrast = prefs.getBoolean("increase_contrast", true),
            useSystemFontForTitle = prefs.getBoolean("use_system_font_for_title", false),
            readerTitleScale = prefs.getFloat("reader_title_scale", ReaderPreferences.DEFAULT_TITLE_SCALE).coerceIn(1.1f, 2.3f),
            readerTitleBold = prefs.getBoolean("reader_title_bold", true),
            readerTitleUppercase = prefs.getBoolean("reader_title_uppercase", false),
            readerTitleCentered = prefs.getBoolean("reader_title_centered", false),
            listTitleBold = prefs.getBoolean("list_title_bold", true),
            bionicReadingEnabled = prefs.getBoolean("bionic_reading", false),
            autoFullTextEnabled = prefs.getBoolean("auto_full_text", false),
            articleSortOrder = ArticleSortOrder.fromId(prefs.getString("article_sort_order", ArticleSortOrder.NEWEST_FIRST.id)),
            markReadOnOpen = prefs.getBoolean("mark_read_on_open", true),
            markReadOnScroll = prefs.getBoolean("mark_read_on_scroll", false),
            syncChangedContent = prefs.getBoolean("sync_changed_content", true),
            useMinifluxFetchContent = prefs.getBoolean("use_miniflux_fetch_content", true),
            autoSaveStarToReadwise = prefs.getBoolean("auto_save_star_to_readwise", true),
            readwiseSaveLocation = ReadwiseSaveLocation.fromApiValue(prefs.getString("readwise_save_location", ReadwiseSaveLocation.LATER.apiValue)),
            archiveReadwiseOnMarkRead = prefs.getBoolean("archive_readwise_on_mark_read", false),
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
            .putString("reader_latin_font", next.readerLatinFontChoice?.id)
            .putString("reader_imported_cjk_font", next.readerImportedCjkFontId)
            .putString("reader_imported_latin_font", next.readerImportedLatinFontId)
            .putBoolean("reader_body_bold", next.readerBodyBold)
            .putBoolean("reader_body_italic", next.readerBodyItalic)
            .putFloat("reader_font_size_sp", next.readerFontSizeSp.coerceIn(14f, 30f))
            .putBoolean("use_default_font_size", next.useDefaultFontSize)
            .putFloat("reader_line_spacing", next.readerLineSpacing.coerceIn(1.2f, 2.2f))
            .putBoolean("auto_hide_reader_bars", next.autoHideReaderBars)
            .putBoolean("colored_links", next.coloredLinks)
            .putBoolean("increase_contrast", next.increaseContrast)
            .putBoolean("use_system_font_for_title", next.useSystemFontForTitle)
            .putFloat("reader_title_scale", next.readerTitleScale.coerceIn(1.1f, 2.3f))
            .putBoolean("reader_title_bold", next.readerTitleBold)
            .putBoolean("reader_title_uppercase", next.readerTitleUppercase)
            .putBoolean("reader_title_centered", next.readerTitleCentered)
            .putBoolean("list_title_bold", next.listTitleBold)
            .putBoolean("bionic_reading", next.bionicReadingEnabled)
            .putBoolean("auto_full_text", next.autoFullTextEnabled)
            .putString("article_sort_order", next.articleSortOrder.id)
            .putBoolean("mark_read_on_open", next.markReadOnOpen)
            .putBoolean("mark_read_on_scroll", next.markReadOnScroll)
            .putBoolean("sync_changed_content", next.syncChangedContent)
            .putBoolean("use_miniflux_fetch_content", next.useMinifluxFetchContent)
            .putBoolean("auto_save_star_to_readwise", next.autoSaveStarToReadwise)
            .putString("readwise_save_location", next.readwiseSaveLocation.apiValue)
            .putBoolean("archive_readwise_on_mark_read", next.archiveReadwiseOnMarkRead)
            .putString("swipe_right", next.swipeRightAction.id)
            .putString("swipe_left", next.swipeLeftAction.id)
            .putInt("sync_interval_min", next.syncIntervalMinutes)
            .apply()
        _state.value = next
    }
}
