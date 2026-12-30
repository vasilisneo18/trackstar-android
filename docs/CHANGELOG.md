# Changelog

All notable changes to the Trackstar Android app are documented here.

Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Entries are keyed by Play **versionCode** (with the user-facing versionName in
parentheses). Newest first.

## [Unreleased]

### Added
- **Sleep widget** on Home (added from Add widget): last night's sleep from Health Connect — time asleep,
  bed and wake times, the stages through the night (awake / REM / light / deep) and the week's nights,
  against a nightly goal. Tap for the Sleep sheet: any week or month, average, nights on goal, a bar per
  night and a night's stages. Needs `READ_SLEEP` — add Sleep to the Play Console Health apps declaration.

## [36] (1.4.0) — 2026-12-27
_Aligned with iOS 1.4.0: coach chat and sharing (iOS also ships its watch app). Also brings the update prompt and the
cancelled-session fix from 35, which was never sent for review (34 stayed live). Release notes for the store: below._

**Play release notes (en-US):**
```
• Chat with your coach, and share set notes with them
• Choose what your coach sees
• Continue a workout you finished too soon
• Bench busy? Do it later, then come back to it
• A daily steps goal
• See who leads each challenge on the tests card
• A fresh new app icon
• Share an activity on your own photo
• Coaches: a redesigned athlete profile
• Cardio is now Indoor, with a new machine picker
• The app tells you when an update is out
• Smaller fixes
```
### Added
- Coach chat: athlete↔coach messages; per-note "Share with coach" copies set notes and exercise
  comments in; a note card opens that workout's report.
- Continue workout: Home day card → Continue (resume live / quick log the rest), saved over the
  same workout.
- Do it later / Do it now in a live workout (⋯ menu, Up next).
- Daily steps goal (steps detail), progress on Home.
- Challenges on the tests cards (coach widget podium; athlete Home, last 30 days).
- Sharing with your coach (Profile → coach card → My Coach): workout plan on by default;
  workout history, diet, activities and profile details off until switched on. Coach dashboard
  shows "Not shared by …".
- Subscription: "Plan granted by <coach or Trackstar>" (remembered, no "Trackstar" flash).
- Share on a photo (activity → Share → Share image, ShareImageScreen): Map / Photo switch; take a
  photo or pick one; title, stats and a white Trackstar mark centred at the bottom; the route in
  white in an editing box (drag to move, corner dots or pinch to resize, Route to hide it).
  Opens as a LockedSheet so dragging the route never moves the sheet. Debug:
  --es activityDemo run --es sharePhoto <file>.
### Changed
- Notifications are asked for after signing in, once Home is up, not over the welcome screen.
- Stats, History and exercise progress count a session on the day it was done, like Home.
- Choosing a photo opens the phone's gallery app (Samsung Gallery, Google Photos…), with the
  system photo picker as the fallback.
- Home: the Plan session card has an X to hide it for that day.
- Launch splash: just the logo, animated — the ring draws round, then the star springs out of
  the middle, in the plan's colour.
- Welcome screen: the ring and star logo replaces the weightlifter; opening the app signed out
  (Android 12+), the launch logo glides up into place and the title and buttons fade in
  (SplashGate.handoff). The launch animation now waits for the app-open zoom and draws slower.
- Coach athlete profile redesigned (header, stats, capsule stepper, note cards).
- The Cardio card is now called Indoor; Choose a machine is a sheet with an X, collapsing
  title and machine tiles.
- My Coach sharing screen matches iOS (icons beside the titles).
### Fixed
- A missed session done on a later day shows on Home on the day it was done, marked "Planned for
  Friday"; the planned day shows it as "Done Saturday" instead of missed.
- Quick Log of a past day's session asks when it was done (that day or today), so it shows on
  the right day on Home.
- Photos from the camera or the library couldn't be read (CommunityStore.jpeg treated the
  bounds-only decode's null as "can't open"): share-on-a-photo, community post photos, diet
  import from a photo and the booking cover all failed. Fixed.
- Launch screen (Android 12+): the animated logo (ring, then star) is now Android's own launch
  screen (splash_logo_*.xml), so it shows the moment the app is tapped; it stays until Home has
  something to show (at most 3 s) and fades out with a slight zoom. The plan's colour is set for
  the next launch (Android 13+). The ring now closes completely. Android 8–11 keep the drawn one.
