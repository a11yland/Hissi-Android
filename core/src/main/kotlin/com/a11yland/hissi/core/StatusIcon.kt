package com.a11yland.hissi.core

// Platform-neutral icon vocabulary. The iOS port point (`symbolName`) carries
// SF Symbol names, which are dead strings on Android — the shapes are what the
// a11y contract requires (status legible without colour), so the port keeps
// the shape vocabulary and lets the UI map it onto Material icons.
//
// The three status shapes are the same on iOS (`ElevatorStatus.symbolName`:
// checkmark.circle.fill, xmark, questionmark.square.fill), on the website
// (`StatusSprite.astro`) and here: a filled circle with a check, a cross, a
// filled square with a question mark. Someone who knows one Hissi surface
// must be able to read the status on every other without colour.
enum class StatusIcon {
    CheckmarkCircle,
    Xmark,
    QuestionmarkSquare,
    Star,
}
