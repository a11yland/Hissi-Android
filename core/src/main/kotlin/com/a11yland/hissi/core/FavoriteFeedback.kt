package com.a11yland.hissi.core

// What the favorites list says and does when a favorite is added or removed
// (a11yland/Hissi#28): the announcement names the elevator, and after a
// removal the focus goes on to a neighbouring row instead of getting lost
// with the row that disappeared. Pure and unit-tested; the app words it from
// its string resources ("<Station> aus Favoriten entfernt" / "… zu Favoriten
// hinzugefügt", the same sentences as iOS).
object FavoriteFeedback {
    // The name the announcement uses: station and elevator, the two parts
    // the row shows — the station alone is ambiguous at stations with
    // several elevators ("S+U Pankow, Gleis 2/3"). Station only when the
    // elevator has no description. The same subject as iOS.
    fun subject(elevator: MonitoredElevator): String =
        if (elevator.elevatorDescription.isEmpty()) elevator.stationName
        else "${elevator.stationName}, ${elevator.elevatorDescription}"

    // Where the focus goes after `removedId` left `favorites` (the list
    // before the removal): the row that moves up into its place, else the
    // one before it when it was the last; null when the list is empty now —
    // the empty state takes the focus then.
    fun focusAfterRemoval(favorites: List<MonitoredElevator>, removedId: String): String? {
        val index = favorites.indexOfFirst { it.id == removedId }
        if (index < 0) return null
        return favorites.getOrNull(index + 1)?.id ?: favorites.getOrNull(index - 1)?.id
    }
}
