package com.myworld.feature.calling

import com.myworld.core.notifications.MyWorldNotificationChannels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallNotificationHelperTest {

    @Test
    fun `safePartnerName falls back cleanly on blank names`() {
        assertEquals("Partner", CallNotificationHelper.safePartnerName(""))
        assertEquals("Partner", CallNotificationHelper.safePartnerName("   \t\n  "))
        assertEquals("Maya", CallNotificationHelper.safePartnerName("  Maya  "))
    }

    @Test
    fun `notification channel ids use versioned sound-enabled identifiers`() {
        assertTrue(MyWorldNotificationChannels.CALLS.endsWith("_v2"))
        assertTrue(MyWorldNotificationChannels.MESSAGES.endsWith("_v2"))
        assertEquals("ANSWER", CallNotificationHelper.EXTRA_CALL_ACTION_ANSWER)
    }
}
