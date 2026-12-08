package com.myworld.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallPipPolicyTest {

    private fun sampleSession() = CallSession(
        id = "call-1",
        coupleId = "couple-1",
        callerId = "u1",
        calleeId = "u2",
        callType = CallType.VIDEO,
        status = "ACTIVE",
    )

    @Test
    fun `system PiP requires active video call and device plus OS permission support`() {
        val activeVideo = ActiveCallState(
            phase = CallPhase.ACTIVE,
            session = sampleSession(),
            isVideoEnabled = true,
            hasRemoteVideoTrack = false,
            isAudioOnlyFallback = false,
        )
        assertTrue(CallPipPolicy.shouldEnterSystemPipOnLeave(activeVideo, deviceSupportsSystemPip = true, isPipPermissionAllowed = true))
        assertFalse(CallPipPolicy.shouldEnterSystemPipOnLeave(activeVideo, deviceSupportsSystemPip = false, isPipPermissionAllowed = true))
        assertFalse(CallPipPolicy.shouldEnterSystemPipOnLeave(activeVideo, deviceSupportsSystemPip = true, isPipPermissionAllowed = false))

        // Audio-only fallback gracefully skips system video PiP while keeping foreground audio continuous
        val downgraded = activeVideo.copy(isVideoEnabled = false, hasRemoteVideoTrack = false, isAudioOnlyFallback = true)
        assertFalse(CallPipPolicy.shouldEnterSystemPipOnLeave(downgraded, deviceSupportsSystemPip = true, isPipPermissionAllowed = true))
    }

    @Test
    fun `resolvePreferredGameOverlayMode switches active call to floating mode in games`() {
        val activeAudio = ActiveCallState(
            phase = CallPhase.ACTIVE,
            session = sampleSession().copy(callType = CallType.AUDIO),
            displayMode = CallDisplayMode.FULL_SCREEN,
        )
        assertEquals(
            CallDisplayMode.IN_APP_FLOATING,
            CallPipPolicy.resolvePreferredGameOverlayMode(activeAudio, userRequestedFloating = true),
        )
        assertEquals(
            CallDisplayMode.SYSTEM_PIP,
            CallPipPolicy.resolvePreferredGameOverlayMode(
                activeAudio.copy(displayMode = CallDisplayMode.SYSTEM_PIP),
                userRequestedFloating = true,
            ),
        )
    }
}
