# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project overview

Hissi for Android shows whether the elevators at Berlin and Brandenburg
stations and at Deutsche Bahn stations across Germany work, for wheelchair
users, parents with strollers and people with luggage. Users star elevators
(favorites), search stations, see nearby stations, get disruption alerts and
use two home-screen widgets. Kotlin + Jetpack Compose (Material 3), Glance
widgets, WorkManager.

It is the Android port of [Hissi-iOS](https://github.com/a11yland/Hissi-iOS),
whose `Shared/` folder `:core` is ported from. Requirements, the parity
matrix, the shared architecture, the contracts (transit API, seed catalog)
and the accessibility policy live in the central
[Hissi](https://github.com/a11yland/Hissi) repo, checked out locally as
`../Hissi/` (see `docs/README.md`); a change to shared behaviour updates
those docs too. The privacy policy lives in Hissi-Web only; `PRIVACY.md` here
is a pointer.
Most code comments name the iOS counterpart; keep both apps behaviourally in
step.

## Commands

Requires a JDK 17+ (CI uses Temurin 21) and an Android SDK in
`local.properties` (`sdk.dir=…`).

```bash
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease   # what CI runs
./gradlew :core:test                   # JVM unit tests only (fast, no emulator)
./gradlew :core:test --tests "com.a11yland.hissi.core.PaletteTest"   # single class
./gradlew :app:testDebugUnitTest       # Compose UI tests on Robolectric (no emulator)
./gradlew :app:lintDebug               # Android lint; errors (accessibility checks included) fail CI
./gradlew :app:installDebug            # install on a connected device/emulator
./gradlew :app:signingReport           # debug SHA-1 for the Maps key
scripts/screenshots.sh [--lang de,en]  # Play screenshots on the running emulator
```

`:app`'s JVM tests are Compose UI tests on Robolectric in
`app/src/testDebug/` (debug only: they run the app in demo mode, see below):
the core flows — favorites, search, detail, alerts sheet, about sheet — with
their accessibility semantics (Hissi#15). `HissiUiTest` launches
`MainActivity` with stored demo favorites; `checkScreen()` runs the
Accessibility Test Framework (`enableAccessibilityChecks()`, which under
Robolectric evaluates Views only, not composables) and `SemanticsChecks`
(every actionable node named, and ≥ 44 dp laid out if wholly on screen;
tested in `SemanticsChecksTest`). `:app`'s only instrumented tests are
the Play screenshots (`app/src/androidTest/…/ScreenshotTests.kt`, one test per motif —
favorites dark, search, favorites light, welcome). They run in **demo mode**
(`data/DemoMode.kt`, debug builds only, switched on by the tests: catalog and
status and history requests answer from `DemoFixtures` in `:core` — the bundled seed with
fixed statuses, the same picks as iOS — and the tests store the demo
favorites and onboarding state before each launch). `scripts/screenshots.sh`
installs app and tests, sets the SystemUI demo status bar (9:41), clears the
app data and sets the per-app locale per language (Android 13+), runs them,
pulls the shots and pillarboxes them to 1080 × 1920 on the app's ground into
`play/screenshots/` (other languages into `play/screenshots/<lang>/`); shot
on the Pixel 4 profile (1080 × 2280).

`local.properties` (gitignored) holds machine-local secrets read by
`app/build.gradle.kts`: `hissi.transitToken` (API Bearer token, becomes
`BuildConfig.TRANSIT_TOKEN`), `hissi.mapsApiKey` (manifest placeholder) and
`hissi.upload.*` (release keystore). Without them the build still works;
requests fail at runtime and the map snippet stays blank.

## Architecture

Two Gradle modules (`settings.gradle.kts`), versions in
`gradle/libs.versions.toml`. AGP 9 with built-in Kotlin for `:app`: the Kotlin
version in the catalog (2.4.21) is the one that compiles — the one AGP bundles
(2.2.10 in 9.5.x) is only the minimum. The compiler reads library metadata up
to one minor version ahead, which bounds Ktor, serialization, coroutines and
maps-compose. The Compose BOM is held back by `compileSdk` (37.0). Check the
comments in the catalog before bumping anything.

- **`:core`** (`com.a11yland.hissi.core`): pure JVM, no Android dependencies.
  Hand-ported from the iOS `Shared/` folder. Models (`MonitoredElevator`,
  `ElevatorStatus`, `ElevatorSummary`), the API client (`TransitApi` for
  network and pagination — every request carries the User-Agent
  `Hissi/<version> (Android)`, `AppUserAgent`, instead of Ktor's default —, `AccessibilityCloudClient` for pure parsing and
  joins), catalog handling (`CatalogCache`, `EquipmentCatalog`, `SeedCatalog`,
  `StatusMerge`), the status duration (`statusSince` on `Equipment` and
  `MonitoredElevator` — a real transition or null, never `updatedAt`; shown
  for disruptions only, `shownStatusSince`: the start of the span running
  now when it agrees with the status — none when a later span has already
  begun and ended, `currentSpan` then treats it as a span upstream never
  closed. "Datenstand" (`lastUpdate`) is the newest of the record's
  `updatedAt`, the span's `updatedAt` and its start, never the start alone. Upstream serves `current_status_span`
  empty and gives a running span a planned end a month ahead, so the
  targeted request selects the join `operational_status.status_spans` —
  the newest spans inline, `Elevator.inlineSpans` — and `joinTargeted`
  feeds them to the same `join` as the list fetch: one request carries a
  disruption's text and start, there is no second one. `StatusMerge` takes
  the record's date as it is, and with `replacingMetadata` (the app's
  records are seed-backed) also its source and operator names, so a stale
  name from an older seed goes; times are always
  relative, never a date — `MonitoredElevator.Age`: minutes, hours, days
  for two weeks, then weeks, months, years — for "seit …" in rows, detail
  and widget and for "Datenstand"/"Geprüft" alike), search (`SearchGrouping`, `SearchHighlight`,
  `StationAliases` — Hbf/Hauptbahnhof, Bhf/Bf/Bahnhof —,
  `TransitClassification`), `NearbyStations`, `DisruptionAlert` transition
  rules (in-app announcement), `StandingAlerts` (the background check's
  baseline, FR21a), `LiveStatus` (FR21, FR21b: session, end rules, the rows and the
  out-of-date phase of the live status the user starts), `ServiceBreak` (the nights to Monday through Friday, 00:00 to 05:00
  Europe/Berlin — one definition for the alerts, FR21a, and the disruption
  history, FR27), `DisruptionHistory` (FR27: the past disruptions of the last 90 days, the
  iOS rules, pure; a span without an end or with a planned end still ahead runs only while it is the newest
  one and the elevator is not reported as working, otherwise it is a gap;
  `DisruptionHistoryStore`, the 30-minute cache;
  `TransitApi.fetchStatusHistory` and `AccessibilityCloudClient.parseStatusHistory`),
  `StatusExpiry` (FR14a: the widget presents a status without a
  successful check for four refresh intervals as unknown), `AlertsHint` and
  `OemFamily` (Android only: which hint the alerts section shows, and the
  vendors whose autostart managers drop the job), `FeedbackLinks` (the
  "Barriere melden" issue form in the app's language with app, device and
  system prefilled, and the Play rating links `RATE_APP_*`), `FavoritesOrdering` (default `BROKEN_FIRST`, "Störungen zuerst":
  out of service, unknown, working, newest first within each group; it
  depends on the statuses, so `FavoritesRepository.update` re-derives it on
  every write, a refresh included; `RECENTLY_ADDED`, the former default,
  and `MANUAL` stay selectable; a list not in manual order moves to the new
  default once, `adoptBrokenFirstDefaultIfNeeded`), `FavoriteFeedback`
  (announcement subject and focus target after adding/removing a favorite),
  `WelcomeGate`, `ReviewGate` (FR18a: store rating, fixture `review_gate.json`),
  and `Palette` + `WcagContrast`
  (colours as hex strings so tests can compute contrast). Tests in
  `core/src/test` run against JSON fixtures in `core/src/test/fixtures/`
  shared with the iOS tests; do not edit fixtures here without the iOS side.
- **`:app`** (`com.a11yland.hissi`, applicationId `com.a11yland.Hissi`):
  - `MainActivity`: maps the palette onto Material 3 light/dark colour
    schemes, session-only theme override, provides `LocalDarkTheme`.
  - `data/`: `AppContainer` (hand-wired singletons, no DI framework; created in
    `HissiApplication`), DataStore-backed repositories (favorites, recents,
    onboarding, alerts, review: starts and last request, FR18a), `FavoritesRefresher` (the single refresh path for app,
    widgets and alert worker; the stored favorites double as status cache).
    Auto Backup keeps only the favorites DataStore (`backup_rules.xml`,
    `data_extraction_rules.xml`, FR4a); `BackupRulesTest` ties the path to
    `FAVORITES_DATASTORE_NAME`. That file is also the status cache, so
    `FavoritesRepository` drops the statuses of restored favorites before
    anything reads them (`MonitoredElevator.withoutStatus`, as on iOS): a
    marker in `noBackupFilesDir` is missing after a restore, and once after
    an update from a version without it.
  - `ui/`: one screen, no navigation library. `ContentScreen` switches between
    favorites, the nearby screen (`NearbySection`; a mode of its own, opened
    by the nearby button and the launcher shortcut, titled "In deiner Nähe"
    with the radius below, FR19a), the recent searches (`RecentsContent`:
    collapsed by default and again whenever the mode changes, their bulk
    delete inside the section, FR17a) and search results, based on
    `nearbyShown`, search focus and query. The favorites are the home
    screen (FR24): only there the app bar's navigation icon is the logo
    ("Über Hissi"); in every other mode a back arrow ("Favoriten anzeigen")
    stands in its place and returns to the favorites, dropping the query —
    the search field's X only clears the query. The detail screen (`ElevatorDetailScreen`) is a
    state-based overlay, and so is `StationScreen`, which a nearby row opens
    (all elevators of the station; a station's only elevator opens its detail
    right away). Back from it lands on the nearby list with the same rows
    (`NearbyListState`, held by `ContentScreen`) and without the keyboard. A
    station with several networks is titled by its name alone
    (`StationGroup.titleNetworks`, FR2). The detail ends with the past
    disruptions (`ui/DisruptionHistorySection.kt`, FR27; requested once per
    elevator through `AppContainer.disruptionHistory`, absent while loading,
    offline or after a failure). Durations come from `DisruptionHistory.parts`;
    dates are the one absolute time in the app. ViewModels: `MonitorViewModel` (favorites, refresh,
    order, alerts, onboarding) and `SearchViewModel` (two-phase search: instant
    from cached catalog or bundled seed, then live statuses). Map and Street
    View snippets use maps-compose in lite/display-only mode and hand off to
    the maps app. The store rating (FR18a) is asked from `ContentScreen` after a
    favorites refresh, at a calm moment; the Play call is one file,
    `ui/ReviewRequest.kt` (swap it for a no-op in an F-Droid flavour).
  - `widget/`: Glance widget `HissiWidget` (favorites, responsive sizes).
    There is no nearby widget: Android gives a widget no location while the
    app is in the background unless the user grants "Allow all the time"
    (a11yland/Hissi#32); the nearby launcher shortcut opens the nearby block
    instead.
  - `alerts/`: `DisruptionAlertsWorker` (periodic WorkManager job; quiet and
    baseline-keeping in the service break, FR21a) and
    `AlertNotifications` (one channel, one notification). The live status
    (FR21): `LiveStatusRepository` in `data/` holds the session and schedules
    `LiveStatusWorker` (every 15 min, for two hours at night too, no foreground
    service); `LiveStatusNotifications` posts the ongoing notification (Live
    Update from Android 16, removed by Android at the end time) and sets the
    alarm that redraws it as "möglicherweise veraltet"; `LiveStatusReceiver`
    takes the stop action and that alarm; once a check is overdue the title
    carries the marker too ("Möglicherweise veraltet: …"), because a chip or
    lock screen may show nothing else. A failed check is retried three times,
    then the 15-minute rhythm takes over. While it runs the standing alerts
    stay silent, so a change is announced once; both workers move the alert
    baseline, one check at a time (`AlertsRepository.withBaseline`), and it is
    written atomically. Behind the bell
    (`AlertsSheet`): "Benachrichtigungen" with the cards "Status immer sehen"
    (`ui/LiveStatusSection.kt`: for two hours, or permanently until the user
    stops it — Android only, quiet in the service break and no Live Update)
    and "Nur bei Änderungen melden" (standing alerts); the bell has three states (FR28). The hints under the
    alerts toggle (`ui/AlertsSection.kt`) follow `AlertsHint` in `:core`;
    devices of an `OemFamily` are pointed to the guide on hissi.app
    (`alerts_oem_guide_url`, anchor per family — permanent paths).
- **Data source:** transit.accessibility.cloud (Payload CMS, Bearer token):
  three flat collections (Elevators, StatusSpans, StopPlaces) fetched with
  depth=0 and joined locally; targeted `where[id][in]` fetch for favorites.
  `app/src/main/assets/seed-catalog.json` is the bundled seed (format 2, live
  ids, nationwide stations for the DB elevators), generated in Hissi-iOS and
  copied per release. Refresh cadence is 30 minutes
  (`RefreshInterval`).
- Platform-free logic goes into `:core` with a test; `:app` only maps it onto
  Android (string resources, Compose, Glance).

## Conventions

- UI language: German is the source (`res/values/strings.xml`), English in
  `res/values-en/`. Add every string to both. `:core` German labels are test
  vocabulary only; the UI uses string resources.
- No hard-coded colours in UI code: add them to `core/.../Palette.kt` with a
  `PaletteTest` assertion and read them through the colour scheme or
  `StatusUi.kt`.
- Status is always shape + word + colour, never colour alone; never show an
  unknown status as working.
- Permission prompts (location, notifications) only from a user tap.
- Comments explain why, often with the iOS counterpart. Keep that style.
- Conventional Commits with scopes (`feat(ui):`, `fix(a11y):`,
  `fix(nearby):`, `build:`, `ci:`, `docs:`).
- GitHub issues are mostly written in German.

## CI and release

- `.github/workflows/ci.yml`: on push to `main` and on pull requests (not
  for Markdown, `docs/` or `play/` changes), runs
  `./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`
  (Temurin 21; Robolectric's runtime jars cached with `actions/cache`): the
  `:core` tests, the `:app` UI tests on Robolectric, lint (errors fail;
  the accessibility checks are raised to errors in `app/build.gradle.kts`,
  no baseline), the debug APK and the unsigned release APK (so R8 runs
  before a release). On failure it uploads the reports as the
  `reports` artifact. No emulator runs.
- `.github/workflows/release.yml`: manual. Bumps `versionCode`/`versionName`
  in `app/build.gradle.kts`, runs the `:core` tests (only those: the `:app`
  UI tests and lint already gate every pull request and push to `main` in
  `ci.yml`) and builds the signed bundle
  (AAB) and the signed APK from repository secrets, uploads AAB, APK and R8
  mapping as the workflow artifact `hissi-<version>` and — with the
  `publish` input on (default) — from `main` only, commits the bump, tags
  `v<version>` and publishes a GitHub release with the three files. `main`
  requires verified signatures, so the bump commit and tag are created via
  the GitHub API (signed by GitHub), never `git push`. It refuses to publish
  while the seed or the test fixtures differ from Hissi-iOS `main`. With
  `publish` off it only builds: any branch, no commit, no tag, no release,
  the seed check a warning — the way to get a release-signed APK of a
  branch onto a phone. The APK carries the upload-key signature (Play
  re-signs with the app signing key), so a Play or debug installation has
  to go first. Play upload stays manual (`docs/android-distribution.md`).
- `.github/workflows/screenshots.yml` ("Screenshots"): manual (inputs:
  languages, default `de,en`; `open_pr`), runs `scripts/screenshots.sh` on an
  API 34 Pixel 4 emulator (reactivecircus/android-emulator-runner, KVM),
  uploads the shots as an artifact and, with `open_pr`, opens or rebuilds a
  `screenshots-update` PR (label `screenshots`, commit via the GitHub API)
  that replaces the shot sets in `play/screenshots/`. Never runs on its own:
  an emulator run is too slow for every pull request.
  Counterpart of the Hissi-iOS Screenshots workflow.
- `.github/workflows/seed-sync.yml` ("Seed sync"): compares `app/src/main/assets/seed-catalog.json`
  and `core/src/test/fixtures/` with Hissi-iOS `main`. On a push or pull
  request touching them it only warns; daily and on a manual run it opens or rebuilds a `seed-sync` PR
  that copies the iOS versions over (commit via the GitHub API, signed by
  GitHub). Needs "Allow GitHub Actions to create and approve pull requests"
  in the repo's Actions settings.

## Accessibility

- Target: WCAG 2.2 AA is required for every change; AAA is a bonus goal where feasible. Issues of both apps are tracked centrally in [a11yland/Hissi](https://github.com/a11yland/Hissi/issues) (Android-only ones with the `Android` label), not here; accessibility issues must also carry the `a11y` label.
- Read `ACCESSIBILITY.md` before any UI change and keep it updated (especially Known barriers).
- New or changed screens and controls get a UI test in `app/src/testDebug`
  (`checkScreen()` plus the semantics they promise); never baseline or
  suppress an accessibility lint finding.
- Every interactive element needs a name, role and state; decorative icons use
  `contentDescription = null`. After `clearAndSetSemantics` on an actionable
  element, re-add `role` and `onClick`.
- Targets at least 24 dp (AA floor), goal 44 dp; text in `sp` without fixed
  heights; gestures need an accessibility-action alternative; status changes
  that appear without focus go through a live region.
