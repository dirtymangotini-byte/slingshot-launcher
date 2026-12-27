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
package app.lawnchair.slingshot.categories

/** How the app drawer groups apps. */
enum class DrawerGrouping(val id: String) {
    /** One flat A to Z list. This is the default. */
    FLAT("flat"),

    /** Section headers with each category's apps below. */
    SECTIONS("sections"),

    /** A category bar at the top; one category is shown at a time. */
    PAGES("pages"),
    ;

    companion object {
        fun fromId(id: String?): DrawerGrouping =
            entries.firstOrNull { it.id == id } ?: FLAT
    }
}

/** One sort setting for every list in the drawer and inside each category. */
enum class CategorySort(val id: String) {
    NAME("name"),
    MOST_USED("most_used"),
    RECENTLY_INSTALLED("recently_installed"),
    RECENTLY_USED("recently_used"),
    CUSTOM("custom"),
    ;

    companion object {
        fun fromId(id: String?): CategorySort =
            entries.firstOrNull { it.id == id } ?: NAME
    }
}

/** One section of the drawer: a category id with its apps in display order. */
data class CategorySection<T>(
    val categoryId: String,
    val apps: List<T>,
)

/**
 * Local category rules. No network, no account and no server: the Android category and a
 * built-in package list give the suggestion, and a user choice always wins.
 */
object AppCategories {

    const val COMMUNICATION = "communication"
    const val MEDIA = "media"
    const val GAMES = "games"
    const val TOOLS = "tools"
    const val SHOPPING = "shopping"
    const val NEWS = "news"
    const val TRAVEL = "travel"
    const val HEALTH = "health"
    const val FINANCE = "finance"
    const val FOOD = "food"
    const val WORK = "work"
    const val OTHER = "other"

    /** Special id for the category bar's "All apps" entry. Never stored per app. */
    const val ALL = "all"

    /** Built-in categories in the default order. */
    val BUILT_IN_ORDER: List<String> = listOf(
        COMMUNICATION,
        MEDIA,
        GAMES,
        TOOLS,
        SHOPPING,
        NEWS,
        TRAVEL,
        HEALTH,
        FINANCE,
        FOOD,
        WORK,
        OTHER,
    )

    fun isBuiltIn(categoryId: String): Boolean = categoryId in BUILT_IN_ORDER

    /** Packages with a known category. Exact package names win over every rule below. */
    private val PACKAGE_CATEGORY: Map<String, String> = buildMap {
        // Communication
        listOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.facebook.orca",
            "org.thoughtcrime.securesms", "com.google.android.apps.messaging", "com.samsung.android.messaging",
            "com.android.mms", "com.microsoft.teams", "us.zoom.videomeetings", "com.skype.raider",
            "com.viber.voip", "com.discord", "com.snapchat.android", "com.instagram.android",
            "com.facebook.katana", "com.facebook.lite", "com.twitter.android", "com.x.android",
            "com.reddit.frontpage", "com.google.android.gm", "com.microsoft.office.outlook",
            "com.yahoo.mobile.client.android.mail", "com.samsung.android.email.provider",
            "com.google.android.apps.wellbeing", "com.android.dialer", "com.google.android.dialer",
            "com.samsung.android.dialer", "com.android.contacts", "com.google.android.contacts",
            "com.google.android.apps.phone", "com.google.android.googlequicksearchbox",
        ).forEach { put(it, COMMUNICATION) }

        // Media
        listOf(
            "com.google.android.youtube", "com.google.android.apps.youtube.music", "com.spotify.music",
            "com.netflix.mediaclient", "com.disney.disneyplus", "com.amazon.avod.thirdpartyclient",
            "com.primevideo", "com.hulu.plus", "tv.twitch.android.app", "com.zhiliaoapp.musically",
            "com.instagram.android.business", "com.google.android.apps.photos",
            "com.google.android.apps.youtube.kids", "com.apple.android.music", "com.soundcloud.android",
            "com.deezer.android.app", "com.pandora.android", "com.google.android.videos",
            "com.mxtech.videoplayer.ad", "org.videolan.vlc", "com.plexapp.android",
            "com.android.camera2", "com.google.android.GoogleCamera", "com.sec.android.app.camera",
            "com.google.android.apps.mediashell", "com.sec.android.gallery3d",
            "com.miui.gallery", "com.coloros.gallery3d", "com.oneplus.gallery",
            "com.android.gallery3d", "com.google.android.apps.podcasts", "com.google.android.apps.fitness",
        ).forEach { put(it, MEDIA) }

