package app.lawnchair.search.algorithms.engine

import android.content.pm.ShortcutInfo
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.lawnchair.search.algorithms.data.ContactInfo
import app.lawnchair.search.algorithms.data.IFileInfo
import app.lawnchair.search.algorithms.data.RecentKeyword
import app.lawnchair.search.algorithms.data.SettingInfo
import com.android.launcher3.model.data.AppInfo

/**
 * A clean, type-safe, internal representation of any possible search result.
 * This is the "domain model" for the search engine. It has no knowledge of the UI.
 */
sealed interface SearchResult {
    data class App(val data: AppInfo) : SearchResult
    data class Contact(val data: ContactInfo) : SearchResult
    data class File(val data: IFileInfo) : SearchResult
    data class Setting(val data: SettingInfo) : SearchResult
    data class Shortcut(val data: ShortcutInfo) : SearchResult
    data class WebSuggestion(val suggestion: String, val provider: String) : SearchResult
    data class PlaySuggestion(val suggestion: String) : SearchResult
    data class History(val data: RecentKeyword) : SearchResult
    data class Calculation(val data: app.lawnchair.search.algorithms.data.Calculation) : SearchResult
    sealed interface Action : SearchResult {
        data class MarketSearch(val query: String) : Action
        data class WebSearch(
            val query: String,
            val providerName: String,
            val searchUrl: String,
            @DrawableRes val providerIconRes: Int,
            val tintIcon: Boolean = false,
            val playStore: Boolean = false,
        ) : Action
        data class EmptyState(
            @StringRes val titleRes: Int,
            @StringRes val subtitleRes: Int,
        ) : Action

        /** A typed action (message, play, call) or its plain disabled reason. */
        data class ActionCommand(
            val id: String,
            @StringRes val titleRes: Int,
            val titleArgs: List<String> = emptyList(),
            @StringRes val subtitleRes: Int,
            val subtitleArgs: List<String> = emptyList(),
            val intent: app.lawnchair.slingshot.search.ActionIntentSpec?,
            val enabled: Boolean,
            @DrawableRes val iconRes: Int,
        ) : Action

        data object SearchSettings : Action
    }
}
