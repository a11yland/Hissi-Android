package com.a11yland.hissi.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OemFamilyTest {
    @Test
    fun matchesTheManufacturerInAnyCase() {
        assertEquals(OemFamily.XIAOMI, OemFamily.of("Xiaomi"))
        assertEquals(OemFamily.HUAWEI, OemFamily.of("HUAWEI"))
        assertEquals(OemFamily.HUAWEI, OemFamily.of("HONOR"))
        assertEquals(OemFamily.OPPO, OemFamily.of("OnePlus"))
        assertEquals(OemFamily.OPPO, OemFamily.of("realme"))
        assertEquals(OemFamily.VIVO, OemFamily.of("vivo"))
    }

    @Test
    fun matchesSubBrandNames() {
        assertEquals(OemFamily.XIAOMI, OemFamily.of("POCO"))
        assertEquals(OemFamily.XIAOMI, OemFamily.of("Redmi"))
        assertEquals(OemFamily.VIVO, OemFamily.of("iQOO"))
    }

    @Test
    fun matchesTranssionDespiteTheCompanySuffix() {
        assertEquals(OemFamily.TRANSSION, OemFamily.of("TECNO MOBILE LIMITED"))
        assertEquals(OemFamily.TRANSSION, OemFamily.of("INFINIX MOBILITY LIMITED"))
        assertEquals(OemFamily.TRANSSION, OemFamily.of(" itel "))
    }

    @Test
    fun anchorsAreTheLowercaseFamilyNames() {
        assertEquals(
            listOf("xiaomi", "huawei", "oppo", "vivo", "transsion"),
            OemFamily.entries.map { it.anchor },
        )
    }

    @Test
    fun leavesAospLikeDevicesToTheGeneralBatteryHint() {
        for (manufacturer in listOf("samsung", "Google", "motorola", "Nothing", "HMD Global", "")) {
            assertNull(OemFamily.of(manufacturer), manufacturer)
        }
    }
}