        // Games
        listOf(
            "com.king.candycrushsaga", "com.king.candycrushsodasaga", "com.king.farmheroessaga",
            "com.supercell.clashofclans", "com.supercell.clashroyale", "com.supercell.brawlstars",
            "com.mojang.minecraftpe", "com.roblox.client", "com.epicgames.fortnite",
            "com.tencent.ig", "com.pubg.imobile", "com.gameloft.android.ANMP.GloftA8HM",
            "com.ea.game.pvz2_row", "com.ea.gp.fifamobile", "com.innersloth.spacemafia",
            "com.rockstargames.gtasa", "com.rockstargames.gtav", "com.nianticlabs.pokemongo",
            "com.mojang.minecraftpe.demo", "com.chess", "com.playrix.homescapes",
            "com.playrix.gardenscapes", "com.socialpoint.DragonCity", "com.lilithgame.hgame.gp",
        ).forEach { put(it, GAMES) }

        // Tools
        listOf(
            "com.android.settings", "com.android.systemui", "com.google.android.apps.nbu.files",
            "com.android.documentsui", "com.google.android.calculator", "com.android.calculator2",
            "com.android.deskclock", "com.google.android.deskclock", "com.sec.android.app.clockpackage",
            "com.google.android.apps.tachyon", "com.google.android.apps.authenticator2",
            "com.google.android.apps.safetyhub", "com.google.android.apps.wallpaper",
            "com.google.android.apps.docs", "com.google.android.apps.tasks",
            "com.google.android.apps.notes", "com.google.android.keep", "com.google.android.calendar",
            "com.samsung.android.calendar", "com.samsung.android.app.notes",
            "com.evernote", "com.todoist", "com.google.android.apps.translate",
            "com.google.android.inputmethod.latin", "com.android.chrome", "com.chrome.beta",
            "org.mozilla.firefox", "com.brave.browser", "com.microsoft.emmx", "com.opera.browser",
            "com.kiwibrowser.browser", "com.android.vending", "com.google.android.apps.wellbeing.tools",
            "com.google.android.apps.seekh", "com.google.android.apps.maps.go",
            "com.samsung.android.app.tips", "com.miui.securitycenter", "com.google.android.apps.nexuslauncher",
        ).forEach { put(it, TOOLS) }

        // Shopping
        listOf(
            "com.amazon.mShop.android.shopping", "com.amazon.mshop.android.shopping",
            "com.ebay.mobile", "com.alibaba.aliexpresshd", "com.taobao.taobao",
            "com.temu.temushopping", "com.shein.shein", "com.wish.android", "com.etsy.android",
            "com.contextlogic.wish", "com.argos.android", "com.jd.jdlite", "com.rakuten.android",
            "com.zalando.android", "com.asos.app", "com.ebay.kleinanzeigen", "com.mercari.android",
        ).forEach { put(it, SHOPPING) }

        // News
        listOf(
            "com.bbc.news", "bbc.mobile.news.uk", "com.guardian", "com.theguardian.android",
            "com.nineft.news", "com.sky.news", "com.reuters.android", "com.google.android.apps.magazines",
            "com.google.android.apps.reader", "flipboard.app", "com.medium.reader",
            "com.linkedin.android.pulse", "com.nytimes.android", "com.washingtonpost.android",
            "com.instagram.barcelona", "com.thetimes.thetimes", "com.telegraph.android",
            "com.economist.lamarr", "com.ft.news", "com.ap.news", "com.morningbrew.android",
        ).forEach { put(it, NEWS) }

        // Travel
        listOf(
            "com.google.android.apps.maps", "com.waze", "com.ubercab", "com.ubercab.eats",
            "com.bolt.deliveryclient", "com.booking", "com.airbnb.android", "com.expedia.bookings",
            "com.tripadvisor.tripadvisor", "com.tripit", "com.skyscanner.gg", "com.easyjet.easyjet",
            "com.ryanair.cheapflights", "com.booking.trainline", "com.citymapper.app",
            "com.trainline.trains", "com.nationalrail.android", "com.northern.app",
            "com.lufthansa.android.lufthansa", "com.klm.mobile.android", "com.britishairways.mobile",
        ).forEach { put(it, TRAVEL) }

        // Health
        listOf(
            "com.fitbit.FitbitMobile", "com.strava", "com.myfitnesspal.android",
            "com.google.android.apps.fitness", "com.samsung.android.app.shealth",
            "com.samsung.android.app.shealth.wearable", "com.garmin.android.apps.connectmobile",
            "com.peloton.app", "com.happify.happifyinc", "com.headspace.android",
            "com.calm.android", "com.sleepasandroid.sleep", "com.rovio.baba",
            "com.getsomeheadspace.android", "com.medisafe.android.client", "com.babylon",
            "com.pushdoctor.pushdoctor", "com.nhs.app", "com.everwell.nhsapp",
        ).forEach { put(it, HEALTH) }

