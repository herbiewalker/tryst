# Tryst — Requirements

> **Status:** Live — shipped through **v0.7.9** (schema v23). The v1 scope below is fully
> implemented; post-1.0 work is tracked in [ROADMAP_FUTURE.md](ROADMAP_FUTURE.md).

## 1. Vision

A private, local-only Android app to log intimate encounters and surface fun, useful
insights — built so the user never has to trust anyone (no company, no cloud, no network)
with deeply personal data. Inspired by the iOS app *Nice*.

## 2. Principles (ranked)

1. **Privacy by architecture** — the app *cannot* leak data because it has no network access.
2. **User owns the data** — encrypted on-device; only the user can export/move it.
3. **Open source & auditable** — anyone can verify the claims above.
4. **Pleasant to use** — fast logging, attractive stats; privacy shouldn't feel like a chore.

## 3. Personas

- **Primary:** an individual tracking their own intimate life, possibly across multiple
  partners, who cares strongly that this data stays private even from people physically
  near them and from anyone examining the device.

## 4. Functional requirements

### 4.1 Encounters (core)
- **FR-1** Create / edit / delete an encounter.
- **FR-2** Fields (see [DATA_MODEL.md](DATA_MODEL.md) for full list): date & time, duration,
  partner(s), positions, location, protection used, satisfaction/orgasm rating, mood,
  initiator, free-text note, tags.
- **FR-3** Attach one or more **photos** to an encounter (stored encrypted; never in gallery).
- **FR-4** Browse encounters in a reverse-chronological history with quick filters.

### 4.2 Partners
- **FR-5** Create named or **anonymous** partners.
- **FR-6** Per-partner stats and history.
- **FR-7** Merge / archive / delete a partner (with clear handling of their linked encounters).
- **FR-21** Per-partner **demographics**: date of birth (→ derived age), ethnicity, height, body type,
  and location, alongside the existing sex / gender / relationship (D-36), plus an optional
  **orientation** picked from labels the user defines themselves (DEMO-1, D-59).
- **FR-22** A **self profile**: the user's own photo + the same demographics, edited from Settings and a
  "You" card on Partners; stored encrypted on-device like everything else (D-36).

### 4.3 Insights
- **FR-8** Aggregate stats: totals, frequency, streaks, averages, trends over time.
- **FR-9** Charts (e.g., frequency over time, breakdowns by partner/attribute).
- **FR-10** **Achievements / badges** for milestones; defined locally, no network.

### 4.4 Security & access
- **FR-11** App lock via **biometric and/or PIN**; required on launch.
- **FR-12** **Auto-lock** when app is backgrounded or after a configurable timeout.
- **FR-13** Redacted preview in the app switcher; screenshots blocked (`FLAG_SECURE`).
- **FR-14** First-run setup of the app lock — a distinct 6-digit **PIN** (biometric optional). The PIN
  protects the data-encryption key; there is no recovery if it's forgotten (see
  [SECURITY_DESIGN.md](SECURITY_DESIGN.md)). *Implemented as a PIN, not a passphrase (see DECISIONS D-12).*
  The PIN can be **changed** later (Settings → Security and privacy) without data loss — D-31.
- **FR-18** **Settings** is a short list ordered by importance (D-80, 0.7.9): Your profile, Security and privacy (change
  PIN, auto-lock FR-12, fingerprint, Photos privacy gates), Appearance and general (theme, haptics, calendar week
  start), Photos and Insights layout, Categories, Cycle tracking, Backup and restore, About, and Delete all data.

### 4.5 Discovery & exploration (v0.4.x)
- **FR-23** **Full-text search** across the encounter log (note + partner names + resolved category
  labels), with structured filter chips (date preset or custom range, partner, rating, photo) and a
  "More filters" sheet exposing every category, weekday, time of day, duration range, protection,
  mood, and initiator (SRCH-1 + SRCH-2, D-49). Results expand in place; recent queries persist in
  the encrypted DB and are **never** included in an exported backup (D-42).
- **FR-24** **Insights time scope** — the Insights tab recomputes every stat/tile/chart for a
  year, quarter, or a custom date range; achievements always stay lifetime-scoped (INS-2,
  D-44/D-45/D-46/D-47). Uses the same shared `DateScopeChips` as Search so the two never drift
  (D-48).