- Devices: reinstalling the app no longer lists the phone twice (the device id now survives
  reinstalls).
- QR code (Profile / My Coach): a double tap opened it twice, so the X seemed not to close it;
  scanning an invite now closes it once.
- Today's sessions strip (Book card / coach Session booking): no back button or snapping back
  once every session is done; the back button says Back.
- Booking cards (Home Book card, coach Home, Session booking widget, Team rows) reload when a
  booking push arrives while the app is open (PushEvents.bookingsChanged).
### Changed
- New launcher icon (ring and star on navy, plan colours) matching iOS; in-app logos and the
  pull-to-refresh logo match.
- Today's sessions strip redesigned: the session on now shown first with "40 min left", and ✓ Done. Debug demo: activityDemo=todayStrip.

## [35] (1.3.1) — 2026-12-13 — not released (draft; replaced by 36)
_iOS 1.3.1 parity: the day card on Home and the coach Team rows. Release notes for the store: below._

**Play release notes (en-US):**
```
• Home: today's workouts and activities in one card at the top
• Book card: cleaner look, and a notice when your coach is closed soon
• Coaches: Team rows show sessions booked this week, open tests and the next session
• A warning when you add a session at the same time as another
• Activity maps: start and finish points; the opened activity stays put while you pan the map
• Steps no longer asks for access on future weeks
• Cancelled sessions no longer show as on today
• Smaller fixes
```
### Added
- **Day card** — the day's logged workouts and recorded activities as one swipeable card at
  the top of Home (route map or exercises); activities load on Home even without the
  Activity widget.
- **Coach Team rows** — sessions booked this week, open tests (backend `waitingIds`) and the
  next session, only where they apply; "Session today" also counts bookings.
- **Activity maps** — green start and white finish dots on the card and detail maps.
- **Update prompt** — Play In-App Updates (immediate flow), once per new version.
- **Booking** — overlap warning; closed-soon notice on the Book card; a new week opens on its
  Monday (or today in the current week).

### Changed
- Plan session / Copy last week tiles use the iOS backdrops (indigo barbell, teal week strip).
- Book card and Session booking widget: cover as a banner, name / gym / coach below it.
- The Today pill sits inside the frosted header when Home is scrolled, like iOS.
- An opened activity is drawn in the app's window (LockedSheet): no see-through map, panning
  the map or scrolling never moves the sheet; it closes from the grabber, X, back or a tap
  above it.

### Fixed
- Steps: no "Check access" on weeks that haven't started.
- Activity detail: Delete activity clears the 3-button navigation bar.
- Cancelled sessions left out of the coach's Home strip, Session booking widget numbers, Team
  rows and the close-days warning.

## [33] (1.3.0) — 2026-12-11
_iOS 1.3.0 parity: coaching, booking and diet. Before release, update the Play declarations:
Health Connect weight (READ/WRITE_WEIGHT) and the health foreground service type (Cardio's
recording notification). Release notes for the store: below._

**Play release notes (en-US, 443/500):**
```
• Session booking: add sessions on several days at once; athletes book from Home
• New coach tab with widgets
• Tests & challenges for your athletes
• Diet: food search, barcode scan, import a plan from a PDF or photo
• Weight & BMI with Health Connect
• Cardio: treadmill, bike, rower, elliptical, stairs
• Popular routes near you
• Rearrange Home; Steps by week, month or year
• Edit an exercise mid-workout
• Choose which device to sign out
```
### Added
- **Session booking** — Session booking widget on the coach tab with a setup (business,
  gym, cover photo, rules, client alerts) and settings; clients' Book card on Home with the
  coach's cover and the day's booked sessions, turned on by itself the first time a
  client's coach takes bookings. Cancellation reasons, closed days, Restore session,
  cancelled sessions kept on both schedules, past days shown as Completed; booking pushes.
  Add a session on several days of the week at once; the open day's date under the day tabs.
- **Coach tab widgets** — Needs attention, Team this week, Templates, Check-ins, Tests and
  Session booking; rearrange / remove / Add widget; a start for coaches with no athletes;
  Add athlete in the top bar.
