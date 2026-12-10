package com.binaryunit.aodled

import com.binaryunit.aodled.service.withService
import org.junit.Assert.assertEquals
import org.junit.Test

/** Edge cases of withService. */
class OverlaySwitchEdgeTest {
    private val ours = "com.binaryunit.aodled/com.binaryunit.aodled.service.OverlayService"
    private val oursShort = "com.binaryunit.aodled/.service.OverlayService" // the same component, as Settings may write it
    private val a = "com.a/com.a.S"
    private val b = "com.b/.S"
    private val c = "com.c/com.other.S"

    @Test fun `others are kept verbatim, in order, short forms untouched`() {
        assertEquals("$b:$a:$c:$ours", withService("$b:$a:$c", ours, true))
        assertEquals("$b:$a:$c", withService("$b:$ours:$a:$c", ours, false))
    }

    @Test fun `already last means no change, so no write`() {
        val list = "$a:$b:$ours"
        assertEquals(list, withService(list, ours, true))
    }

    @Test fun `idempotent in both directions`() {
        for (list in listOf(null, "", a, "$a:$ours", "$ours:$a", "$ours:$ours", ":$a::$ours:")) {
            val on = withService(list, ours, true)
            assertEquals(on, withService(on, ours, true))
            val off = withService(list, ours, false)
            assertEquals(off, withService(off, ours, false))
            assertEquals(off, withService(on, ours, false))
        }
    }

    @Test fun `duplicates of ours all go`() {
        assertEquals(a, withService("$ours:$a:$ours", ours, false))
        assertEquals("$a:$ours", withService("$ours:$a:$ours", ours, true))
    }

    @Test fun `another service of our own package is kept`() {
        val sibling = "com.binaryunit.aodled/com.binaryunit.aodled.service.LightListenerService"
        assertEquals(sibling, withService("$sibling:$ours", ours, false))
    }

    @Test fun `ours in short form is recognised and replaced, not doubled`() {
        assertEquals(a, withService("$oursShort:$a", ours, false))
        assertEquals("$a:$ours", withService("$oursShort:$a", ours, true))
    }

    @Test fun `entries that are not components are kept`() {
        assertEquals("garbage:$ours", withService("garbage", ours, true))
        assertEquals("garbage", withService("garbage:$ours", ours, false))
    }

    @Test fun `prefix and suffix lookalikes are kept`() {
        val longer = ours + "2"
        val prefixed = "x$ours"
        assertEquals("$longer:$prefixed", withService("$longer:$ours:$prefixed", ours, false))
    }

    @Test fun `whitespace around ours is not recognised - documents behaviour`() {
        // AccessibilityManagerService does not trim either (ComponentName.unflattenFromString on the raw piece)
        assertEquals(" $ours", withService(" $ours", ours, false))
    }

    @Test fun `service given in short form matches the long form in the list`() {
        val app = "com.example.app"
        assertEquals("", withService("$app/$app.Service", "$app/.Service", false))
    }
}