        // Finance
        listOf(
            "com.revolut.revolut", "com.monzo.android", "com.barclays.android.mybarclays",
            "uk.co.hsbc.hsbcukmobilebanking", "com.lloydsbank.mobile", "com.grppl.app.natwest.mobile",
            "com.grppl.app.rbs.mobile", "com.santander.mobile", "com.starlingbank.android",
            "com.paypal.android.p2pmobile", "com.google.android.apps.nbu.paisa.user",
            "com.venmo", "com.squareup.cash", "com.coinbase.android", "com.robinhood.android",
            "com.fidelity.mobile", "com.ml.gbm", "com.halifax.mobile", "com.virginmoney.uk.mobile",
            "com.americanexpress.android.acctsvcs.uk", "com.mastercard.mobilebanking",
            "com.freeagent", "com.xero.mobile", "com.bbva.bbvacontigo", "com.db.pwclive",
            "com.paypoint",
        ).forEach { put(it, FINANCE) }

        // Food
        listOf(
            "com.deliveroo.orderapp", "com.ubercab.eats", "com.justeat.app.uk",
            "com.dominos.android", "com.dominos.uk", "com.justaddcheese.app",
            "com.aldi.app", "com.iceland.app", "com.tesco.android", "uk.co.sainsburys.app",
            "com.asda.android", "com.morrisons.mobile", "com.waitrose.app",
            "com.coop.food", "com.lidl.app", "com.kfc.android", "com.mcdonalds.app",
            "com.mcdonalds.mobileapp", "com.burgerking", "com.starbucks.mobilecard",
            "com.costa.app", "com.allrecipes.app", "com.nestle.nescafe",
            "com.hellofresh.app", "com.gousto.app", "com.foodhub.app", "com.wagamama.app",
        ).forEach { put(it, FOOD) }

