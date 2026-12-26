package us.trmnl.companion.source.screentime

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class UsageAccessChangeTest {
    @Test
    fun `a requested grant enables the source and confirms access even after recreation`() {
        for (previous in listOf(false, true)) {
            val change = resolveUsageAccessChange(previous, current = true, requestBaseline = false)

            assertThat(change.enableSource).isTrue()
            assertThat(change.confirmGrant).isTrue()
        }
    }

    @Test
    fun `repeated resumes and managing an unchanged grant preserve the enable switch`() {
        for (baseline in listOf(null, true)) {
            val change = resolveUsageAccessChange(previous = true, current = true, requestBaseline = baseline)

            assertThat(change.enableSource).isFalse()
            assertThat(change.confirmGrant).isFalse()
        }
    }

    @Test
    fun `returning without access never enables or confirms even after revocation`() {
        for (prior in listOf(false, true)) {
            val change = resolveUsageAccessChange(previous = prior, current = false, requestBaseline = prior)

            assertThat(change.enableSource).isFalse()
            assertThat(change.confirmGrant).isFalse()
        }
    }

    @Test
    fun `an external grant keeps the enable policy without claiming a requested grant`() {
        val change = resolveUsageAccessChange(previous = false, current = true, requestBaseline = null)

        assertThat(change.enableSource).isTrue()
        assertThat(change.confirmGrant).isFalse()
    }
}
