package com.a11yland.hissi.core

// Decides which onboarding sheet a launch shows: the full welcome once per
// install, afterwards a slim "Was ist neu" only for releases with curated
// notes — bugfix releases stay silent. Pure; the app feeds it the persisted
// state and the running version. Ported from `Shared/WelcomeGate.swift`.
object WelcomeGate {
    sealed interface Sheet {
        data object Welcome : Sheet
        data class WhatsNew(val version: String) : Sheet
    }

    // Releases with curated notes; the note content lives with the UI — add
    // the version here and its content in `WhatsNewContent` together. The
    // entry is compared with `versionName` as a string: up to 1.6 the names
    // had two parts, from 1.7.0 on three, like on iOS. The release workflow
    // refuses a version that only differs from an entry by a trailing ".0".
    val curatedVersions: Set<String> = setOf("1.3", "1.4", "1.5", "1.6", "1.7.0", "1.8.0")

    fun sheet(
        hasSeenWelcome: Boolean,
        shownWhatsNewVersion: String?,
        currentVersion: String,
        curatedVersions: Set<String> = this.curatedVersions,
    ): Sheet? {
        if (!hasSeenWelcome) return Sheet.Welcome
        if (currentVersion !in curatedVersions) return null
        if (shownWhatsNewVersion == currentVersion) return null
        return Sheet.WhatsNew(version = currentVersion)
    }
}
