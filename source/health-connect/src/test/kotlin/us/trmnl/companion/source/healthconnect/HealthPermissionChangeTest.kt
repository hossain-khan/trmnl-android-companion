package us.trmnl.companion.source.healthconnect

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import us.trmnl.companion.source.healthconnect.HealthConnectPermissions.READ_BACKGROUND
import us.trmnl.companion.source.healthconnect.HealthConnectPermissions.READ_SLEEP
import us.trmnl.companion.source.healthconnect.HealthConnectPermissions.READ_STEPS

class HealthPermissionChangeTest {
    @Test
    fun `cold start and unchanged permission do not enable or confirm`() {
        val current = setOf(READ_STEPS)

        val hydrated = resolveHealthPermissionChange(previous = null, current = current, requestBaseline = null)
        val resumed = resolveHealthPermissionChange(previous = current, current = current, requestBaseline = null)
        val managed = resolveHealthPermissionChange(previous = current, current = current, requestBaseline = current)

        for (change in listOf(hydrated, resumed, managed)) {
            assertThat(change.enableSource).isFalse()
            assertThat(change.newlyGranted).isEmpty()
        }
    }

    @Test
    fun `denied or cancelled request does not show success`() {
        val change = resolveHealthPermissionChange(previous = emptySet(), current = emptySet(), requestBaseline = emptySet())

        assertThat(change.enableSource).isFalse()
        assertThat(change.invalidatePreview).isFalse()
        assertThat(healthPermissionFeedbackTitle(change.newlyGranted)).isNull()
    }

    @Test
    fun `first partial grant enables once without requiring every metric`() {
        val current = setOf(READ_STEPS)
        val granted = resolveHealthPermissionChange(previous = emptySet(), current = current, requestBaseline = emptySet())
        val resumed = resolveHealthPermissionChange(previous = current, current = current, requestBaseline = null)

        assertThat(granted.enableSource).isTrue()
        assertThat(granted.newlyGranted).containsExactly(READ_STEPS)
        assertThat(healthPermissionFeedbackTitle(granted.newlyGranted)).isEqualTo("1 metric allowed")
        assertThat(resumed.enableSource).isFalse()
        assertThat(resumed.newlyGranted).isEmpty()
    }

    @Test
    fun `permission callback uses the request baseline even if resume already saw the grant`() {
        val permissions = HealthConnectPermissions.FOREGROUND_PERMISSIONS
        val change = resolveHealthPermissionChange(previous = permissions, current = permissions, requestBaseline = emptySet())

        assertThat(change.enableSource).isTrue()
        assertThat(change.newlyGranted).containsExactlyElementsIn(permissions)
        assertThat(healthPermissionFeedbackTitle(change.newlyGranted)).isEqualTo("${permissions.size} metrics allowed")
    }

    @Test
    fun `adding metrics or background access keeps the existing sync preference`() {
        val previous = setOf(READ_STEPS)
        val expanded = resolveHealthPermissionChange(previous, previous + READ_SLEEP, previous)
        val background = resolveHealthPermissionChange(previous, previous + READ_BACKGROUND, previous)

        assertThat(expanded.enableSource).isFalse()
        assertThat(expanded.invalidatePreview).isTrue()
        assertThat(expanded.newlyGranted).containsExactly(READ_SLEEP)
        assertThat(background.enableSource).isFalse()
        assertThat(background.invalidatePreview).isFalse()
        assertThat(healthPermissionFeedbackTitle(background.newlyGranted)).isEqualTo("Background read access granted")
    }

    @Test
    fun `partial and total revocation invalidate the local preview without success feedback`() {
        val prior = setOf(READ_STEPS, READ_SLEEP)

        for (remaining in listOf(setOf(READ_STEPS), emptySet())) {
            val change = resolveHealthPermissionChange(prior, remaining, prior)
            assertThat(change.invalidatePreview).isTrue()
            assertThat(change.enableSource).isFalse()
            assertThat(change.newlyGranted).isEmpty()
        }
    }
}