- **Tests and challenges** — coach tests and retests, results logged from Home.
- **Diet** — food search + barcode scan (EAN/UPC) in Add meal, grams or portions; import a
  diet plan from a PDF, photo, Word or text file; meal order and new meal types; AI Diet
  Planner swipe decks + include my workout plan; new Diet card on Home.
- **Weight & BMI widget** with Health Connect read / write.
- **Cardio** — treadmill, bike, rower, elliptical, stairs (indoor, step counter).
- **Popular routes**, rename an activity, drive trim / walk-run split (GPS only).
- **Steps sheet** — tap Steps on Home for any week, month or year; the empty card says why
  there are no steps and opens Samsung Health / Health Connect / Google Fit.
- **Devices** — choose which device to sign out at the 3-device limit; Settings › Devices.
- **Live session** — edit an exercise mid-session; asks about a workout left over 12 hours.

### Changed
- Home: rearrange by long-press and drag (replaces Pin); Add widget intros with sample
  data; live cards on top; past days show only what happened.
- Recorder: heading arrow, recenter above the card, collapsible card; Finish saves at once.
- Coach tab paints once, in place (cached booking profile, no spinner).
- Add widget sheet locked (X only) and clear of the system navigation bar.
- Pull to refresh with the logo; launch text in the plan's colour; profile plan card.
- **Community** behind the remote switch (trackstar.fitness/community/config.json), off.
- **Greek** switched off (`I18n.GREEK_ENABLED`): English for everyone, Language row hidden,
  `el` out of locales_config; Play notes English only.

### Fixed
- Stats crashed when the Steps card asked for Health Connect access (the streak card
  recreated it mid-request).
- Recorder: "Finding GPS…" no longer sticks while standing still before Start (the 3 m
  distance filter held back the accurate fixes; now every fix is taken).
- Maps blank in the Play build: fixed outside the app, by adding Play's app-signing SHA-1 to the
  Maps API key (2026-11-23). No code change.

## [30] (1.2.0) — 2026-11-20
_iOS 1.2.0 parity: activities, slopes and groups. Needs the Play declarations for
background location (recording), ACTIVITY_RECOGNITION (step sensor) and Health
Connect exercise / steps. Release notes for the store: below._

**Play release notes (en-US, 407/500):**
```
• Record runs, walks, hikes & rides with GPS: live map, pace, splits, elevation, steps
• Ski & snowboard: runs, lifts, vertical, top speed
• Groups: friends on a live map + leaderboard
• Share activities as images
• 870 exercises with photos
• Add exercises mid-workout, skip sets, set notes
• Recordings & workouts survive the app closing
• Customise your Home
• Now in Greek
• Free plan: 5 workouts a week
```
**(el-GR, 435/500):**
```
• Καταγραφή τρεξίματος, περπατήματος, πεζοπορίας & ποδηλάτου με GPS: χάρτης, ρυθμός, υψομετρικά, βήματα
• Σκι & snowboard: κατεβάσεις, αναβατήρες, μέγιστη ταχύτητα
• Ομάδες: φίλοι σε ζωντανό χάρτη + κατάταξη
• Κοινοποίηση δραστηριοτήτων ως εικόνα
• 870 ασκήσεις με φωτογραφίες
• Πρόσθεση ασκήσεων, παράλειψη σετ, σημειώσεις
• Οι καταγραφές σώζονται αν κλείσει η εφαρμογή
• Προσαρμογή Αρχικής
• Ελληνικά
• Δωρεάν: 5 προπονήσεις/εβδομάδα
```
### Added
- **GPS activities** — run / walk / hike / ride recorder on Google Maps with a
  foreground service (keeps recording with the screen off): distance, pace, 1 km
  splits, elevation (barometer when present). Steps counted by the phone's step
  sensor during the recording, saved with the activity; Health Connect as the
  fallback. Saved to Health Connect as an exercise session. Detail screen with route,
  splits, elevation profile, start / end time, steps and cadence.
- **Slopes** — ski / snowboard: runs vs lifts, vertical, top speed; piste maps and a
  bundled resort browser.
- **Hiking** — climb, descent, altitude, terrain map (trail browser behind the remote
  switch, off for now).
- **Groups** — QR / `trackstar://group/` links, live map while recording,
  leaderboard. Creating needs Bronze; joining is free.