        // Work
        listOf(
            "com.slack", "com.microsoft.office.officehubrow", "com.microsoft.office.word",
            "com.microsoft.office.excel", "com.microsoft.office.powerpoint",
            "com.android.notes", "com.linkedin.android", "com.asana.app", "com.trello",
            "com.atlassian.android.jira.core", "com.notion.id", "com.notion.android",
            "com.evernote.android", "com.dropbox.android", "com.google.android.apps.docs.editors.docs",
            "com.google.android.apps.docs.editors.sheets", "com.google.android.apps.docs.editors.slides",
            "com.box.android", "com.microsoft.launcher", "com.salesforce.chatter",
            "com.zoho.crm", "com.monday.mm", "com.figma.android", "com.adobe.creativecloud",
        ).forEach { put(it, WORK) }
    }

    /** Package prefixes for big game publishers. */
    private val GAME_PREFIXES = listOf(
        "com.king.", "com.supercell.", "com.rovio.", "com.gameloft.", "com.ea.gp.",
        "com.ea.game.", "com.zynga.", "com.playrix.", "com.tencent.", "com.netease.",
        "com.mojang.", "com.roblox.", "com.miHoYo.", "com.hypergryph.", "com.kurogame.",
        "com.lilithgame.", "com.igg.", "com.epicgames.", "com.rockstargames.", "com.innersloth.",
    )

    /**
     * Suggests a category for an app. The built-in package list is checked first, then the
     * Android category string, then simple words in the package name, then Other.
     */
    fun suggest(packageName: String, androidCategory: String? = null): String {
        val pkg = packageName.trim().lowercase()
        PACKAGE_CATEGORY[pkg]?.let { return it }
        if (GAME_PREFIXES.any { pkg.startsWith(it) }) return GAMES

        val cat = androidCategory?.uppercase().orEmpty()
        if (cat.isNotEmpty()) {
            categoryFromAndroid(cat)?.let { return it }
        }

        val words = pkg.split('.', '_', '-')
        fun has(vararg parts: String) = parts.any { part ->
            words.any { word -> word == part || word.startsWith(part) || word.endsWith(part) }
        }
        when {
            has("game", "games", "chess", "puzzle", "arcade") -> return GAMES
            has("mail", "chat", "messg", "message", "sms", "phone", "dialer", "call", "contacts", "whatsapp", "telegram", "signal", "discord") -> return COMMUNICATION
            has("news", "press", "times", "herald", "bbc", "guardian", "reuters", "reader", "magazine") -> return NEWS
            has("bank", "banking", "pay", "wallet", "finance", "money", "invest", "credit", "revolut", "monzo") -> return FINANCE
            has("shop", "store", "market", "shop", "amazon", "ebay", "cart", "buy", "mall") -> return SHOPPING
            has("food", "eat", "recipe", "cook", "delivery", "restaurant", "pizza", "coffee", "grocery", "tesco", "justeat", "deliveroo") -> return FOOD
            has("travel", "flight", "fly", "hotel", "maps", "map", "navigation", "taxi", "ride", "uber", "train", "rail", "bus", "airbnb", "booking", "trip") -> return TRAVEL
            has("fit", "health", "gym", "run", "workout", "steps", "sleep", "meditat", "doctor", "nhs", "pharmacy", "strava", "pulse") -> return HEALTH
            has("work", "office", "docs", "sheet", "slides", "slack", "teams", "zoom", "meet", "drive", "dropbox", "notion", "jira", "trello", "calendar", "todo", "task", "business", "linkedin") -> return WORK
            has("music", "video", "movie", "photo", "camera", "gallery", "tv", "radio", "podcast", "player", "stream", "tube", "film", "tiktok", "spotify", "netflix") -> return MEDIA
            has("calc", "clock", "alarm", "timer", "weather", "file", "tool", "setting", "keyboard", "browser", "chrome", "firefox", "scanner", "flashlight", "compass", "record", "translate", "notes", "utility") -> return TOOLS
        }
        return OTHER
    }

    /** Maps an Android launcher category string (e.g. android.intent.category.APP_GAMES). */
    private fun categoryFromAndroid(cat: String): String? {
        fun has(vararg parts: String) = parts.any { cat.contains(it) }
        return when {
            has("GAME") -> GAMES
            has("MAPS", "TRAVEL", "NAVIGATION") -> TRAVEL
            has("NEWS", "MAGAZINE") -> NEWS
            has("SHOPPING", "MARKET") -> SHOPPING
            has("FINANCE", "BANK") -> FINANCE
            has("HEALTH", "FITNESS") -> HEALTH
            has("FOOD", "RECIPE", "RESTAURANT") -> FOOD
            has("WORK", "PRODUCTIVITY", "OFFICE", "DOCUMENT", "CALENDAR") -> WORK
            has("SOCIAL", "COMMUNICATION", "CONTACTS", "PHONE", "MESSAGING", "EMAIL", "SMS") -> COMMUNICATION
            has("VIDEO", "AUDIO", "MUSIC", "IMAGE", "PHOTO", "CAMERA", "GALLERY", "MEDIA", "MOVIE", "TV") -> MEDIA
            has("TOOL", "UTILITY", "SETTINGS", "FILE", "WEATHER", "CLOCK", "CALCULATOR", "BROWSER", "WEB") -> TOOLS
            else -> null
        }
    }

    /** User choice wins; otherwise the suggestion is used. */
    fun categoryFor(packageName: String, androidCategory: String?, override: String?): String {
        if (!override.isNullOrBlank()) return override
        return suggest(packageName, androidCategory)
    }

    /**
     * Groups apps by category in the user's category order. Apps keep the order they arrive in,
     * so sort the list first with [sortApps]. Empty categories are left out. An app whose
     * category id is unknown (for example a removed user category) goes to Other.
     */
    fun <T> groupAppsByCategory(
        apps: List<T>,
        categoryOrder: List<String>,
        keyOf: (T) -> String,
        packageOf: (T) -> String,
        androidCategoryOf: (T) -> String?,
        overrides: Map<String, String>,
    ): List<CategorySection<T>> {
        val known = categoryOrder.toSet()
        val buckets = LinkedHashMap<String, MutableList<T>>()
        categoryOrder.forEach { buckets[it] = ArrayList() }
        for (app in apps) {
            val chosen = categoryFor(packageOf(app), androidCategoryOf(app), overrides[keyOf(app)])
            val id = when {
                chosen in known -> chosen
                OTHER in known -> OTHER
                else -> OTHER
            }
            buckets.getOrPut(id) { ArrayList() }.add(app)
        }
        return buckets.mapNotNull { (id, list) ->
            if (list.isEmpty()) null else CategorySection(id, list)
        }
    }

    /**
     * Sorts a list of apps with one of the four drawer orders. Ties go to the app name (A to Z)
     * and then the key, so the order is always stable.
     */
    fun <T> sortApps(
        apps: List<T>,
        sort: CategorySort,
        keyOf: (T) -> String,
        labelOf: (T) -> String,
        installTimeOf: (T) -> Long = { 0L },
        usageCounts: Map<String, Int> = emptyMap(),
        lastUsed: Map<String, Long> = emptyMap(),
    ): List<T> {
        if (apps.size < 2) return apps.toList()
        val byName = compareBy<T> { labelOf(it).lowercase() }.thenBy { labelOf(it) }.thenBy { keyOf(it) }
        val comparator: Comparator<T> = when (sort) {
            CategorySort.NAME -> byName
            CategorySort.MOST_USED -> compareByDescending<T> { usageCounts[keyOf(it)] ?: 0 }.then(byName)
            CategorySort.RECENTLY_INSTALLED -> compareByDescending<T> { installTimeOf(it) }.then(byName)
            CategorySort.RECENTLY_USED -> compareByDescending<T> { lastUsed[keyOf(it)] ?: 0L }.then(byName)
            CategorySort.CUSTOM -> byName
        }
        return apps.sortedWith(comparator)
    }
}
