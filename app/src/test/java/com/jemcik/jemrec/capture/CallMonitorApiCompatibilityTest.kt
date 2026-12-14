package com.jemcik.jemrec.capture

import org.junit.Assert.assertFalse
import org.junit.Test

class CallMonitorApiCompatibilityTest {

    @Test
    fun audioModeListenerIsNotRegisteredOnAndroid8() {
        assertFalse(shouldRegisterAudioModeListener(26))
    }

    @Test
    fun audioModeListenerIsNotRegisteredOnAndroid9() {
        assertFalse(shouldRegisterAudioModeListener(28))
    }
}