- **Share an activity** as an image (same icon as iOS).
- **Exercise library** — about 870 exercises with photos and a muscle filter.
- **Live workout / Quick Log** — add an exercise mid-session (also added to the plan),
  skip sets / exercises, a note per set (Log Set + superset sheets), correct finished
  sets.
- **Recovery** — the recording (every ~10 s) and the live workout (on every change)
  are saved to the phone (`DraftStore`); after the app is closed the recording
  reopens paused and the workout returns to the mini-bar.
- **Home widgets** add / remove gallery; Diet as a Home card.
- **Greek** localization (`assets/i18n/el.json`); Accept-Language to the backend.
- **Log-in warning** before a fourth device logs out the oldest (`DeviceLimitPrompt`).
### Changed
- Free plan 5 sessions / week, 14-day history; Silver €4.99; no template cap on Gold;
  piste / trail maps are a paid feature.
- The minimized workout lives app-wide (`ActiveWorkout`), so it survives opening
  Profile / Diet / History; system Back minimizes it.
- Loading buttons: the shared spinner + "Saving…"-style text.
### Fixed
- A login rejected mid-recording no longer throws away the activity or the workout
  (`SignOutGuard`); a workout finished while signed out is queued and sent after the
  next log-in (the outbox kept it instead of dropping it on 401 / 403).
- Discard Session / minimize of the live workout when another screen opened on top.
- Stale unit tests brought up to date — all 161 pass.

## [27] (1.1.0) — 2026-09-14
_Ports the iOS 1.1.0 feature set. Requires the backend attendance endpoints in
production + Play declarations for Health Connect and location. Full detail in
`logs/v27.md`._
### Added
- **Apple Health steps (Health Connect)** — daily cumulative-curve card on the
  workout home (follows the swiped day) and a weekly bar chart on Stats with
  tap-to-inspect.
- **Workout home dashboard** — expandable session cards; empty-day "Plan your
  session" + one-tap copy-last-week; past-day steps / "No data" states; long-press
  pin; "Book a session" card with the coach's next open slots; "Today's booked
  session".
- **Gym attendance / check-ins (athlete)** — scan a gym QR (geofence) or coach
  session code to check in/out, month-grouped history, branded PDF export with
  in-app preview. Reached from Profile → Gym Check-In.
- **Coach attendance tools** — Check-Ins hub (Team tab): rotating session code,
  gym management (add + QR poster + delete), attendance roster grouped by date,
  per-athlete Team Attendance PDF.
### Changed
- **Week identifier pinned to ISO-8601** (Monday-first) so weeks match across
  regions/iOS — fixes Sunday sessions vanishing on US-style locales.
- Booking moved to the dashboard card (removed the nav-bar book button); attendance
  screens use a collapsing large-title; trial copy gated on real eligibility.
### Fixed
- Stale cross-week data (reports on future dates); "copy last week" duplicating on
  double-tap; check-in sending a stale location to the geofence.
### Dependencies
- Added Health Connect, fused location, and Guava (Health Connect ↔ CameraX
  `ListenableFuture` fix).

## [26] (1.0.0) — 2026-08-29
### Changed
- Rebuild to publish a Google Play Billing Library **8.0.0**–compliant bundle
  before the Aug 31 2026 deadline. No functional changes vs. 25 — legacy bundles
  (v24 and earlier) had shipped Billing 7.x via RevenueCat 8.10.1.

## [25] (1.0.0) — 2026-08-24 — first production release
### Added
- **Bronze credits for coaches.** Bronze Grants screen listing athletes the coach
  granted Bronze to ("granted by me"), with swipe-to-revoke (athlete → free, credit
  refunded, RevenueCat entitlement revoked).
- **Grant Bronze on connect.** A branded choice popup ("Grant Bronze / Skip this one")
  shown on all three connection paths — Email, QR scan, and QR "My QR" / Share Link.
  Invite-link joins stamp the invite so the credit is spent when the athlete accepts.
### Fixed
- Session-expiry **logout loop** that pushed the login screen repeatedly:
  `TokenAuthenticator` now signals expiry only once across concurrent 401s, and
  navigation skips re-entry when already at Landing.

---

_Earlier releases (versionCode ≤ 24) predate this changelog._
