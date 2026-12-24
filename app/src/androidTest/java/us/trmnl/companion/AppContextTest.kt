package us.trmnl.companion

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies the installed application context uses the expected Play Store application ID.
 */
@RunWith(AndroidJUnit4::class)
class AppContextTest {
    @Test
    fun appContextUsesExpectedPackageName() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertThat(appContext.packageName).isEqualTo("ink.trmnl.android.companion")
    }
}
