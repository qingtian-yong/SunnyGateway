package com.gggateway.gateway

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SunnyUpdatesTest {
    private fun release(v: String) = """{"tag_name":"v$v","draft":false,"prerelease":false,
        "assets":[{"name":"SunnyGateway-$v.apk","size":100,"state":"uploaded"}]}"""

    @Test fun autoCheckHandlesFirstLaunchCooldownAndClockChanges() {
        val now = 1_800_000_000_000L
        assertEquals(true, SunnyUpdates.due(0L, now))
        assertEquals(false, SunnyUpdates.due(now, now + 86_399_999L))
        assertEquals(true, SunnyUpdates.due(now, now + 86_400_000L))
        assertEquals(true, SunnyUpdates.due(now, now - 1L))
    }

    @Test fun releaseAndDevBuildsCompareAgainstStableApks() {
        val list = "[${release("1.5")},${release("1.4")}]"
        assertEquals("1.5", SunnyUpdates.select(list, "1.4")?.version)
        assertNull(SunnyUpdates.select(list, "1.5"))
        assertNull(SunnyUpdates.select(list, "1.5-dev"))
        assertEquals("1.6", SunnyUpdates.select("[${release("1.6")}]", "1.5-dev")?.version)
    }

    @Test fun numericOrderAndFixedProjectLinks() {
        val result = requireNotNull(SunnyUpdates.select("[${release("1.10")},${release("1.9.9")}]", "1.4"))
        assertEquals("1.10", result.version)
        assertEquals("https://github.com/qingtian-yong/SunnyGateway/releases/download/v1.10/SunnyGateway-1.10.apk", result.download)
        assertEquals("https://github.com/qingtian-yong/SunnyGateway/releases/tag/v1.10", result.notes)
    }

    @Test fun currentOrAheadDoesNotOfferDowngrade() {
        assertNull(SunnyUpdates.select("[${release("1.4.0")}]", "1.4"))
        assertNull(SunnyUpdates.select("[${release("1.2")}]", "1.4"))
        assertEquals("1.4.1", SunnyUpdates.select("[${release("1.4.1")}]", "1.4")?.version)
    }

    @Test fun ignoresUnpublishedAndUnusablePackages() {
        val next = release("2.0")
        val list = listOf(next.replaceFirst("false","true"), next.replace("prerelease\":false","prerelease\":true"),
            next.replace("uploaded","starter"), next.replace("100","0"), next.replace(".apk",".zip"),
            release("3.0-rc"), release("1.4")).joinToString(",","[","]")
        assertNull(SunnyUpdates.select(list,"1.4"))
    }

    @Test fun emptyOrUnexpectedResponseIsNotCurrent() {
        for (body in listOf("[]","{}","[{}]")) assertFailsWith<IOException> { SunnyUpdates.select(body,"1.4") }
    }
}
