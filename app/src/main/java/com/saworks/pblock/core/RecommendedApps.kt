package com.saworks.pblock.core

/**
 * Opt-in suggestions for the own app list: browsers (which can bypass the DNS filter with their own secure DNS / VPN)
 * and social apps with adult content. Nothing is preselected; separate from the challenge's fixed list
 * (BlockerAccessibilityService.BLOCKED_APPS) and never overlapping [AppSafety.NEVER_BLOCK]. Pure Kotlin, unit-tested.
 */
object RecommendedApps {
    enum class Group { BROWSERS, SOCIAL }

    val BROWSERS: Map<String, String> = linkedMapOf(
        "com.android.chrome" to "Chrome",
        "org.mozilla.firefox" to "Firefox",
        "org.mozilla.focus" to "Firefox Focus",
        "com.microsoft.emmx" to "Edge",
        "com.opera.browser" to "Opera",
        "com.opera.mini.native" to "Opera Mini",
        "com.opera.gx" to "Opera GX",
        "com.sec.android.app.sbrowser" to "Samsung Internet",
        "com.duckduckgo.mobile.android" to "DuckDuckGo",
        "com.vivaldi.browser" to "Vivaldi",
        "com.kiwibrowser.browser" to "Kiwi",
        "com.yandex.browser" to "Yandex Browser",
        "com.UCMobile.intl" to "UC Browser",
        "org.torproject.torbrowser" to "Tor Browser",
        "com.ecosia.android" to "Ecosia",
        "mark.via.gp" to "Via",
    )

    val SOCIAL: Map<String, String> = linkedMapOf(
        "com.reddit.frontpage" to "Reddit",
        "com.instagram.android" to "Instagram",
        "com.instagram.barcelona" to "Threads",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.ss.android.ugc.trill" to "TikTok",
        "com.snapchat.android" to "Snapchat",
        "com.tumblr" to "Tumblr",
        "com.discord" to "Discord",
        "com.facebook.katana" to "Facebook",
        "com.pinterest" to "Pinterest",
        "com.google.android.youtube" to "YouTube",
        "xyz.blueskyweb.app" to "Bluesky",
        "org.joinmastodon.android" to "Mastodon",
        "com.vkontakte.android" to "VK",
    )

    fun group(g: Group): Map<String, String> = when (g) {
        Group.BROWSERS -> BROWSERS
        Group.SOCIAL -> SOCIAL
    }

    fun groupOf(pkg: String): Group? = when (pkg) {
        in BROWSERS -> Group.BROWSERS
        in SOCIAL -> Group.SOCIAL
        else -> null
    }

    val ALL: Set<String> get() = BROWSERS.keys + SOCIAL.keys

    /**
     * The suggestions to offer: installed (launcher) apps only, never a never-blockable app, never one already on the
     * list. Ordered by group, then as listed.
     */
    fun offer(installed: Set<String>, alreadyChosen: Set<String>, defaultDialer: String? = null): List<String> =
        (BROWSERS.keys + SOCIAL.keys).filter {
            it in installed && it !in alreadyChosen && !AppSafety.neverBlock(it, defaultDialer)
        }
}
