package com.jemcik.jemrec.capture

import android.os.Build
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class CallMonitorApiCompatibilityTest {

    @Test
    @Config(sdk = [26])
    fun audioModeListenerIsNotRegisteredOnAndroid8() {
        assertNull(
            CallMonitorService.listenToMode(
                RuntimeEnvironment.getApplication(),
                AudioModeChangeListener {},
            ),
        )
    }

    @Test
    @Config(sdk = [28])
    fun audioModeListenerIsNotRegisteredOnAndroid9() {
        assertNull(
            CallMonitorService.listenToMode(
                RuntimeEnvironment.getApplication(),
                AudioModeChangeListener {},
            ),
        )
    }
}