### 4.6 Photos (v0.5.x)
- **FR-25** A dedicated **Photos** tab gathering every image in the app: encounter photos plus
  per-partner and self-profile portrait albums (GAL-1..GAL-7, D-50/D-52). Five user-selectable
  layouts (justified date grid, mosaic, by-partner, People avatars, feed), pinch-zoom viewer with
  favourite, add-to-person, and set-as-avatar actions, plus a filters sheet reusing FR-23's dims. Selected
  photos and viewer deletes can be undone for a few seconds; the date layouts group by day, month or
  year (pinch past the density limits); a one-time tip introduces the gestures. The details sheet shows when it was taken, the file name, camera, lens, exposure and GPS coordinates (copy, or open in a maps app after a confirm), captured at import and kept through edits (META-2, D-60).
- **FR-26** A **portrait album per person** (GAL-6, schema v15). Any partner or the self profile
  can own a set of photos beyond the single active avatar; the avatar is picked from the strip and
  the album round-trips through the encrypted backup.
- **FR-27** **Optional blur gate** on the Photos tab (SEC-2, D-51). Off by default; when on, the
  gallery renders behind a "Show photos" cover and re-arms after a 30 s grace window, so quickly
  switching tabs doesn't keep re-prompting.

### 4.7 Backup & portability
- **FR-15** **Manual encrypted export** to a user-chosen file (password-protected).
- **FR-16** **Import** from a previously exported file (for new-phone migration).
- **FR-17** Full **wipe** ("delete all data") on its own page, gated by a **type-to-confirm** step
  (D-34); returns the app to first-run setup.
- **FR-19** **Unsaved-changes guard:** the partner and encounter editors prompt before discarding
  unsaved edits (incl. attached photos); they don't dismiss on a stray outside-tap or back-swipe (D-33).
- **FR-20** In-app **release notes**: a "What's new" screen and a one-time popup after each app update
  (bundled, no network — D-35).

### 4.8 Cycle tracking (0.7.x, optional)
- **FR-28** **Optional cycle tracking** (CYC-1, schema v20). Off by default; a Settings switch adds a
  Cycle tab, and turning it off hides the tab and keeps the data. Periods can be logged for the self
  profile or any active partner, with a start, an end (inclusive), a flow level for each day (spotting,
  light, medium, heavy) and a note. "Started today" (or another day) fills in the most likely length and
  flow from that person's own entered history, falling back to a standard 5-day pattern, and marks every
  filled-in value as estimated until someone enters it. Periods can't overlap for one person. Cycle data
  rides the encrypted backup and has its own "Delete cycle data" action; it stays out of Search and
  Photos. No fertile-window or contraception estimates, ever (not medical advice).
- **FR-29** **Cycle stats and predictions** (CYC-1, 0.7.1). Each person shows a usual cycle length (median
  of the last 6 start-to-start gaps, with shortest and longest) and a usual period length. The next period is
  estimated as a range once 3 cycles are logged, labelled an estimate, hidden when recent cycles vary by more
  than 9 days, and switchable off in Settings. No fertile-window or contraception estimates.
- **FR-30** **Periods on the calendar** (CYC-1, 0.7.2). Behind its own Settings switch (off by default), the Trysts
  calendar marks logged period days per person in that person's Insights color and, with predictions on, the likely
  start range of the next period from today on. The user picks whose periods show (none picked means everyone).
- **FR-31** **Person colors** (0.7.2, schema v21; reworked in 0.7.3, D-70). Every partner and the self profile has a
  color of their own, filled in automatically with the color fewest current people have and never changed after.
  The editors pick from a 24-color pop-up (colors someone else has show their initial and stay pickable) or a
  custom hue. The color is used on the calendar strip and the Insights People chart.
- **FR-32** **Who the cycle screens list** (0.7.3, D-71). People whose sex is set to Male are left off the Cycle tab
  and the calendar's "whose periods" choice, unless they already have periods logged. The Cycle tab says how many
  were left off.
