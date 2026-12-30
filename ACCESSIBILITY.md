# Accessibility

Hissi shows whether the elevators at Berlin and Brandenburg stations and at
Deutsche Bahn stations across Germany are working. It is built for people who depend on those elevators: wheelchair
users, people with walkers, parents with strollers, travellers with heavy
luggage. Accessibility is the purpose of the product, not an add-on.

## Accessibility priorities

**Target state** (shared by all Hissi products, see the
[central accessibility policy](https://github.com/a11yland/Hissi/blob/main/policies/accessibility.md)):
WCAG 2.2 Level AA is the required minimum for every change.
Level AAA is a bonus goal: meet AAA success criteria wherever feasible (for
example enhanced contrast of 7:1 for text, 1.4.6; target size of at least 44 by
44 dp, 2.5.5; no timing, 2.2.3; visible focus not obscured at all, 2.4.12), but
missing AAA alone does not block a release. Conformance has not been formally
audited yet; the Known barriers section lists where the project falls short of
this target.

What the code already does:

- **Status is never colour alone.** Every status has its own shape — a
  filled circle with a check, a cross, a filled square with a question mark,
  the same three as on iOS and the website (`core/.../StatusIcon.kt`,
  `ui/StatusUi.kt`) and a status word ("In Betrieb", "Außer Betrieb", "Status
  unbekannt"). An unknown status is never shown as working
  (`core/.../ElevatorSummary.kt`), and stale data gets its own warning
  ("Status möglicherweise veraltet").
- **TalkBack.** Elevator rows are one element each, spoken in the visual order:
  station and elevator, then the status (`ui/ElevatorRow.kt`), as on iOS and in
  the widget — the name tells the rows apart when swiping through the list. Station headers spell out the networks ("U-Bahn,
  S-Bahn, …") instead of the badge letters and are marked as headings
  (`ui/SearchResultsContent.kt`). Screen headlines, region headers and the
  about sheet sections are headings. Decorative icons have
  `contentDescription = null`; icon buttons (about, refresh, theme, alerts,
  sort, nearby, more options, favorite star, move arrows, clear search, the
  back arrow "Favoriten anzeigen" that takes the logo's place on the nearby
  and search screens (FR24), back) have labels and keep their
  Button role. The search field has a persistent label, the alerts row is one
  switch with its title and hint as the name, the sort menu exposes the active
  order as selected, the about sheet link rows say that they open the
  browser, and the rating row says that it opens the Play Store. Label/value pairs on the detail screen and notice cards are merged
  into one element.
- **Screen structure.** The detail screen announces itself through a pane
  title and carries the station name as a heading. The heading is the
  visible headline below the app bar, so touching the name speaks it;
  traversal indices make TalkBack read back, station, favorite star, status —
  the same order as VoiceOver on iOS. The station screen opened from a nearby
  row has a pane title and a heading too, its network subheaders are headings,
  and its rows are the search results' (`ui/StationScreen.kt`); back returns to
  the nearby list. The nearby screen's headline, "In deiner Nähe" with its
  radius, is one heading. "Letzte Suchen" on the search screen is a heading
  and the toggle in one: it speaks its state ("eingeklappt"/"ausgeklappt")
  and names its action (`ui/ElevatorDetailScreen.kt`, `ui/ContentScreen.kt`,
  `ui/RecentsContent.kt`). After the back arrow, system back or the nearby
  button switched the screen, the new screen's headline gets the focus: the
  tapped control is gone by then (`headlineFocus`, 2.4.3).
  Opened through the printed QR code (`https://hissi.app/app`), the app puts
  the focus into the empty search field, whose label then says where one is.
- **No drag-only interaction.** Favorites can be reordered by long-press
  drag; "Reihenfolge ändern" in the sort menu shows up/down arrow buttons in
  every row (single tap, reachable by keyboard; "Fertig" ends it, the star is
  hidden meanwhile, and an arrow that becomes disabled at the top or bottom
  hands the focus to the row's other arrow; each arrow names its row, "S+U
  Pankow, Gleis 2/3 nach oben bewegen"), and the rows also offer "Nach
  oben bewegen"/"Nach unten bewegen" as custom accessibility actions; the new
  position is announced ("… an Position 2 von 5") through a polite live region
  (`ui/ContentScreen.kt`, `FavoritesContent`). Pull-to-refresh has a refresh
  button as an alternative.
- **Adding and removing favorites.** Every add and removal (list, search,
  detail) is announced through the live region, in the iOS words: "S+U
  Pankow, Gleis 2/3 aus Favoriten entfernt" / "… zu Favoriten hinzugefügt"
  (station and elevator, `FavoriteFeedback` in `:core`). A removal with the
  star in the favorites list shows a snackbar with "Rückgängig" in the bottom
  bar above the search field — part of the layout, so it never covers the
  focused row; with TalkBack on it stays until dismissed, otherwise 10 s,
  stretched by the system's "time to take action" setting. Its text is hidden
  from TalkBack (already announced), so only the buttons are read. The focus
  goes on to the next row, the previous one when the last row went, or the
  empty state; after "Rückgängig" to the restored row (TalkBack and keyboard
  only).
- **Refresh failure.** Favorites a refresh could not reach keep their last
  status; a fixed card above the list says how many and how old that status is
  ("2 Aufzüge nicht aktualisiert · Letzter Stand: vor 2 Std."), as one TalkBack
  element. It is announced when it appears and after a refresh the user asked
  for, not by every failing poll (`RefreshFailureNotice` in `:core`). Each
  affected row says which (FR10): "Nicht aktualisiert" with a sync-problem
  symbol in the secondary text colour next to the "seit …" line, spoken right
  after the status ("S+U Pankow, Gleis 2/3, Außer Betrieb seit 3 Tagen, nicht
  aktualisiert"); it goes with the next refresh that reaches the
  elevator. Favorites list only, not search, detail or widgets.
- **Live regions** announce the search
  error, the "Status wird aktualisiert …" banner for the not-yet-refreshed
  search results (`ui/SearchResultsContent.kt`) and the nearby locating and
  its result ("3 Stationen in der Nähe gefunden", `ui/NearbySection.kt`).
  While the favorites refresh, the refresh button stays in place, disabled,
  with the state "Wird aktualisiert", so TalkBack focus is not lost. A manual
  refresh always answers ("Aktualisiert, keine Änderung" or the change); a
  routine poll speaks only when a status really changed, in the words of the
  disruption notification (`DisruptionAlert` rules, `ui/MonitorViewModel.kt`).
- **Back from the detail screen** the favorites list keeps its scroll
  position, and the opened row gets the focus back for TalkBack and keyboard
  users (`ui/ContentScreen.kt`).
- **Store rating.** "Über Hissi" → Feedback starts with "Hissi bewerten",
  which opens the Play Store app (`market:` link, the web page without one)
  and says so ("im Play Store öffnen"). The Play In-App Review dialog that
  appears on its own after some use is Google's UI (`ui/ReviewRequest.kt`).
- **Reporting a barrier.** "Über Hissi" has a Feedback section: "Barriere
  melden" opens the issue form of the shared tracker in the app's language,
  which sets the `a11y` label (maintainers add `Android`) and comes with
  app, device and Android version prefilled; "Support und Kontakt" opens
  the support page with the e-mail address (`ui/AboutSheet.kt`,
  `FeedbackLinks` in `:core`).
- **Voice Access.** The map and Street View snippets are one button each whose
  accessible name contains the visible capsule text ("In Karten öffnen",
  "Street View öffnen"), so speaking what is on screen works
  (`ui/MapSnippet.kt`, `ui/StreetViewSnippet.kt`); the about sheet link rows
  are named by their visible text ("Barriere melden"). The Street View button
  only exists once a panorama is confirmed; without the Google Maps app it
  opens the panorama in the browser. The nearby entry in the favorites app
  bar is icon-only; its name is the former button text, "Stationen in der
  Nähe anzeigen" (FR19a). On narrow screens or at large display sizes the
  appearance toggle, then the alerts bell, move into "Weitere Optionen"; sort,
  refresh and nearby stay in the bar.
- **Font scaling.** All text uses `sp` through the Material 3 type scale, in
  the app and in the widgets. Nearby rows and widget texts allow two lines for
  names and status; recent-search chips and the map snippet have minimum, not
  fixed, heights; the detail screen's station name wraps as a headline below
  the app bar; the about sheet, the alerts sheet and the detail screen scroll,
  and the buttons under an alerts hint wrap.
- **Target size.** Material icon buttons and text buttons use the 48 dp
  minimum, including the "Einstellungen öffnen" and battery-settings actions
  and the three actions of the vendor-autostart hint;
  the about sheet link rows are at least 48 dp tall; the sheets' drag handle
  (a button for TalkBack and Switch Access) is widened from Material's 32 dp
  to 48 dp (`ui/SheetDragHandle.kt`). The "Letzte Suchen" header is 48 dp tall;
  "Letzte Suchen löschen" below the chips, the nearby opt-in button and the
  recent-search chips (including their remove button) are at least 44 dp tall
  on purpose (2.5.5, `ui/NearbySection.kt`, `ui/RecentsContent.kt`).
- **Contrast.** The "Creme-Lila" palette lives in `core/.../Palette.kt` as hex
  values; `PaletteTest` checks it on every CI run: the tint (buttons, links,
  star), the network badges, the status, secondary, error and primary text at
  7:1 (AAA), status symbols at 3:1 against every ground. Computed ratios (screen
  background / row surface / high surface):

  | Pair | Light | Dark |
  |---|---|---|
  | Primary text (`onSurface`) | 17.3 / 18.5 / 15.7 | 17.3 / 15.1 / 13.2 |
  | Tint as text (primary) | 8.5 / 9.1 / 7.7 | 11.2 / 9.8 / 8.6 |
  | Secondary text (`onSurfaceVariant`, `outline`) | 7.8 / 8.3 / 7.1 | 9.3 / 8.1 / 7.1 |
  | Status text "working" | 7.8 / 8.4 / 7.1 | 11.5 / 10.1 / 8.8 |
  | Status text "unknown" | 7.8 / 8.3 / 7.1 | 11.4 / 10.0 / 8.7 |
  | Status text "broken" | 7.8 / 8.3 / 7.1 | 9.2 / 8.1 / 7.1 |
  | Error text (palette, = "broken") | 7.8 / 8.3 / 7.1 | 9.2 / 8.1 / 7.1 |
  | Status symbols (non-text) | 3.2 to 4.7 | 5.4 to 11.5 |
  | Label on filled button | 8.5 | 9.1 |
  | Tint on its tonal fill | about 7.0 | 8.9 |

  White on the network badges: U-Bahn 9.4, S-Bahn 7.4, Regional 7.4, access
  7.5. Separators (1.2 to 1.5) are decorative only.
- **Dark theme.** Light and dark palettes follow the system setting, with a
  session-only in-app toggle (`MainActivity.kt`). Colour-picking code reads
  the resolved theme (`LocalDarkTheme`), so the WCAG pairs never mix.
- **Motion.** The only animations are short fades and a height reveal of the
  map and Street View snippets. There is no app-specific reduced-motion
  handling; they are standard Compose animations.
- **No time limits.** Status refreshes on resume and every 30 minutes; nothing
  expires or requires a response within a time limit.
- **Orientation.** Not locked; the detail screen has its own landscape
  layout.
- **Language.** German (source) and English string resources, per-app
  language on Android 13+ (`res/xml/locales_config.xml`).
- **Widgets.** The Glance widget (`widget/HissiWidget.kt`) gives every state
  one spoken sentence via
  `contentDescription` (an elevator row: station, elevator, status and how
  long it has held, units written out — "…, Außer Betrieb seit 3 Tagen"), never show a false all-clear, and draw only palette
  colours (`widget/WidgetColors.kt`), not the wallpaper-derived dynamic
  colours, so every pair on the tile is covered by `PaletteTest`.
- **Permissions in context.** Location and notification prompts only appear
  after a tap on the matching control, never on launch.

- **Automated checks.** CI runs Android lint with the accessibility checks
  (`ContentDescription`, `ClickableViewAccessibility`,
  `KeyboardInaccessibleWidget`, `LabelFor`, `GetContentDescriptionOverride`,
  `SmallSp`) as errors (`app/build.gradle.kts`), and Compose UI tests on
  Robolectric for the core flows — favorites, search, detail, alerts sheet,
  about sheet (`app/src/testDebug`). They assert the promised semantics (rows
  speak the station, then the status, headings, reading order of the detail
  screen, move actions, named buttons with their
  role, the switch, the 48 dp feedback row) and check every actionable node
  of each visited screen for a name, and every one wholly on screen for a
  44 dp target (`SemanticsChecks`, itself tested in `SemanticsChecksTest`).
  The Accessibility Test Framework runs on every action
  (`enableAccessibilityChecks()`), but under Robolectric it evaluates Views
  only, not composables, so for this Compose app it adds next to nothing;
  `SemanticsChecks` stands in for its name and target-size checks.

Not present: a Wear OS module (see [Hissi#13](https://github.com/a11yland/Hissi/issues/13)), instrumented accessibility tests.

## Supported environments

- Android 8.0 (API 26) to Android 16 (target API 36), phones in portrait and
  landscape.
- Home-screen widgets (Glance) and disruption-alert notifications.
- Light and dark theme; German and English.
- Assistive technology the code is designed for: TalkBack, Switch Access,
  Voice Access, system font size and display size. The UI tests check the
  semantics these rely on; the experience itself is checked by hand
  (Contributor expectations).
- Not supported: Wear OS ([Hissi#13](https://github.com/a11yland/Hissi/issues/13)), tablets/foldables with a dedicated layout,
  hardware-keyboard navigation as a tested path.

## Known barriers

All open items are tracked as [issues with the `a11y` and `Android` labels in a11yland/Hissi](https://github.com/a11yland/Hissi/issues?q=is%3Aissue+is%3Aopen+label%3Aa11y+label%3AAndroid), the tracker of both apps.

Unverified items are marked as such; please report what you find.

**Screen reader and semantics**

- Back from a favorite's detail screen, the opened row is meant to get the
  focus back (`ui/ContentScreen.kt` `FavoritesContent`). Whether TalkBack
  follows that focus in touch mode is unverified on a device. Back from a
  search result, focus is not restored. 2.4.3.
- The service-break sentence added to the alerts hint (FR21a) is read as
  part of the switch's name; it is not checked with TalkBack on a device.
- The sheet behind the bell (FR28) and the live status (FR21) are not
  checked with TalkBack on a device: the sheet's title and the live status
  card's title as headings, the bell's three names, the focus moving to
  "Beenden" after a start and back after a stop, and how TalkBack reads the
  live status notification, its "Beenden" action and the Live Update chip
  (Android 16). "Dauerhaft" is the name of a switch, not a heading.
  Neither is whether "Dauerhaft aktivieren" (live status) and the switch
  "Dauerhaft" below it are told apart by ear.
- The live status button shows "Für 2h aktivieren", its name is "Für 2 Stunden
  aktivieren". Whether Voice Access finds it by the visible "2h" is not
  checked on a device; the number overlay always works. 2.5.3.

- The Play In-App Review dialog is Google's UI and shows at Google's
  discretion; whether TalkBack and Switch Access handle it is unverified on a
  device. Hissi cannot tell whether it appeared.

**Input and targets**

- The icon-only nearby button has no visible text and no tooltip; Voice
  Access users need its name or the number overlay. 2.5.3 is met (the name
  is the label), discoverability is not verified. The same holds for the
  back arrow on the nearby and search screens, named "Favoriten anzeigen",
  not "Zurück"; system back does the same.
- The focus on the headline after a screen switch (favorites, nearby) is
  moved programmatically; whether TalkBack follows it in touch mode is
  unverified on a device. 2.4.3.
- "Über Hissi", and with it "Barriere melden", is reachable from the
  favorites only (FR24): from the search or the nearby screen it is one step
  further away. 3.2.6 is met (one place, always the same).
- Focus after removing a favorite, after "Rückgängig" and after an arrow
  in "Reihenfolge ändern" is moved programmatically; whether TalkBack
  follows it in touch mode, and in which order it speaks the announcement,
  the focused row and the snackbar, is unverified on a device. 2.4.3, 4.1.3.
- The past disruptions section of the detail screen (FR27) is not yet
  checked with TalkBack on a device: reading order (last on the screen, also
  in landscape), the heading, the summary and rows as single elements, and
  "Alle anzeigen" turning into "Weniger anzeigen" (the button keeps the
  focus). 2.4.3, 4.1.2.
- Focus indication relies on Material defaults; hardware-keyboard and Switch
  Access navigation have not been tested. 2.4.7, 2.4.11, 2.4.13.

**Text size and layout**

- The fixes for large font and display sizes (chips, detail headline, map
  capsules, two-line widget texts) are not yet verified on a device at the
  largest settings in portrait and landscape. 1.4.4, 1.4.10.
- The past disruptions section (FR27) is not yet verified on a device at the
  largest font and display sizes, portrait and landscape: the long rows and
  "Alle anzeigen" (48 dp) must wrap, not clip. 1.4.4, 1.4.10.

**Process**

- The automated checks have gaps: under Robolectric the Accessibility Test
  Framework does not evaluate composables ("Composable content is not
  evaluated in this environment"), so contrast, text size and traversal
  order are not checked automatically (`SemanticsChecks` covers names and
  target sizes only); the widgets, notifications, onboarding sheets and
  font or display scaling have no UI tests.

Related issues: [Hissi#2](https://github.com/a11yland/Hissi/issues/2) (OpenStreetMap as the map default)
touches the map snippet; [Hissi#13](https://github.com/a11yland/Hissi/issues/13) (Wear OS) would need its own accessibility review. Closed
[Hissi-Android#1](https://github.com/a11yland/Hissi-Android/issues/1) (the
search field could not be left, from before the trackers moved to
a11yland/Hissi) is fixed by the close button and Back handling in
`ui/ContentScreen.kt`.

## Contributor expectations

- Every change that touches UI meets WCAG 2.2 AA; aim for AAA where feasible.
- CI must stay green: `./gradlew :core:test :app:testDebugUnitTest
  :app:lintDebug :app:assembleDebug`. A new screen or control gets a UI test
  in `app/src/testDebug` (call `checkScreen()` on every screen it visits,
  assert the semantics it promises); do not baseline or suppress an
  accessibility lint finding.
- Check new or changed screens by hand and note in the pull request what you
  tested:
  - TalkBack: every element reachable by swiping, in a sensible order, with
    name, role and state; rows speak the station, then the status; headings navigable;
    custom actions offered where there is a gesture; changes announced
    (refresh, move, errors); focus not lost after an action or Back.
  - Large font and display size: the largest system font size and display
    size, portrait and landscape, nothing clipped, overlapping or cut to
    one line; sheets and the detail screen scroll.
  - Dark and light theme: both, including the in-app toggle; no text or
    status symbol that only works in one.
  - Switch Access or a hardware keyboard: every control reachable and
    operable, visible focus.
  - Voice Access: every control can be activated by saying its visible
    label.
- Give every interactive element an accessible name, role and state. Use
  `contentDescription = null` only for decorative images. When you use
  `clearAndSetSemantics`, re-add `role` and `onClick` if the element is
  actionable.
- Never let colour carry information alone; pair it with shape or text.
- New colours go into `core/.../Palette.kt` with a `PaletteTest` assertion
  (text 4.5:1 minimum, 7:1 preferred; non-text 3:1).
- Text uses the Material type scale (`sp`). Avoid fixed heights and
  `maxLines = 1` on text that can grow; use `heightIn(min = …)`.
- Interactive targets are at least 24 dp (AA floor); the goal is 44 dp
  (2.5.5, AAA). Track anything below 44 as a known barrier.
- Gestures (drag, long press, pull) need a single-tap or accessibility-action
  alternative.
- Status changes that appear without focus moving (errors, loading, results)
  are announced through a live region.
- Keep `ACCESSIBILITY.md` current: add new gaps to Known barriers and remove
  fixed ones in the same pull request.

## Reporting process

In the app: "Über Hissi" (the logo in the favorites' app bar) → "Barriere melden" opens
the issue form in the app's language ("Barriere melden" or "Report a
barrier"), which sets the `a11y` label for every reporter (maintainers add
`Android`) and is prefilled with app, device and Android version; "Support
und Kontakt" leads to the e-mail address.

Report barriers at https://github.com/a11yland/Hissi/issues — the tracker for both apps (website
problems go to https://github.com/a11yland/Hissi-Web/issues). **Every
accessibility issue must have the `a11y` label, plus `Android` when only this
app is affected,** so it can be found
and triaged. Without the form (blank issue), start the title with "a11y:"
and a maintainer will add the label.

Helpful details: device and Android version, Hissi version (shown in "Über
Hissi"), assistive technology and its version (for example TalkBack, Switch
Access, Voice Access), font and display size, theme, the screen or widget,
steps to reproduce, what you expected and what happened. The WCAG success
criterion is welcome but not required.

No GitHub account? Write to the e-mail address on
[hissi.app/support](https://hissi.app/support/); a maintainer will file the
issue.

## Ownership

The a11yland maintainers (Kobe) own accessibility for this repository: they
triage `a11y` issues, review UI pull requests against this document and decide
release blockers. An AA barrier in a core flow (favorites, search, status,
detail, widgets, alerts) is treated as a bug with priority over new features.

## Maintenance

- Review this document with every pull request that changes UI, and before
  every release.
- Re-check the Known barriers list when an `a11y` issue is opened or closed.
- Revisit the target when WCAG or the Android accessibility guidance changes.
- Behaviour shared with the iOS app (palette, status vocabulary, spoken
  labels) is kept in step with
  [Hissi-iOS](https://github.com/a11yland/Hissi-iOS).

Last reviewed: 2026-12-27.
