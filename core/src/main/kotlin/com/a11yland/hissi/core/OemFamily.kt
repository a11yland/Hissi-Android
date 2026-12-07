package com.a11yland.hissi.core

// OEM skins whose own autostart and battery managers sit on top of the AOSP
// battery optimisation: without their autostart permission the system
// force-stops the app when it is swiped from the recents and does not bring
// it back after a reboot, which drops the WorkManager jobs — alerts and
// widget refreshes simply stop. None of these switches is readable, so the
// alerts section points these devices to the guide on hissi.app (Hissi#27).
// Android only, no iOS counterpart: iOS has no third-party background
// managers.
enum class OemFamily {
    XIAOMI, // MIUI/HyperOS, incl. Redmi and POCO
    HUAWEI, // EMUI, Honor MagicOS
    OPPO, // ColorOS, OxygenOS, realme UI
    VIVO, // Funtouch/OriginOS, incl. iQOO
    TRANSSION, // HiOS/XOS: Tecno, Infinix, itel
    ;

    // The family's section in the guide on hissi.app. Permanent: released
    // app versions link to it.
    val anchor: String get() = name.lowercase()

    companion object {
        // Build.MANUFACTURER varies in case and, for Transsion, carries a
        // company suffix ("TECNO MOBILE LIMITED"), hence the prefix match.
        fun of(manufacturer: String): OemFamily? {
            val name = manufacturer.trim().lowercase()
            return entries.firstOrNull { family ->
                family.manufacturers.any { name.startsWith(it) }
            }
        }
    }

    private val manufacturers: List<String>
        get() = when (this) {
            XIAOMI -> listOf("xiaomi", "redmi", "poco")
            HUAWEI -> listOf("huawei", "honor")
            OPPO -> listOf("oppo", "oneplus", "realme")
            VIVO -> listOf("vivo", "iqoo")
            TRANSSION -> listOf("tecno", "infinix", "itel")
        }
}
