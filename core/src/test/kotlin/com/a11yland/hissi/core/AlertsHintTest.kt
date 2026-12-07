package com.a11yland.hissi.core

import kotlin.test.Test
import kotlin.test.assertEquals

class AlertsHintTest {
    private val installedAt = 1_000L

    private fun hint(
        enabled: Boolean = true,
        notificationsAllowed: Boolean = true,
        oemFamily: OemFamily? = null,
        oemHintHiddenAt: Long = 0L,
        exempt: Boolean = true,
    ) = AlertsHint.of(enabled, notificationsAllowed, oemFamily, oemHintHiddenAt, installedAt, exempt)

    @Test
    fun showsNothingWhileAlertsAreOff() {
        assertEquals(
            AlertsHint.NONE,
            hint(enabled = false, notificationsAllowed = false, oemFamily = OemFamily.XIAOMI, exempt = false),
        )
    }

    @Test
    fun missingPermissionComesFirst() {
        assertEquals(
            AlertsHint.NOTIFICATIONS,
            hint(notificationsAllowed = false, oemFamily = OemFamily.OPPO, exempt = false),
        )
    }

    @Test
    fun oemDevicesGetTheAutostartHintBeforeTheBatteryHint() {
        assertEquals(AlertsHint.OEM_AUTOSTART, hint(oemFamily = OemFamily.VIVO, exempt = false))
        assertEquals(AlertsHint.OEM_AUTOSTART, hint(oemFamily = OemFamily.VIVO, exempt = true))
    }

    @Test
    fun hidingTheOemHintLetsTheBatteryHintFollowOnEveryFamily() {
        for (family in OemFamily.entries) {
            assertEquals(
                AlertsHint.BATTERY,
                hint(oemFamily = family, oemHintHiddenAt = installedAt + 1, exempt = false),
                family.name,
            )
            assertEquals(
                AlertsHint.NONE,
                hint(oemFamily = family, oemHintHiddenAt = installedAt + 1, exempt = true),
                family.name,
            )
        }
    }

    @Test
    fun aHidingRestoredFromABackupDoesNotCount() {
        assertEquals(
            AlertsHint.OEM_AUTOSTART,
            hint(oemFamily = OemFamily.HUAWEI, oemHintHiddenAt = installedAt - 1),
        )
    }

    @Test
    fun otherDevicesOnlyGetTheBatteryHint() {
        assertEquals(AlertsHint.BATTERY, hint(exempt = false))
        assertEquals(AlertsHint.NONE, hint(exempt = true))
    }
}
