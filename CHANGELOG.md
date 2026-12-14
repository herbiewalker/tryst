# Changelog

All notable changes to Tryst are recorded here. The format is loosely based on
[Keep a Changelog](https://keepachangelog.com/). Each released version must stay in sync across
three places:

- this file,
- `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (F-Droid release notes), and
- `ReleaseNotes.all` in `app/src/main/java/app/tryst/ui/whatsnew/ReleaseNotes.kt` (in-app "What's new").

On every release: bump `versionCode`/`versionName` in `app/build.gradle.kts`, add the new fastlane
`<versionCode>.txt`, prepend a `ReleaseNote` (newest first), and add a section below.

## [Unreleased]

- About now says plainly to use Tryst at your own risk: no warranty, no liability for loss or damage including lost
  data, and keep your own backups.

## [0.7.9] — 2026-12-13 (versionCode 31)

Includes the 0.7.8 lock and durability fixes, which weren't released on their own.

### Settings
- **Settings is a short list now** (D-80). Security and privacy, Appearance and general, Photos and Insights layout,
  Categories, Cycle tracking, and Backup and restore each open their own page. Delete all data sits last, in red.
- The two Photos privacy gates moved under Security and privacy, and fingerprint unlock is a switch.
- Categories are listed alphabetically. The Gallery settings are now called Photos, like the tab.
- What's new moved inside About, along with the note on how your data is protected. The Lock now row is gone; the
  lock button in the top bar does the same.
- **Clearer explanations.** The privacy note now says fingerprint can't rescue a forgotten PIN and that ten wrong PINs
  erase everything; PIN setup and Security say so too. Reset preferences now says it turns cycle tracking off. Cycle
  estimates warn against using them to prevent or plan a pregnancy. About states there's no warranty and where the
  source is, and notes that original photos stay where they were.
- The welcome screen no longer says fingerprint unlock can save data behind a forgotten PIN, and mentions the wipe.

### Security
- **Auto-lock after a picker or camera** (RV-S2). Leaving Tryst from a photo, camera or file picker could leave it
  unlocked until Android closed it. It now locks after 5 minutes away.
- **Delayed auto-lock** (RV-S1). With a delay set, Android could pause the timer and the app came back unlocked.
  The time away is now checked when you return.
- **Keyboards** (RV-S3) are asked not to learn anything typed in Tryst, and backup password fields are marked as
  passwords.
- **Overlays** (RV-S7). Other apps' floating windows are hidden while Tryst is open. This adds the
  `HIDE_OVERLAY_WINDOWS` permission, which grants no data access.
- **Copied coordinates** (RV-S8) are marked sensitive, so the clipboard preview doesn't show them.
- **Wrong-PIN waits** (RV-I1, D-78). Someone mashing the keypad could erase everything in seconds. After the 5th,
  7th and 9th wrong PIN the pad now waits 30 s, 2 min and 5 min, with a countdown, and from the 5th the lock
  screen says how many more wrong PINs erase everything. The 10th still wipes. Each try is counted before it is
  checked.
- **Fingerprint unlock needs a recent PIN** (RV-S6). Fingerprint is offered only on the same boot and within 72
  hours of the last PIN entry. After an update, the first unlock asks for the PIN once.
- Key copies in the vault are cleared from memory on every path (RV-S10, part).

### Changed
- The lock screen shows an "Unlocking..." state while the PIN is checked (UX-1, issue #15).
- **A lock button** (RV-I3) sits in the top bar of every main tab, and the launcher gets a "Lock Tryst" shortcut
  (long-press the icon). Both lock at once.
- **Locking waits for a save** (RV-R2). A lock while a save, delete, backup or restore is running shows the lock
  screen at once but lets that work finish first (up to 5 seconds), so nothing is left half-written. A backup or
  restore also holds off the background auto-lock until it ends. The photo key is now kept once per session and
  cleared on lock (RV-S10).
  A CSV import is now all or nothing, and photos deleted just before a lock stay deleted instead of coming back
  because the undo window had not run out.
- **Locking drops every screen's state** (RV-R3). Screens opened while unlocked, and the decrypted photo
  thumbnails they held, stayed in memory after a lock. Each unlocked session now has its own store that is emptied
  when it closes. Rotating still keeps what you were typing.

### Fixed
- **Key file writes** (RV-R1) are forced to disk before replacing the old file, so a crash or power loss can't
  leave it empty.

### Build
- The manifest guard is now an allowlist of permissions and exported components (RV-C2). CI also builds the release
  APK, checks that no log call survived into it (RV-C1), runs with read-only access and pins its actions (RV-C3).
- Auto-lock rules moved into a tested `AutoLockPolicy` (RV-C5). SECURITY_DESIGN now leads with the design as built
  (RV-S12).

## [0.7.7] — 2026-11-28 (versionCode 30)

### Added
- **Orgasm details** (0.7.7, D-76, schema v23). Each orgasm, yours and each partner's, can now have one or more
  types and finish locations. Types come from your own list, with nothing preset, under Settings, Manage orgasm types,
  or added right from the editor. Partners use the same finish list as you. In the editor, each orgasm has one row
  of chips mixing types and finish locations, with a "1st orgasm", "2nd orgasm" heading when there's more than one,
  and More… shows the two lists separately. Finish locations are left out for anyone set as Female. The suggested
  chips learn from each person's own picks. Insights' Orgasms card adds your types, partners' types and where
  partners finished, and Search can filter by type and finds types by name. Older backups restore as before.

### Changed
- The per-orgasm "Ejaculation" rows in the editor are now one combined row per orgasm, holding types and finish
  locations together.

## [0.7.6] — 2026-11-27 (versionCode 29)

### Added
- **Cycle Insights** (0.7.6, D-75). A new Cycle card in Insights, shown while cycle tracking is on. Pick a person
  with the chips at the top to see their cycle and period lengths over time, how their logged days split by flow,
  which symptoms came up most, and how many trysts with them fell during a period. The Insights time window
  applies, and the card can be hidden, moved and restyled like the others.

### Fixed
- **Bar chart labels.** Labels in a bar chart may take two lines, and when any can, all do, so the bars keep
  one baseline.

## [0.7.5] — 2026-11-27 (versionCode 28)

### Added
- **Cycle days on trysts** (0.7.5, D-74). A tryst now shows, under its date, where each person in it was in their
  cycle that day: "day 2 of a period" or "cycle day 14", for you and for each partner on it with periods logged.
  Search's More filters gain **Period**: any day, during a period, or not during one, where "during" means anyone
  in the tryst was on a logged period. Nothing new is stored, and it all hides when cycle tracking is off.

## [0.7.4] — 2026-11-27 (versionCode 27)

### Added
- **Daily symptoms** (0.7.4, D-73, schema v22). One symptom list for everyone, built by you with nothing
  preset, under Settings → Cycle tracking → Symptoms or from "Edit symptoms" on a period. On each day of a period, tap a
  symptom to log it as mild, again for medium, then strong, then off. Symptoms are kept with the period, so
  deleting a period deletes them, and removing a symptom from the list removes it from every day. They ride in
  the encrypted backup, and "Delete cycle data" clears them too.

### Fixed
- **Release script encoding.** `release.ps1` read `app/build.gradle.kts` as ANSI under Windows PowerShell 5.1
  and wrote it back as UTF-8, so the file's banner was double-encoded on every release and the file grew to
  4 MB, too large for lint. The file is restored and the script now reads it as UTF-8. Two comments in
  `PartnerEditScreen.kt` with the same damage are fixed too.

## [0.7.3] — 2026-11-25 (versionCode 26)

### Changed

- **Everyone gets their own color.** Each person now has a color of their own, so two people's periods in the same month never show up in the same color on the calendar. People who don't have one yet get the next unused color when you unlock or restore, and a new partner starts on one. Colors never change on their own. The editors show one Color row; tap it to pick from a pop-up, where a color someone else already has shows their initial; you can still pick it if you want two people to share. Automatic is gone.
- **A new set of person colors.** Twenty-four colors: twelve bold ones spread out so the first few people get the most different ones (blue, orange, green, pink, then the rest), then twelve deeper or lighter shades for when more people come and go over the years. If you need more, Custom shade at the bottom of the pop-up lets you slide to any hue. Partners you've archived keep their color, but someone new can be given it once every color is in use by people you still see. Insights charts use the bold twelve. A color picked from the old set shows as "Custom shade" until you change it.
- **The Cycle tab skips people set as Male.** Anyone whose sex is set to Male no longer shows on the Cycle tab or in "Whose periods to show". People with no sex set, and anyone who already has periods logged, still show. A short note says how many were left off.

## [0.7.2] — 2026-11-25 (versionCode 25)

### Added

- **See a backup before you restore it.** After you enter the password, Tryst now shows what the backup holds (when it was made and by which version, how many trysts, partners, photos and periods, and whether your settings are in it) and asks before changing anything.
- **A warning before a restore would lose data.** If you choose Replace with a backup made before something you now use (for example a backup from before cycle tracking, on a phone with periods logged), the preview says exactly what would be deleted and offers Merge instead.
- **Check a backup.** Settings → Backup & restore → Check a backup opens a backup file with its password and reads every part of it, including every photo, without restoring anything. Use it to make sure a backup you've stored somewhere still works.
- **Backups now record when and with which version they were made**, and the restore summary counts periods too.
- **Pick a color for each person.** Partners and your own profile now have a Color choice (16 colors, or Automatic, which keeps the color picked from the name as before). The color is used for that person's period strip on the calendar and in the Insights People chart. A color that came in from an import shows as "Current color" until you change it.
- **Periods on the Trysts calendar (CYC-1).** Settings → Cycle tracking → Show on the Trysts calendar adds a thin strip along the bottom of each period day, in each person's color (the same color Insights uses for them). With predictions on, an outlined strip marks the days the next period is likely to start, from today on. A short legend under the calendar names who is shown. "Whose periods to show" picks people; picking nobody shows everyone. Off by default, and the switch rides the settings backup.

### Fixed

- **Restored settings take effect right away.** Restoring a backup that includes your settings used to leave the theme, cycle tracking and the rest unchanged on screen until Tryst was restarted. They now apply as soon as the restore finishes.
- **A backup from a newer Tryst is refused clearly.** Restoring a backup made by a newer version now stops with "this backup is from a newer version", naming the version it needs when the backup says, before anything changes, instead of failing with an unclear error or quietly leaving out data this version doesn't know about.
- **The calendar no longer goes blank after a restore.** If the people picked under "Whose periods to show" no longer exist (after a restore or Delete all data), the calendar shows everyone again, matching what Settings says.

### Changed

- **Database schema v21.** The profile gets an optional color column; nothing existing changes. A backup made in this version won't restore into older versions of Tryst.

## [0.7.1] — 2026-11-25 (versionCode 24)

### Added

- **Cycle stats and predictions (CYC-1, closes issue #8).** Each person in the Cycle tab now shows their usual cycle length (with the shortest and longest recent cycle) and their usual period length. Once three cycles are logged, Tryst estimates when the next period will start and shows it as a range, labelled an estimate. It stays hidden when recent cycles vary by more than 9 days, and says so. If the range has passed, it says how many days ago the period was expected. Settings → Cycle tracking → Show predictions turns estimates off. There are no fertile-window or contraception estimates.

## [0.7.0] — 2026-11-25 (versionCode 23)

### Added

- **Optional cycle tracking (CYC-1).** Off by default. Settings → Cycle tracking → Track periods adds a Cycle tab. Log a period for yourself or any partner with one tap ("Started today" or "Another day"). Tryst fills in the most likely length and flow for each day from that person's own history, or a standard 5-day pattern until there's enough, and marks those days as estimated. Tap a person to see their periods, and open one to change the dates, set the flow for any day, or add a note. "Ended today" sets the real end. Cycle data is encrypted like everything else, is included in backups, and has its own Delete cycle data action in Settings. Turning tracking off hides the tab and keeps the data.

### Changed

- **Database schema v20.** Two new tables for cycle data; nothing existing changes. A backup made in this version won't restore into older versions of Tryst.

## [0.6.6] — 2026-11-24 (versionCode 22)

### Fixed

- **Bar charts in Insights show the real heights (issue #9).** Every bar used to fill the chart, so the bars all looked the same even though the numbers above them differed. Each bar is now sized against the tallest one.
- **Each Insights section only offers chart styles it can draw (issue #9).** Activity and Satisfaction are over time, so they offer Bars and Line. People, What you did, Vibe, Initiator and Details are breakdowns, so they offer Bars and Donut. Orgasms mixes both and keeps all three. Picking Donut on Activity used to quietly show bars instead. A saved style a section no longer offers shows as Bars.

### Internal

- **App smoke test (TEST-1).** An end-to-end Compose test runs the real app on the emulator: first-run setup, lock, a wrong PIN refused, unlock, log a tryst, and check it was saved. Plus a test that bar heights follow the counts and unit tests for the per-section chart styles.

## [0.6.5] — 2026-11-03 (versionCode 21)

### Added

- **A backup reminder (BKP-2).** Settings now shows when your last backup was exported, and the Trysts tab shows a "Back up now / Later" card when you have real data and either have never exported one or the last export is 30 or more days old. "Later" keeps it quiet for a week. It appears only once you have a handful of entries.
- **Clear progress and results for backups (QOL-9).** Exporting or restoring now shows what stage it is at, with a photo counter, and keeps the screen on until it finishes. When it ends you get a summary: how many trysts, partners and photos were exported or restored, and the file size for an export. Failures say what actually went wrong (wrong password, not a Tryst backup, a newer backup than this app, a damaged file, or a full phone) and that nothing on your phone was changed.
- **The calendar keeps your place (QOL-8).** Opening a tryst and coming back no longer snaps the calendar to this month or flips you to the list; it stays on the month, week and day you were on. It returns to today after a few minutes away. Tapping a day and then the add button now starts the new tryst on that day.
- **Rotate from the photo strip.** In the partner and profile editors, tap a photo in the strip and you can now rotate it left or right, as you already could in the full-screen viewer. Its thumbnail refreshes everywhere, including the Photos tab.

### Fixed

- **Old photos that were stored sideways now draw upright.** Many older phone and scanner photos carry an orientation tag that Tryst used to ignore, so they showed on their side. They now show the right way up in the grid, the viewer, the Photos mosaic and the details sheet, and rotate and crop work on the picture you actually see.
- **The photo viewer no longer closes when you rotate the screen.** It stays on the same photo.
- **Failed actions now tell you.** If a rotate or crop fails, a photo can't be added to someone's album, or a photo can't be read when you save a tryst, a short message says so instead of nothing happening.
- **Photo tiles read better to a screen reader.** Each says the date, who is in it, and whether it is a favourite, not just "Photo".
- **Setting a photo as a profile picture no longer copies it or resets its date.** The avatar now points at the existing photo, so the photo stays in its spot in the gallery with its date, caption, favourite mark and details, and no duplicate appears at today's date. Replacing or deleting an avatar can no longer delete a photo that still lives in an album or on a tryst, and deleting a photo clears any avatar that pointed at it. Adding a photo to another person's album also keeps the original's date, favourite mark and caption.

## [0.6.4] — 2026-11-03 (versionCode 20)

### Fixed

- **Album photos can be favourited and captioned.** The heart and the caption note did nothing for photos in a person's album (for example older photos you added to a partner), because only photos attached to a tryst could carry them. Album photos now have both: the viewer's heart works, the Photos tab's favourites filter and bulk favourite include them, and captions are searchable. The photo details sheet also refreshes its size right after you rotate or crop.
- **Photos you import keep their location and camera details.** The old photo picker stripped GPS from every photo; imports now use the system file picker, which hands over the original. The details sheet shows when it was taken, the file name, camera, lens, exposure and coordinates, with *Copy* and *Open in Maps* (after a confirm). The details are stored with the photo, so rotating or cropping no longer loses them, and photos you already have are read the first time you open Photos. Tryst still has no permissions and no network, so there is no place name or map tile.
- **Back from a photo returns to the photo grid.** The system back gesture in the full-screen viewer used to leave the Photos tab entirely and land on the calendar; it now just closes the viewer, like swiping down.

### Changed

- **Swipe up on a photo to see its details.** Pulling the photo up slides the details panel in under your finger and lifts the photo with it, instead of closing the viewer, as in Google Photos. Swiping down with the details open hides them first; a second swipe down closes the viewer.

## [0.6.3] — 2026-11-01 (versionCode 19)

### Added

- **Tooltips on icon-only buttons (QOL-6).** Long-press (or hover, on a tablet or with a stylus) any toolbar or icon button to see what it does. Covers the Photos, Trysts, Insights, Search and Partners screens and the photo viewer.
- **Themed launcher icon.** The T-heart now has a monochrome layer, so Android 13 and newer tint it with your wallpaper colours when themed icons are on.
- **Completionist achievement (ACH-1).** A new badge that unlocks once every other achievement is unlocked, dated the day the last one landed. It counts toward the "X of N" total on Insights, and it relocks whenever a release adds new achievements.
- **Group the Photos grid by day, month or year.** In the date and mosaic layouts, keep spreading your fingers past the smallest tiles to group by month, then year; pinch in past the biggest tiles to group by day. The choice is remembered.
- **A one-time tip on the Photos tab** about long-press-and-drag selecting and the pinch levels. Dismiss it with *Got it* and it never returns.

### Changed

- **Deleting photos can be undone.** Deleting from the viewer or from a selection no longer asks first. The photos disappear at once, an *N photos deleted · Undo* bar appears for six seconds, and they are removed for good when it closes. Leaving the Photos tab inside that window still deletes them.
- **Smoother photo viewing.** Double-tap zoom now animates, and the viewer shows the grid thumbnail at once while the full photo decodes. Grid thumbnails are cached in memory for the session, so scrolling back is instant.

## [0.6.2] — 2026-10-31 (versionCode 18)

### Added

- **Orientation on partners and your profile (optional).** Settings → Manage orientations is a list
  you write yourself, with nothing preset. Pick one on a profile or a partner and clear it any time.
  Deleting a label removes it from everyone who had it. It shows on the Partners list and is included
  in encrypted backups; older backups restore with it empty.

### Changed

- **Database schema v17 (additive).** Upgrading keeps all your data. A backup made in this version
  can't be restored into an older version of Tryst.

## [0.6.1] — 2026-10-31 (versionCode 17)

### Fixed

- **Swiping between photos works again.** In the full-screen viewer, a one-finger swipe on a photo
  did nothing, because the zoom handler swallowed every drag. Swipes now reach the pager, and zoom
  and pan still work. Once you start panning a zoomed photo, the gesture stays a pan, so
  overshooting the edge no longer flips to the next photo; a fresh swipe from the edge does.

### Added

- **Delete from the photo viewer.** A trash button in the viewer asks for confirmation, then removes
  the photo. If it was the last one in the set, you land on the one before it.
- **Swipe down to close the viewer.** The photo follows your finger and the background fades. Let go
  early and it snaps back.
- **Drag to select photos.** Long-press a photo, then drag across others to select a run. Start on a
  selected photo to deselect a run instead. Dragging to the top or bottom edge scrolls the grid as
  you go. Works in the date grid, the mosaic and the feed.
- **Fast scroller for the Photos tab.** A thumb shows at the right edge while you scroll. Grab it
  and drag to jump through the whole timeline, with a month and year bubble showing where you are.

### Changed

- **Tidier viewer toolbar.** Add to person, set as partner photo and open tryst moved into a More
  menu so the toolbar no longer crowds the photo counter.
- **Zoom follows your fingers.** Pinch zooms about the point between your fingers and double-tap
  zooms about where you tapped, instead of always about the centre. A zoomed photo can no longer be
  dragged off screen.
- **Smoother paging.** The photos either side of the current one are prepared ahead of time.

## [0.6.0] — 2026-09-30 (versionCode 16)

### Added

- **Settings survive backup/restore (QOL-5).** Theme, general, Insights-layout, and Photos-layout
  preferences now ride the encrypted backup — container format bumps to v2, and a v1 backup still
  imports fine (the settings section is purely additive). An "Include my settings" toggle on the
  export dialog (default on), and a new "Reset preferences to default" action on the Reset-data
  page, deliberately scoped to spare the Photos privacy-gate toggles so a casual reset can't
  silently weaken a chosen privacy setting.

### Changed

- **Color refresh tied to the app icon.** Purple warmed toward the launcher icon's own violet, the
  icon's pink (sampled directly off its gradient) promoted to secondary, and the app's second,
  redundant green retired down to one minor tertiary accent. Covers both light and dark themes;
  dark-mode surfaces now fold into the icon's plum family instead of the previous cooler
  near-black.
- **Save gets real weight.** The encounter editor's Save action — the single most-used button in
  the app — is now bold and primary-tinted instead of matching Cancel's plain text styling.
- **Settings screen redesigned.** Every row (profile, PIN, backup, category management, danger
  zone, about) is now a borderless icon-plus-title row instead of a full-width bordered button,
  matching the standard Android settings pattern instead of reading like a form.
- **Corner radii unified.** Cards, thumbnails, and chips across the app now route through the
  theme's shape scale instead of one-off hardcoded radii; the one deliberate exception (dense
  photo-grid tiles) is now a named constant instead of a repeated literal.

## [0.5.8] — 2026-09-06 (versionCode 15)

### Changed

- **New app icon.** Replaces the placeholder-flame mark that had been shipping since v0.2. The
  new icon is a T-heart glyph on a pink-to-purple gradient, wired up as an Android adaptive
  icon (foreground PNG at all five densities + background-colour fallback) so launcher shape
  masks — circle, squircle, teardrop — render cleanly on Android 12+. The foreground is padded
  so the mark lands inside the safe zone; the surrounding gradient is synthesised from the
  icon's own edge colours so the join is seamless. F-Droid store icon updated to match.

## [0.5.7] — 2026-08-31 (versionCode 14)

### Added

- **Optional re-auth to open the Photos tab (SEC-2 tier 2).** Off by default. Turn it on in
  **Settings → Gallery → Require re-auth for Photos** and the Photos tab asks for a biometric
  or the device screen lock before it opens — on top of the primary app lock. Aimed at the
  "phone unlocked in someone's hand" case, not phone-lost/stolen (the app lock still covers
  that). Uses the OS-native `BiometricPrompt` with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`, so
  it works whether biometrics are enrolled or only the screen lock is set. **No new crypto** —
  it's a presence check, not a DEK-touching path. The toggle hides itself on devices with no
  biometric and no screen lock (the OS reports no authenticator available).
- **Re-auth grace window.** A quick tab switch away and back within the window skips the
  re-prompt. Same option set as the blur grace (Immediate / 15s / 30s / 1 min / 5 min,
  default 30s).

### Internal
- `BiometricPromptHelper.confirmPresence(…)` — new presence-only overload that skips the
  `CryptoObject` path and allows `DEVICE_CREDENTIAL` as a fallback. `canConfirmPresence(ctx)`
  is used by Settings to gate whether the toggle even appears.
- `GalleryPreferences.requireReauthForPhotos` + `reauthGraceSeconds` prefs; new
  `GalleryAuthState` singleton mirrors the existing `GalleryRevealState` (in-memory,
  per-process, not persisted — fresh launch always re-prompts if the pref is on).
- `GalleryScreen` renders a new `AuthGate` cover above the existing `BlurGate` when the pref
  is on and no recent auth exists.

## [0.5.6] — 2026-08-31 (versionCode 13)

### Added

- **Photo captions show under the tile too (CAP-1b).** When the existing
  **Show date · partner under tiles** setting is on (Settings → Gallery), a caption's first
  line is drawn as a second line under the tile in the date grid and by-partner layouts. The
  **Feed** layout renders up to two lines of caption under the date row. Long captions are
  ellipsized so tile heights stay predictable; the viewer still shows the full text.

## [0.5.5] — 2026-08-31 (versionCode 12)

### Changed

- **CSV import is now its own full-screen route** (**Settings → Import from CSV**). It was
  previously an `AlertDialog` capped at 460dp with an inner scroll; the promoted route shows
  every mapping field at once, a "N rows detected" summary card, an inline hint about what
  column formats parse cleanly, and the file picker lives right there so re-picking a
  different CSV doesn't need a trip back to Settings.
- **Bulk photo reassign uses a full-screen tryst picker** with a search field. Was a scrollable
  `AlertDialog` capped at 360dp — a big log made it painful. Search folds the same way as the
  main tryst search (accent- and case-insensitive) and matches against the target's date and
  partner names.

### Internal
- New `CsvImportScreen` (`ui/settings/`) + `Routes.CSV_IMPORT` + nav wiring. `SettingsScreen`
  now owns only the entry-point button; the file picker + parse + mapping UI all live on the
  route.
- `ReassignPicker` in `ui/gallery/GalleryScreen.kt` replaces the private `ReassignDialog`
  composable — a full-screen `Dialog(usePlatformDefaultWidth = false)` overlay (the same
  pattern `PhotoCropper` uses) with its own `TopAppBar`, search field, and `LazyColumn`.
- D-57 records the QOL-7 audit outcome: only these two dialog surfaces qualified as
  substantial multi-field forms; every other dialog is a proper picker/confirm/menu and stays.

## [0.5.4] — 2026-08-31 (versionCode 11)

### Added

- **Edit photos in place.** From the photo viewer, a new pencil action opens an Edit sheet with
  **Rotate 90° left**, **Rotate 90° right**, and **Crop…**. Rotate applies immediately; Crop
  opens a full-screen editor with corner handles and aspect presets (Free / 1 : 1 / 4 : 3 /
  16 : 9). Edits replace the encrypted blob in place, so nothing else in the app needs
  re-threading. Embedded EXIF (camera, GPS coordinates) is dropped in the re-encode — a natural
  strip-on-edit safeguard that aligns with D-51's "no strip on import, strip on export/edit"
  hook. There is no undo.

### Internal
- New `PhotoTransforms` (`data/media/`): pure `Bitmap`/`Matrix` helpers (rotate, crop, encode
  JPEG q92) plus JVM-testable rect math (`FractionalRect`, `computeCropRectPx`, `snapToAspect`,
  `clampRect`) so the crop UI's snap-to-aspect logic doesn't need an emulator to verify.
- New `EncounterRepository.replacePhotoBytes(media, bytes, mimeType)` and
  `PersonPhotoRepository.replaceBlobBytes(blobId, bytes)` — both stage the new blob via
  `EncryptedMediaStore.saveStaged` and then `promoteStaged` atomically, so a failure mid-encrypt
  leaves the live blob untouched.
- `GalleryViewModel.photoRevision` + `photoBustKey` — a per-blob revision counter that pairs
  with the blob id in every loader/cache-key. On edit the counter bumps, decoded ImageBitmap
  caches re-load, and the aspect-ratio cache entry is invalidated.
- New `PhotoEditor` composables — `EditPhotoSheet` (bottom sheet) and `PhotoCropper` (full-screen
  Dialog with corner handles and aspect chips).

## [0.5.3] — 2026-08-31 (versionCode 10)

### Added

- **Photo captions.** Every attached photo can carry a short user-typed note, edited from the
  photo viewer. Where the editor appears is a Settings choice
  (**Settings → Gallery → Photo captions**): the info panel, a new top-toolbar button, both
  (the default), or off. Captions are folded into the same search index as tryst notes, partner
  names, and category labels, so typing a caption phrase surfaces the tryst it belongs to.
  Round-trips through the encrypted backup for free.

### Internal
- Schema **v16** (`MIGRATION_15_16`): adds `media.caption TEXT NULL`. Pure additive DDL; a fresh
  Room CREATE also makes it nullable, so no `defaultValue` mirror is needed (the D-53 rule
  applies only to NOT-NULL additions).
- New `SearchField.PHOTO_CAPTION` in `EncounterSearch`; captions across an encounter's photos are
  aggregated into that field and matched folded (accent- and case-insensitive) like every other
  text source.
- New `CaptionEntryPoint` enum + `GalleryPreferences.captionEntryPoint` (default `BOTH`) drive
  which viewer surfaces render the caption UI. `OFF` hides the UI entirely but data still rides
  in the backup and still fires search hits.

## [0.5.2] — 2026-07-30 (versionCode 9)

Quality-of-life + audit-cleanup patch. Every fix here came out of the v0.5.1 on-device
validation walkthrough (`docs/audits/2026-07-30-session-validation.md`) or the audit
nice-to-haves. Nothing that shipped in v0.5.1 has yet reached F-Droid, so this is still
the first "publicly landing" release for everything since v0.4.0.

### Added

- **Add a new category on the fly.** Every catalog list in the encounter editor — acts,
  positions, kinks, toys, occasions, finish locations — now has an "Add a new one…" field
  at the bottom of its More… sheet. Type a name, tap Add, and it's saved AND selected for
  the current tryst. Adds are visible in Settings → Categories immediately afterwards,
  just like anything added there.
- **"Replace my current data with the backup" checkbox** on Import (Bundle-E Q1, default on).
  When on, the backup restore first wipes every row in the app before inserting the backup
  rows — all inside a single DB transaction, so a mid-restore failure rolls both halves back
  and leaves your data exactly where it was. Then the restored blob-id set becomes the "keep"
  filter for a media dir sweep so old encrypted files that no row references any more get
  cleaned up too. Off keeps the previous merge behaviour (advanced — leaves cross-refs to
  local-only encounters dangling on any partner id shared with the backup).

### Fixed

- **Back button on the People-drill for self.** Drilling into "You" from People used to
  render no top-bar back button AND swallow the system-back gesture (`_drilledPartnerId`
  was `"self"`, which isn't a real partner id, so `drilled` collapsed to false). The
  self-drill now shows the same DrillBar as any partner drill.
- **Partner/profile avatars from older backups render again.** `PersonPhotoStrip` only
  iterates the v15 `person_photo` table; blobs stored the pre-v15 way (`partners.photoMediaId`
  from a v13/v14 backup) had no matching portrait row, so the strip looked empty. Both
  editors now auto-adopt the legacy blob as a portrait row on first open — reuses the
  existing encrypted file, no re-encryption. Idempotent, no schema bump.

### Internal
- `PersonPhotoRepository.adoptExistingBlob(kind, ownerId, blobId)` — insert a portrait row
  for an already-encrypted blob. Used by the two editor VMs to heal legacy avatars.
- `BackupManager.restoreDatabase` refactored to `restoreDatabaseIntoTx` — no longer opens its
  own transaction; the caller owns the tx so wipe+restore commit atomically.
- `EncryptedMediaStore.deleteOrphans(keep)` — sweep every live `<id>.enc` whose id isn't in the
  keep set. The wipe-first import path uses this after the DB commit succeeds.
- Deleted 5 truly-orphan string resources: `settings_general` and `settings_insights` (Q2/Q3,
  freed by the this-cycle Settings resection), plus `partner_change_photo`,
  `partner_remove_photo`, `profile_you_initial` (dead before this session, no callers).
  Lens 7 also flagged 6 more but those are `<plurals>` used via `R.plurals.*` (SearchScreen,
  GalleryScreen, GalleryFiltersSheet, MoreFiltersSheet, EncounterCard) — kept.

## [0.5.1] — 2026-07-30 (versionCode 8)

Bug-fix release. Cluster came out of the v0.5.0 post-release audit
(`docs/audits/2026-07-30-*`) — every finding here was in code that shipped
in v0.5.0 but had never been F-Droid-published, so no user ever installs
the buggy v0.5.0 as long as the F-Droid MR merges after this tag.

### Fixed

- **Photos → drilling into "You" no longer leaks partners' portraits.** The
  filter that let a self-drill include solo tryst photos was also (wrongly)
  letting every partner's portrait album through. Now only the self portrait
  passes; every partner's portraits stay out. Same fix covers toggling the
  advanced "Include solo" chip on its own.
- **Photos search bar now narrows portraits.** Typing a name used to return
  that partner's tryst photos plus every other partner's portrait album,
  because the text query only filtered encounter-derived photos. Portraits
  are now matched by the (case+accent-folded) owner display name.
- **"Set as partner avatar" from the photo viewer** now stores the new
  avatar as part of that partner's portrait album — so the strip in the
  partner editor renders a checkmark on the current avatar and lets you
  delete it from the strip. Previously it created a fresh blob no
  `PersonPhotoEntity` referenced.
- **Deleting the portrait that is the current avatar** now nulls out
  `photoMediaId` in the same coroutine, so partner (or profile) rows no
  longer end up pointing at a deleted blob. Applies to both
  `PartnerEditViewModel` and `ProfileViewModel`.
- **Backup restore is now atomic.** Previously `restoreDatabase` committed
  its DB transaction on the first ZIP entry (`data.json`); if a subsequent
  `media/<id>` entry failed mid-loop (disk full, truncated container), the
  DB was fully swapped with rows pointing at blobs that had never been
  written — surfaced only as a generic "Import failed" toast, so from the
  user's perspective it looked like silent data loss. New flow drains the
  entire ZIP into memory (`data.json`) + a staging directory (`<id>.enc.staging`),
  then promotes every staged blob into place, THEN commits the DB. Any
  failure before the DB commit leaves the on-disk media dir and DB untouched;
  a `finally` block sweeps leftover `.staging` files.

### Internal

- `EncryptedMediaStore` gains staging support (`saveStaged` / `promoteStaged` /
  `clearStaged` / `clearAllStaged`) — the primitive the atomic-restore
  pipeline is built on. Same Zip-Slip guard as `fileFor`; `promoteStaged`
  atomically renames when possible and falls back to copy-delete for
  cross-fs edge cases.
- `PersonPhotoRepository.deleteByBlobId` now returns `Boolean` so callers
  can distinguish "the blob was a portrait and got cleaned up" from "the
  blob wasn't tracked as a portrait — you may need to delete it directly".
  `GalleryViewModel.setAsPartnerAvatar` uses the new return to route
  legacy pre-v15 avatar-blob cleanup to `PartnerRepository.deletePhoto`
  while portrait-tracked avatars go through the portrait path.
- **ProGuard: `Log.w` and `Log.e` now stripped in release too.** The prior
  rule only stripped `v/d/i`, so the `Log.e("TRYSTIMPORT", …, e)` line
  added last session survived R8 in release. Today's exception messages
  are benign but shipping `e.message` + a full throwable to logcat on a
  release APK is exactly the release-log leak vector CLAUDE.md
  hard-constraint #4 forbids. R8's `-assumenosideeffects` eliminates the
  whole call site including argument evaluation. Verified: the literal
  string `TRYSTIMPORT` is absent from `classes.dex` in the release APK.

## [0.5.0] — 2026-07-30 (versionCode 7)

### Added
- **Photos gallery.** A new **Photos** tab gathers every photo you've attached to a tryst into one
  browsable place. Choose how it looks in **Settings → Gallery** — grouped by date, a flat grid, grouped
  by partner, or a large feed — plus how many columns and newest- or oldest-first; your choice is
  remembered. The gallery stays clean: just a search and a filters button at the top. Search and the full
  filter set narrow which photos show. In the by-partner layout, each section is headed by that partner's
  photo and name. Tap any photo for a full-screen viewer: swipe between photos, pinch to zoom, and jump
  straight to the tryst it belongs to. Nothing leaves your device, and the viewer is screenshot-blocked
  like the rest of the app.
- **Multi-photo albums per person.** Add several photos to any partner or your own profile from the new
  **full-screen partner editor**, and pick any of them as their avatar. Portraits appear in the Photos
  gallery alongside encounter photos (partner filter includes them; structured filters like date/rating
  drop them since they have no tryst-side data). Round-trip through your encrypted backup.
- **Solo tryst photos count as photos of You.** In By-partner and when drilling into your own
  profile from the People layout, photos from solo trysts now appear under You alongside your
  self-profile portrait album — instead of hiding in a nameless "Solo" bucket. Nothing changes
  in the encounter log; only how the gallery groups those photos.
- **Add a photo to someone's photos, from the viewer.** A new action in the photo viewer copies
  the current photo into any partner's or your own portrait album — the source stays exactly where
  it is. Handy when someone was in a photo but wasn't listed on the tryst, or when a solo shot
  should also live under a partner. The photo shows in People → that-person right away, and can
  be set as their profile picture from the strip.
- **Photo details.** An info button in the photo viewer shows a photo's embedded details when present —
  when it was taken, its dimensions, the camera, and coordinates if the photo carries them. Read straight
  from the photo on your device; nothing is sent anywhere.
- **Blur photos until tapped** *(optional, off by default).* Turn it on in Settings → Gallery and the
  Photos tab opens blurred behind a "Show photos" tap, so your photos never appear the instant you open
  the tab — handy when you might hand your unlocked phone to someone. Popping to another tab and back
  within about half a minute keeps them showing; after that it re-blurs.
- **Favourite photos.** Tap the heart in the photo viewer to favourite a photo, and use the heart in the
  Photos tab to show only your favourites. Favourites are included in your encrypted backup.
- **Select and act on many photos at once.** Long-press a photo to start selecting, then favourite,
  remove the favourite, delete, or **move photos to a different tryst** — all in one go.
- **Two more gallery layouts.** **Mosaic** lays photos out in tidy justified rows at their true shapes
  (like Google Photos), and **People** shows your partners' and your own profile photos as a browsable
  grid of avatars — tap one to view it full-screen.
- **Gallery niceties.** Pinch the grid to change how many columns it shows; open a partner's photos in one
  tap from the Partners list ("View photos"); start a **slideshow** from the viewer; jump around a set with
  the new **filmstrip** strip; and set any photo as a partner's picture straight from the viewer.

### Fixed
- **Photo viewer counter no longer hides behind the action row.** The "N / M" counter used to
  sit in the middle of the top bar; as more actions were added to the right it started to overlap.
  It now lives next to the Close button on the left, so adding more actions later can't hide it.
- **Restoring an older backup on a fresh install now works.** A fresh install created the `media.favorite`
  column without the DEFAULT clause the v13→v14 migration sets, so importing a pre-v14 backup on a
  brand-new phone hit a NOT-NULL constraint on that column. Room's fresh CREATE now carries the same
  `DEFAULT 0` as the migration; the "move to a new phone" flow is unblocked.
- **Partner card subtitles** no longer show a stray "Â·" — the middle dot between sex/gender/age
  fields in the Partners tab renders correctly again ("Man · Age 39", not "Man Â· Age 39").

### Internal
- Import failures now log the underlying exception (`Log.e("TRYSTIMPORT", …)`) instead of silently
  showing a generic "Import failed" toast — the previous swallow made debugging the media-favorite
  restore bug above much harder than it needed to be.
- `BackupManager.restoreDatabase` now backfills any NOT-NULL column the backup row lacks with the
  live table's SQL DEFAULT (from `PRAGMA table_info`) — belt-and-braces for the media-favorite class
  of bug, so a future migration that adds a NOT-NULL column and forgets `@ColumnInfo(defaultValue=…)`
  on the entity still restores older backups cleanly. Columns without a SQL DEFAULT still fail loudly
  rather than getting a fabricated value.
- Schema **v14** (`MIGRATION_13_14`): adds `media.favorite INTEGER NOT NULL DEFAULT 0`.
- Schema **v15** (`MIGRATION_14_15`): adds the `person_photo` table (id / ownerKind / ownerId /
  mediaBlobId / addedAt, indexed by owner) for portrait albums. Additive DDL only.

## [0.4.0] — 2026-07-11 (versionCode 6)

### Added
- **Search.** A search icon on Trysts opens a dedicated search screen. Type to match against a tryst's
  note, its partners, and its acts, positions, places, occasions, kinks, toys, and mood. Multi-word
  queries match across fields in any order, and matching ignores case and accents (`cafe` finds *Café*).
- **Search filters.** Narrow results by date window (last 7 / 30 / 90 days, this year, or a **custom
  date range**), partner, rating, and whether the tryst has a photo. Sort by newest, oldest, highest
  rated, or longest. When nothing matches, Tryst offers to widen whichever filters are active.
- **More filters.** A "Filters" chip opens a sheet with the rest of what you can narrow by: acts,
  positions, kinks, toys, occasions, place, protection, mood, who started it, weekday, time of day,
  a duration range, whether the tryst has a note, and whether to include solo trysts. Each toggle
  applies immediately and the sheet shows a running "Show N results"; the chip carries a count of how
  many extra filters are on, and "Reset" clears just these without touching your date/rating/partner
  chips.
- **Results expand in place.** Tap a result to see the whole tryst — full note, every category, and its
  photos — without opening the editor. Because search looks at fields the card doesn't show, each result
  says which field your query hit, and the matched words are highlighted.
- **Recent searches**, stored in the encrypted database like the rest of your data — never in plain
  settings files, and deliberately **never included in an exported backup**. Only searches you actually
  submit are remembered, the last 8 are kept, and you can remove them individually or clear them all.

- **An Insights time range.** Controls at the top of Insights recompute every stat and chart for the
  window you pick — **year, then quarter, then a custom date range** if you need one. Your choice is
  remembered. Charts now show the window's own months rather than always the last twelve.
  - **Search narrows dates exactly the same way**, with the same three controls.
  - **Achievements are never scoped** — they always count your whole history, and say so.
  - Tiles that can only mean "as of today" (*This month*, *This year*, *Current streak*, *Days since
    last*) step aside while a range is selected, instead of quietly reporting something else.
  - A range with no trysts says so ("No trysts in 2021") rather than looking like an empty app, and a
    section with nothing in it keeps its card ("Nothing logged in 2024") instead of vanishing.

### Internal
- New shared `EncounterFilter` query layer (`data/filter`) — one reusable, JVM-tested way to select a
  subset of the log by date/partner/category/rating/duration/photo/note. Search and the Insights scope
  are its first consumers; the photo gallery and selective erase are next.
- `InsightsEngine.compute()` takes a `scope: DateRange?`. Several figures were computed against *today*
  rather than against their input (trailing-12 month buckets, per-month average, streak, days-since), so
  a scope had to reach the engine rather than merely filter what was handed to it.
- Schema **v13** (`MIGRATION_12_13`): adds the `recent_searches` table. Additive DDL only; no existing
  row is touched.

## [0.3.2] — 2026-07-03 (versionCode 5)

### Changed
- **Every category is now fully yours — nothing ships as a compiled-in catalog** (F-Droid content
  policy — the maintainer asked for empty predefined lists). Tryst no longer bakes any category into
  the app; instead it **pre-populates a few neutral starter entries as ordinary, editable rows** you
  can rename or remove like anything else: acts start with *Kissing* and *Cuddling*, occasions with
  *Date night* and *Anniversary*, finish locations with *Didn't finish* and *In condom*; kinks,
  positions, and toys start empty. Occasions and finish (ejaculation) locations became
  **customizable too** this release. Nothing you logged is lost: on first launch after the update,
  every entry you used from the old built-in lists is converted into your own entry with the same
  meaning (schema v12, automatic migration — including the per-orgasm finish-location data), still
  fully counted in insights and achievements and still pickable when logging.
- Restoring an **older backup** performs the same conversion automatically.

### Added
- **A dedicated management page for every category** — Settings → Categories now opens a full,
  polished page per category (acts, kinks, positions, toys, occasions, finish locations) where you can
  add, rename in place, or remove your entries, replacing the old pop-up dialogs.
- **Custom occasions and finish locations** — add your own under Settings → Categories, stored the same
  id-based way as acts/kinks/positions/toys (schema v12).

## [0.3.1] — 2026-07-03 (versionCode 4)

### Changed
- **The built-in positions and toys are now a small, non-explicit starter set** (F-Droid content
  policy — the same rework already done for acts and kinks in 0.3.0). Nothing you logged is lost: on
  first launch after the update, every position or toy you used from the old built-in lists is
  converted into a **custom** entry with the same meaning (schema v11, automatic migration), still
  fully counted in insights and achievements and still pickable when logging. Built-ins you never used
  simply leave the picker — re-add anything you miss under **Settings → Manage custom positions / toys**.
- Restoring an **older backup** performs the same conversion automatically, so pre-update backups keep
  working without resurrecting the old built-in ids.

### Added
- **Custom toys** — add your own toys under **Settings → Manage custom toys**, just like custom acts,
  kinks, and positions. They appear alongside the built-ins when logging and count fully toward
  insights and achievements. (Toys are now stored the same id-based way as acts/kinks/positions —
  schema v11.)

## [0.3.0] — 2026-07-02 (versionCode 3)

### Changed
- **The built-in acts and kinks catalogs are now a small, non-explicit starter set** (F-Droid
  content policy — the app ships without predefined explicit labels). Nothing you logged is lost:
  on first launch after the update, every entry you ever used from the old built-in lists is
  converted into a **custom** act/kink with the same meaning (label derived from the internal id,
  e.g. "Foot play"), still fully counted in insights, search, and achievements, and still pickable
  when logging (schema v10, automatic migration). Built-ins you never used simply leave the picker —
  re-add anything you miss under **Settings → Manage custom acts / kinks**.
- Restoring an **older backup** now performs the same conversion automatically, so pre-update
  backups keep working without resurrecting the old built-in ids.

### Added
- **Rename custom entries** — custom acts, kinks, and positions can now be renamed in place
  (Settings → Manage custom …). Renaming keeps the entry's identity, so every logged encounter
  follows the new label. Handy for polishing the auto-derived labels from the catalog conversion
  (e.g. turning "Sixty nine" back into "69").
- **Custom kinks** — add your own kinks under **Settings → Manage custom kinks**, just like custom
  acts and positions. They appear alongside the built-ins when logging, and count fully toward
  insights and achievements. (Kinks are now stored the same id-based way as acts/positions —
  schema v9, an additive migration; your existing kinks are untouched.)
- **Setting: open Trysts in calendar view by default** (Settings → General). The per-session
  list/calendar toggle still works as before; this just sets which one you land on.
- **Your most-used options surface inline** in the encounter editor. Each category (acts, positions,
  protection, places, kinks, toys, occasions, mood, ejaculation) now shows the choices you pick most
  often without opening "More…" — learned from your own history, no setup. Everything else stays one
  tap away under "More…".

## [0.2.0] — 2026-06-21 (versionCode 2)

### Added
- Redesigned **Trysts calendar**: tonal day chips with an activity heatmap, a month/week toggle, and
  swipe to change month/week.
- A subtle outline ring marks **today** on the calendar.
- **Ejaculation location** is now multi-select per orgasm, with an "in the shower" option.
- New **location**: "Friend / family's place" (for time at someone else's home).
- Several new built-in **positions** and **acts** to choose from.

### Changed
- "Watching porn" moved from **Acts** to **Kinks & BDSM** (existing entries are migrated automatically).
- Clearer oral-position names: "Oral - Kneeling", "Oral - Standing", "Oral - Laying down".
- "Ball sucking / teabagging" is now "Ball sucking / ball play".
- A "lingerie" label tidy-up in the editor.

### Fixed
- **Haptics** now actually buzz when enabled in Settings (the feedback was being silently suppressed on
  many devices). If your phone's system "vibrate on touch" is off, that still takes precedence.

### Notes
- Your history is preserved across all of the above. After updating, **re-export your backup** so a
  future restore keeps the new naming (restores don't re-run migrations).

## [0.1.0] — 2026-06-13 (versionCode 1)

First public release.

- Everything stays on this device — no account, no sync, and no internet access at all.
- Encrypted SQLCipher database and encrypted photo storage, locked behind your PIN with optional
  biometric unlock and auto-lock on background.
- Rich encounter and partner logging, with on-device Insights and Achievements.
- Manual, password-encrypted backup/restore for moving to a new phone.
