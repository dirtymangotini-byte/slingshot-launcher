/*
 * Copyright 2026 Slingshot contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package app.lawnchair.backup

import app.lawnchair.slingshot.categories.DrawerGroupsCodec
import app.lawnchair.slingshot.home.FreePlacementCodec
import app.lawnchair.slingshot.home.IconGroupCodec
import app.lawnchair.slingshot.settings.SmallWinsSettings
import app.lawnchair.slingshot.stack.WidgetStackCodec
import app.lawnchair.usage.PredictionRuleCodec

/**
 * Plain summary of what a backup file holds, for the preview shown before restore.
 *
 * A null count means "not known from this file" (for example an older backup with no readable
 * stack or rule entry, or a database that could not be read). The UI must show that honestly,
 * not as zero. This class uses no Android types so it can be tested on the JVM.
 */
data class BackupPreview(
    val appVersion: String? = null,
    val pages: Int? = null,
    val homeItems: Int? = null,
    val folders: Int? = null,
    val iconGroups: Int? = null,
    val widgetStacks: Int? = null,
    val stackPages: Int? = null,
    val shortcuts: Int? = null,
    val freePlaced: Int? = null,
    val predictionRules: Int? = null,
    val drawerGroups: Int? = null,
    val settingsFiles: Int? = null,
    val hasWallpaper: Boolean = false,
    val hasScreenshot: Boolean = false,
    /** True when the launcher database in the backup gave item counts. */
    val layoutCountsAvailable: Boolean = false,
) {
    /** Fills missing counts in this preview from readable entries in the archive. */
    fun mergeReadable(readable: BackupPreview): BackupPreview = copy(
        iconGroups = iconGroups ?: readable.iconGroups,
        widgetStacks = widgetStacks ?: readable.widgetStacks,
        stackPages = stackPages ?: readable.stackPages,
        freePlaced = freePlaced ?: readable.freePlaced,
        predictionRules = predictionRules ?: readable.predictionRules,
        drawerGroups = drawerGroups ?: readable.drawerGroups,
        settingsFiles = settingsFiles ?: readable.settingsFiles,
        hasWallpaper = hasWallpaper || readable.hasWallpaper,
        hasScreenshot = hasScreenshot || readable.hasScreenshot,
    )

    companion object {
        const val PREFS_FILE_NAME = "com.android.launcher3.prefs.xml"
        const val PREFS_DB_FILE_NAME = "preferences"
        const val PREFS_DATASTORE_FILE_NAME = "preferences.preferences_pb"

        /**
         * Settings files backed up with the home layout. Learned prediction data
         * (`slingshot_usage.xml`), saved article text (`slingshot_news_articles.xml`) and the
         * crash notification flag are on-phone data, not settings, and are left out on purpose.
         */
        val SETTINGS_FILE_NAMES: Set<String> = setOf(
            PREFS_FILE_NAME,
            PREFS_DB_FILE_NAME,
            PREFS_DATASTORE_FILE_NAME,
            "slingshot_groups.xml",
            "slingshot_app_categories.xml",
            "slingshot_drawer_tabs.xml",
            "slingshot_news.xml",
            "slingshot_combo.xml",
            "slingshot_subgrid.xml",
            "slingshot_dock_search.xml",
            "slingshot_small_wins.xml",
            "slingshot_prefs.xml",
            "slingshot_free_placement.xml",
            "slingshot_integrations.xml",
            "slingshot_live_cards.xml",
            "slingshot_perf.xml",
            "slingshot_help.xml",
        )

        val EXCLUDED_PREFS_NAMES: Set<String> = setOf(
            "slingshot_usage.xml",
            "slingshot_news_articles.xml",
            "slingshot_crash_notify.xml",
            "slingshot_feedback.xml",
            "slingshot_message_stash.xml",
            "slingshot_bug_captures.xml",
            "slingshot_bug_pending.xml",
            "slingshot_bug_token.xml",
            "slingshot_rule_signals.xml",
        )

        /** True when an archive entry name is one of Slingshot's settings files. */
        fun isSettingsEntry(name: String): Boolean {
            if (name in SETTINGS_FILE_NAMES) return true
            return name.startsWith("slingshot_") &&
                name.endsWith(".xml") &&
                name !in EXCLUDED_PREFS_NAMES
        }

        /**
         * Builds a preview from the readable JSON entries of a `.slingshotbackup` archive.
         * Broken or missing entries give null counts and never throw.
         */
        fun fromReadable(
            stacksJson: String? = null,
            groupsJson: String? = null,
            rulesJson: String? = null,
            freePlacementJson: String? = null,
            smallWinsJson: String? = null,
            drawerGroupsJson: String? = null,
        ): BackupPreview {
            val stacks = stacksJson?.let { WidgetStackCodec.decode(it) }
            val groups = groupsJson?.let { IconGroupCodec.decode(it) }
            val rules = PredictionRuleCodec.decodeBackupEntry(rulesJson)
            val customRules = PredictionRuleCodec.decodeAutomationBackupEntry(rulesJson)
            val free = freePlacementJson?.let { FreePlacementCodec.decode(it) }
            val drawerGroups = DrawerGroupsCodec.groupCount(drawerGroupsJson)
            return BackupPreview(
                iconGroups = groups?.size,
                widgetStacks = stacks?.size,
                stackPages = stacks?.sumOf { it.pages.size },
                freePlaced = free?.size,
                predictionRules = if (rules == null) customRules?.size else (rules.size + (customRules?.size ?: 0)),
                drawerGroups = drawerGroups,
                // small_wins is a setting file too, so it only tells us settings are present.
                settingsFiles = if (smallWinsJson != null) 1 else null,
            )
        }
    }
}