- **FR-33** **Daily symptoms** (0.7.4, schema v22, D-73). One shared symptom list, built by the user with nothing preset
  and managed from Settings → Cycle tracking. On each day of a period a symptom can be logged as mild, medium or strong by tapping its chip.
  Symptoms are kept with their period, ride in the backup and are cleared by "Delete cycle data".
- **FR-34** **Cycle days on trysts** (0.7.5, D-74, no schema change). A tryst shows, under its date, the cycle day of each
  person in it who has periods logged (the user plus its partners), marked when it fell on a period. Search's More filters
  gain Period: any day, during a period, or not during one. All hidden while cycle tracking is off.
- **FR-35** **Cycle Insights** (0.7.6, D-75, no schema change). A hideable, reorderable Cycle card in Insights shows, for
  one person at a time (picked by chip), cycle and period length trends, flow mix, symptom counts and trysts during a
  period or not, under the Insights time window. Hidden while cycle tracking is off.
- **FR-36** **Orgasm details** (0.7.7, D-76, schema v23). Each orgasm, yours and each partner's, can carry one or more
  types from a user-built list (nothing preset) and finish locations from the shared finish list. Insights shows your
  types, partners' types and where partners finished; Search can filter and find trysts by type. The editor gives
  each orgasm one combined chip row, leaves out finish locations for anyone set as Female, and suggests chips from
  each person's own picks.
- **FR-37** **Wrong-PIN waits and biometric re-auth** (0.7.9, D-78, no schema change). After the 5th, 7th and 9th
  wrong PIN the pad is disabled for 30 s, 2 min and 5 min with a countdown, and from the 5th the lock screen
  warns how many more wrong PINs erase everything; the 10th still wipes. Fingerprint unlock is offered only on the
  same boot and within 72 hours of the last PIN entry; otherwise the lock screen asks for the PIN. While the PIN is
  being checked the lock screen shows an "Unlocking..." state.
- **FR-38** **Lock now** (0.7.9, RV-I3). Every main tab (Trysts, Photos, Insights, People, Cycle, Settings) has a lock
  button in its top bar, and a static launcher shortcut "Lock Tryst" locks without opening the app. The shortcut
  target has no screen and is not exported.
- **FR-39** **Locking never cuts off a write** (0.7.9, RV-R2). A lock keeps the database open for up to 5 seconds so a save,
  delete, backup or restore in flight can finish; a backup or restore also defers the background auto-lock. A CSV
  import counts as long-running and runs in one transaction; deletes still inside their undo window are committed
  before the database closes.
- **FR-40** **Nothing unlocked outlives the lock** (0.7.9, RV-R3). Every ViewModel created while unlocked, and what
  it holds (decrypted thumbnails included), is cleared when the session closes; a configuration change keeps them.

## 5. Non-functional requirements

- **NFR-1 (privacy)** No `INTERNET` permission; no analytics/ads/crash SDKs; `allowBackup=false`. Text fields ask
  the keyboard not to learn from them, and other apps' overlays are hidden while Tryst is open.
- **NFR-2 (security)** Encrypted DB (SQLCipher) + encrypted media; key never stored in plaintext.
  See [SECURITY_DESIGN.md](SECURITY_DESIGN.md).
- **NFR-3 (platform)** Latest Android (`targetSdk 36`); `minSdk 31` (Android 12).
- **NFR-4 (FOSS)** All dependencies open-source-license compatible.
- **NFR-5 (performance)** Logging an encounter is <3 taps to start; app cold-start unlock is snappy.
- **NFR-6 (accessibility)** Compose + Material 3 a11y: TalkBack labels, dynamic type, contrast.
- **NFR-7 (testability)** Repository/domain logic unit-tested; DB migrations tested.
- **NFR-8 (no data loss)** Schema migrations are non-destructive; export round-trips losslessly.

## 6. Explicitly out of scope (v1)

- Cloud sync / accounts / multi-device.
- Communication or sharing with other people.
- Disguise / decoy-PIN mode — **deferred**; leave architectural hooks, don't build.
- Wearable / Health Connect integration.
- Notifications/reminders (revisit later; must stay content-free if added).

## 7. Open decisions

Tracked in [DECISIONS.md](DECISIONS.md) — notably the encryption key model and license/distribution.
