package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendedAppsTest {
    /** The challenge's fixed list (BlockerAccessibilityService.BLOCKED_APPS) stays separate. */
    private val fixedChallengeList = setOf(
        "com.brave.browser", "com.brave.browser_beta", "com.brave.browser_nightly", "com.twitter.android",
        "com.twitter.android.lite", "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.messenger.beta",
        "org.thunderdog.challegram",
    )

    @Test fun neverOverlapsNeverBlock() {
        assertTrue((RecommendedApps.ALL intersect AppSafety.NEVER_BLOCK).isEmpty())
        RecommendedApps.ALL.forEach { assertTrue(it, !AppSafety.neverBlock(it, null)) }
    }

    @Test fun separateFromFixedChallengeList() {
        assertTrue((RecommendedApps.ALL intersect fixedChallengeList).isEmpty())
    }

    @Test fun groupsAreDisjointAndNotEmpty() {
        assertTrue(RecommendedApps.BROWSERS.isNotEmpty())
        assertTrue(RecommendedApps.SOCIAL.isNotEmpty())
        assertTrue((RecommendedApps.BROWSERS.keys intersect RecommendedApps.SOCIAL.keys).isEmpty())
        assertEquals(RecommendedApps.Group.BROWSERS, RecommendedApps.groupOf("com.android.chrome"))
        assertEquals(RecommendedApps.Group.SOCIAL, RecommendedApps.groupOf("com.reddit.frontpage"))
        assertEquals(null, RecommendedApps.groupOf("com.example.unknown"))
    }

    @Test fun offersOnlyInstalledAndNotYetChosen() {
        val installed = setOf("com.android.chrome", "org.mozilla.firefox", "com.reddit.frontpage", "com.example.game")
        val offer = RecommendedApps.offer(installed, alreadyChosen = setOf("org.mozilla.firefox"))
        assertEquals(listOf("com.android.chrome", "com.reddit.frontpage"), offer) // browsers first, then social
    }

    @Test fun neverOffersTheDefaultDialer() {
        // Even if a recommended package were the default phone app, it is never offered.
        val offer = RecommendedApps.offer(setOf("com.android.chrome"), emptySet(), defaultDialer = "com.android.chrome")
        assertTrue(offer.isEmpty())
    }

    @Test fun nothingInstalledNothingOffered() {
        assertTrue(RecommendedApps.offer(emptySet(), emptySet()).isEmpty())
    }
}
