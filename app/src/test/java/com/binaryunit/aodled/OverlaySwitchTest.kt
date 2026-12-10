package com.binaryunit.aodled

import com.binaryunit.aodled.service.withService
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlaySwitchTest {
    private val ours = "com.binaryunit.aodled/com.binaryunit.aodled.service.OverlayService"
    private val talkBack = "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService"

    @Test fun `on adds ours to an empty or missing setting`() {
        assertEquals(ours, withService(null, ours, true))
        assertEquals(ours, withService("", ours, true))
    }

    @Test fun `on keeps other services first and adds ours once`() {
        assertEquals("$talkBack:$ours", withService(talkBack, ours, true))
        assertEquals("$talkBack:$ours", withService("$talkBack:$ours", ours, true))
        assertEquals("$talkBack:$ours", withService("$ours:$talkBack", ours, true))
    }

    @Test fun `off removes only ours`() {
        assertEquals(talkBack, withService("$talkBack:$ours", ours, false))
        assertEquals(talkBack, withService("$ours:$talkBack", ours, false))
        assertEquals("", withService(ours, ours, false))
        assertEquals(talkBack, withService(talkBack, ours, false))
        assertEquals("", withService(null, ours, false))
    }

    @Test fun `short form of ours is recognised`() {
        val app = "com.example.app"
        val full = "$app/$app.Service"
        assertEquals("", withService("$app/.Service", full, false))
        assertEquals(full, withService("$app/.Service", full, true))
    }

    @Test fun `a service of the same class name in another app is kept`() {
        val fork = "com.example.fork/com.binaryunit.aodled.service.OverlayService"
        assertEquals(fork, withService("$fork:$ours", ours, false))
    }

    @Test fun `empty entries and stray colons are dropped`() =
        assertEquals("$talkBack:$ours", withService(":$talkBack::", ours, true))
}
