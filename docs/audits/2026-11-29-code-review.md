# 2026-11-29 code review: work items

> **Status:** open. Base: `main==abac578` (v0.7.7, versionCode 30, schema v23). Reviewed by reading the code; the
> emulator pass was not run (see "Not tested"). Placement on the release plan: [ROADMAP_FUTURE.md](../ROADMAP_FUTURE.md),
> "Hardening from the 2026-11-29 code review" (D-77).

Every item below is written so one code session can pick it up cold: what's wrong (with file and line at `abac578`),
the fix, the tests that prove it, and when it's done. IDs are stable; reference them in commits and the CHANGELOG
(`RV-S1`, `RV-R1`, …). Line numbers drift: search for the quoted symbol if a line has moved.

**Severity:** High = a real exposure or data loss a user could hit · Medium = next release · Low = hygiene/polish.
**Prefixes:** S security · R reliability · P performance · C build/CI · I ideas (features).

## How to work an item

- The CLAUDE.md hard constraints win over anything here. No item may add a network permission, a telemetry
  dependency or plaintext storage. RV-S7 adds `HIDE_OVERLAY_WINDOWS`, a normal non-network permission; widen the
  anti-leak guard's allowlist for it in the same commit (RV-C2).
- Instrumented tests: emulator only (`$env:ANDROID_SERIAL="emulator-5554"`); `checkSafeTestDevice` enforces it.
- Any change to `vault.json`, the DB key, or the `.tryst` format needs a migration path for existing installs and
  an instrumented test that upgrades a real old-format artifact. Never strand a user's data.
- Done means: code + tests green (`testDebugUnitTest`, `connectedDebugAndroidTest`, `lint`, `detekt ktlintCheck`,
  `checkNoNetworkDebug`), docs touched where the item says, and the release notes trio (CHANGELOG, `ReleaseNotes.kt`,
  fastlane changelog) updated when the release is cut.
- Items marked **verify** state a hypothesis from reading code. Confirm it first; if it doesn't reproduce, record
  that here and close the item.

## Index

| ID | Sev | Title | Release |
|----|-----|-------|---------|
| RV-R1 | High | Write `vault.json` durably (AtomicFile + fsync) | 0.7.8 |
| RV-S1 | High | Delayed auto-lock can be skipped (timer frozen/deferred) | 0.7.8 |
| RV-S2 | High | Picker/camera grace can leave the app unlocked indefinitely | 0.7.8 |
| RV-S3 | High | Stop keyboards learning entries; password fields as passwords | 0.7.8 |
| RV-S7 | Med | Hide overlay windows over the PIN pad | 0.7.8 |
| RV-S8 | Low | Mark copied coordinates sensitive | 0.7.8 |
| RV-C1 | Med | Build and check the release variant in CI | 0.7.8 |
| RV-C3 | Med | Workflow permissions + SHA-pinned actions | 0.7.8 |
| RV-C5 | Low | `AutoLockPolicy` + vault counter tests | 0.7.8 |
| RV-S12 | Low | Bring SECURITY_DESIGN in line with the code | 0.7.8 |
| RV-I1 | — | PIN backoff before the self-wipe | 0.7.9 |
| RV-I3 | — | Lock-now control | 0.7.9 |
| RV-S6 | Med | Require the PIN after reboot and every 72 h | 0.7.9 |
| RV-R2 | Med | Don't tear the DB down under in-flight work | 0.7.9 |
| RV-R3 | Med | ViewModels may outlive a lock (**verify**) | 0.7.9 |
| RV-S10 | Low | Key-material hygiene | 0.7.9 |
| RV-P3 | Med | One shared encounters flow + narrow queries | 0.8.0 |
| RV-P6 | Low | Insights recompute cost (watch item) | 0.8.0 |
| RV-S5 | Med | Backup password strength + header as AAD (joins SEC-1) | 0.8.1 |
| RV-R4 | Med | Delete a failed export; open with `"wt"` | 0.8.1 |
| RV-I4 | — | Auto-verify every backup | 0.8.1 |
| RV-R5 | Low | Roll staged restore blobs forward on unlock | 0.8.1 |
| RV-S9a | Low | `PRAGMA secure_delete` (joins DEL-1) | 0.8.2 |
| RV-R8 | Low | Orphan-blob sweep | 0.8.2 |
| RV-I2 | — | "Strip location from new photos" toggle | 0.8.3 |
| RV-R6 | Low | Refresh photo metadata after an edit | 0.8.3 |
| RV-R7 | Low | Editor: lossless rotate, region-decoded crop | 0.8.3 |
| RV-P1 | High | Encrypted thumbnails + single-pass decode | 0.8.4 |
| RV-P4 | Med | One session-scoped thumbnail cache | 0.8.4 |
| RV-R9 | Low | Atomic `promoteStaged` | 0.8.4 |
| RV-S4 | Med | Harden the lockout counter / KEK | 0.9.0 |
| RV-P2 | Med | Raw SQLCipher key (skip the second KDF) | 0.9.0 |
| RV-S9b | Low | Per-blob media keys (crypto-shred on delete) | 0.9.0 |
| RV-S11 | Low | Move usage metadata out of plaintext prefs | 0.9.0 |
| RV-C2 | Med | Invert the network guard into a permission allowlist | any (with RV-S7) |
| RV-C4 | Med | Dependabot + OSV scan | any |
| RV-C6 | Low | CI-built unsigned release + published hash | any |
| RV-P5 | Low | Baseline profile (= PERF-1) | any |

---

## 0.7.8: lock & durability patch (no schema or format change)

### RV-R1 · High · Write `vault.json` durably

**Problem.** `Vault.atomicWrite` (`core/security/Vault.kt:144`) does `tmp.writeText()` then `tmp.renameTo(file)` with
no fsync. Its fallback, when the rename fails, is a plain non-atomic `file.writeText(content)`. On f2fs/ext4 with delayed
allocation, a power loss or kernel panic soon after the rename can leave a renamed **zero-length** `vault.json`. That
file is the only wrapped copy of the DEK, so the DB and every photo become permanently undecryptable. Every wrong PIN
rewrites the file (`setAttempts`, line 139), so the exposure isn't limited to setup. `BiometricVault.store` (line 69)
uses plain `writeText` too; that's lower stakes, since biometrics can be re-enrolled, but it should match.

**Fix.**
1. Replace `atomicWrite` with `android.util.AtomicFile`: `startWrite()` → write bytes → `finishWrite(stream)`, which
   fsyncs before the rename, and `failWrite` on exception. Read through `AtomicFile.readFully()`, which also recovers
   from the `.bak` it keeps during a write.
2. Delete the non-atomic fallback.
3. Use the same helper for `bio.json`.
4. Migration: none. `AtomicFile` reads the existing `vault.json` as-is. Remove any stray `vault.json.tmp` on init.

**Tests.** Extend `VaultTest` (androidTest): setup → wrong PIN ×3 → unlock still works; a leftover `vault.json.tmp`
or `.bak` from an "interrupted" write still unlocks. A unit test can't simulate power loss, so note the reasoning in
the test's KDoc.

**Done when** no code path writes `vault.json` or `bio.json` without fsync-before-rename.

### RV-S1 · High · Delayed auto-lock can be skipped

**Problem.** With a non-zero timeout, `SessionManager.onAppBackgrounded` (line 163) launches
`delay(timeout); lock()` on `lockScope` (`Dispatchers.Default`). Android 12+ freezes cached apps, and Doze defers
work, so the delay may not run while the user is away. When they return, `onAppForegrounded` (line 181) cancels
`pendingLock`, possibly before the overdue timer ever fires. The app then reappears **unlocked** after hours. If the
timer does win the race, the user sees the app flash and then lock.

**Fix.**
1. In `onAppBackgrounded`, record `backgroundedAt = SystemClock.elapsedRealtime()`. That clock keeps counting in deep
   sleep, which wall-clock timers don't do reliably.
2. In `onAppForegrounded`, *before* cancelling: if `backgroundedAt != 0 && elapsedRealtime() - backgroundedAt >=
   timeout`, call `lock()` synchronously, then clear the marker. `ProcessLifecycleOwner.onStart` runs before the first
   frame of the resumed activity, so the unlocked UI is never drawn.
3. Keep the coroutine timer as a backstop. It still helps when the process isn't frozen (for example, the key leaves
   memory sooner).
4. Put the decision in a pure `AutoLockPolicy` (RV-C5) so it's JVM-testable with a fake clock.

**Tests.** RV-C5's policy tests. Manual: timeout 1 min, background, `adb shell am freeze`-style wait of 15 min (or
just leave the emulator idle), reopen: lock screen, no flash of content.

**Done when** returning after the timeout always shows the lock screen first, regardless of process freezing.

### RV-S2 · High · Picker/camera grace can leave the app unlocked indefinitely

**Problem.** `suppressNextAutoLock()` (line 154) sets a 2-minute window. The next `onAppBackgrounded` sees it,
clears it and **returns without locking or scheduling anything**. Sequence: open the photo picker or camera (Tryst
stops, and the suppression is consumed), then press Home from the picker. Tryst gets no second `onStop`, because it's
already stopped, so it stays unlocked in the background until the process dies. Callers: `EncounterEditScreen.kt:170`,
`PersonPhotoStrip.kt:83`, `ProfileViewModel.kt:103`, plus any gallery/picker launch sites.

**Fix.**
1. On a suppressed background, still record `backgroundedAt`, and schedule the lock at
   `max(AUTO_LOCK_GRACE_MS, configuredTimeout)`.
2. On foreground, apply RV-S1's check using that effective timeout. A normal picker round-trip comes back well within
   2 min and stays unlocked; a wander-off locks.
3. Keep the suppression one-shot.

**Tests.** `AutoLockPolicy` cases: suppressed + return in 30 s → unlocked; suppressed + return in 5 min → locked;
suppressed + immediate timeout configured → grace applies only once.

**Done when** no sequence of picker or camera launches leaves the app unlocked in the background past the grace window.

### RV-S3 · High · Stop keyboards learning entries; password fields as passwords

**Problem.** No text field sets `EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING`. Gboard and others learn partner
names, notes, custom act/kink labels and captions, may suggest them in other apps, and may sync the learned
dictionary to the cloud. That bypasses "no network, ever" through a third party. The backup password fields
(`ui/settings/SettingsScreen.kt` around line 695) use `PasswordVisualTransformation` but no
`KeyboardType.Password`, so some IMEs treat the password as ordinary learnable text. Not covered in `THREAT_MODEL.md`.

**Fix.**
1. App-wide: wrap the root content (`MainActivity.setContent`, inside the theme) in Compose
   `InterceptPlatformTextInput { request, next -> next.startInputMethod(wrapped) }`. The wrapper's
   `createInputConnection(outAttrs)` delegates, then does `outAttrs.imeOptions = outAttrs.imeOptions or
   EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING`. This covers every `TextField` and `BasicTextField` without touching
   each one. Check the API in the Compose UI version from the current BOM; it's `@ExperimentalComposeUiApi` in some
   versions.
2. Password fields (backup export/import/inspect, and any other secret): `keyboardOptions =
   KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)`.
3. The PIN pad is a custom pad with no IME, so it isn't affected.
4. Docs: add **R-IME** to `THREAT_MODEL.md` (keyboards are third-party code; the flag is a request that well-behaved
   IMEs honor, not a guarantee; suggest users pick a FOSS keyboard), and a line in REQUIREMENTS' privacy NFRs.

**Tests.** Compose UI test that focuses a notes field and asserts the `EditorInfo` produced carries the flag (capture
it via a test `PlatformTextInputInterceptor` or an `InputMethodManager` shadow). Manual: Gboard on the emulator, type
an unusual word in a note, then open another app and check it isn't suggested.

**Done when** every editable field in the app reports `IME_FLAG_NO_PERSONALIZED_LEARNING`, and password fields are
`KeyboardType.Password`.

### RV-S7 · Medium · Hide overlay windows over the PIN pad

**Problem.** A malicious app with `SYSTEM_ALERT_WINDOW` can draw over the lock and setup screens to capture or
mislead PIN taps.

**Fix.**
1. Add `<uses-permission android:name="android.permission.HIDE_OVERLAY_WINDOWS"/>`. It's a normal permission with no
   network capability; update the anti-leak guard's allowlist in the same commit (RV-C2), or the build keeps passing
   only because the guard is a denylist.
2. Call `activity.window.setHideOverlayWindows(true)` while `LockState` is `NeedsSetup` or `Locked` (a
   `DisposableEffect` in `MainActivity`'s state switch), and while the change-PIN screen is up. Leaving it on app-wide
   is also reasonable; it only hides third-party overlays.
3. Docs: THREAT_MODEL T1 row.

**Tests.** Instrumented: assert the window flag `SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS` via
`window.attributes` while locked.

### RV-S8 · Low · Mark copied coordinates sensitive

**Problem.** `ui/gallery/PhotoInfoPanel.kt:199` copies GPS coordinates with a plain `ClipData`. On Android 13+ they
appear in the clipboard preview overlay, and they stay in the clipboard for other apps and keyboards.

**Fix.** `clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }`
(the literal key `"android.content.extra.IS_SENSITIVE"` works on 31–32). Optionally, after 60 s, clear the clip if it
still holds ours (`clearPrimaryClip()` on 28+). Audit for any other `setPrimaryClip` call.

### RV-C1 · Medium · Build and check the release variant in CI

**Problem.** CI runs `assembleDebug … checkNoNetworkDebug` and scans `debugRuntimeClasspath` only. The shipped
variant's R8 rules, its `Log` stripping (CLAUDE.md #4; `BackupViewModel` still calls
`Log.e("TRYSTEXPORT", …, e)` and relies on R8), and its merged manifest are never checked.

**Fix (`.github/workflows/ci.yml`, build job).**
1. Add `assembleRelease checkNoNetworkRelease` (unsigned release is fine; signing stays local).
2. Run the banned-SDK grep on `releaseRuntimeClasspath` as well.
3. New step "Log-strip guard": unzip the release APK and fail if any `classes*.dex` contains the strings
   `TRYSTEXPORT` or `TRYSTIMPORT`. Generalize this into a list of log tags kept in one place.

**Done when** a release build that leaks a log call, or gains a banned dependency or permission, fails CI.

### RV-C3 · Medium · Workflow permissions + SHA-pinned actions

**Fix.** Add a top-level `permissions: contents: read`. Pin `actions/checkout`, `actions/setup-java`,
`gradle/actions/setup-gradle` and especially the third-party `reactivecircus/android-emulator-runner` to full commit
SHAs, with the tag in a trailing comment. RV-C4's Dependabot then keeps the SHAs fresh.

### RV-C5 · Low · `AutoLockPolicy` + vault counter tests

**Fix.**
1. Extract the auto-lock decision from `SessionManager` into a pure `core/session/AutoLockPolicy` that takes a clock
   (`() -> Long` elapsed realtime) and exposes `onBackgrounded(timeout, now)`, `onSuppress(now)` and
   `shouldLockOnForeground(now): Boolean`. `SessionManager` keeps the side effects.
2. JVM tests: immediate timeout; timed + return early; timed + return late; frozen timer (no tick) + return late;
   suppressed + return early or late (RV-S1, RV-S2).
3. The vault side (the counter persisted before the derive) is tested with RV-I1 in 0.7.9, where that reordering
   lands.

### RV-S12 · Low · Bring SECURITY_DESIGN in line with the code

**Problem.** `SECURITY_DESIGN.md` §Option A still describes an Argon2id-derived KEK from a passphrase as the
recommended model, while the code uses PBKDF2 (600k) and a 6-digit PIN with a Keystore double-wrap. An outside auditor
reads the wrong design first.

**Fix.** Mark Option A/B as the historical options, and lead with "As built". Fold in the findings that land in
0.7.8 (durable vault write, auto-lock elapsed-time check, IME flag), and link this file from §6 Open items.

---

## 0.7.9: lock UX + session robustness

### RV-I1 · PIN backoff before the self-wipe

**Problem.** `MAX_ATTEMPTS = 10` (`Vault.kt:161`), with no delay between tries. Someone mashing the pad, such as a
child or a curious partner, can erase everything in seconds.

**Fix.**
1. Escalating lockout windows: after 5 failures wait 30 s, after 7 wait 2 min, after 9 wait 5 min. The wipe stays at
   10.
2. Store `lockedUntilElapsed` *and* `lockedUntilWall` in `vault.json`; a reboot resets `elapsedRealtime`, so on boot
   fall back to the wall-clock value. That's tamperable by root, which is acceptable because RV-S4 covers root.
3. Lock screen: a countdown, and from attempt 5 on, the warning "N more wrong PINs erase everything."
4. Persist the counter **before** deriving (RV-S4 step 4) so killing the app mid-derive can't skip a count.
5. Docs: SECURITY_DESIGN lockout section, REQUIREMENTS.

**Tests.** `VaultTest`: 5 failures → `LockedOutException(remainingMs)` until the window passes (inject the clock);
10 still wipes. Compose test: countdown shown, pad disabled.

### RV-I3 · Lock-now control

**Fix.** A lock icon in the top app bar on the main tabs (calls `SessionManager.lock()`), plus a static launcher
shortcut (`shortcuts.xml`, "Lock Tryst", a non-exported trampoline that locks and finishes). Optionally a Quick
Settings `TileService`; it needs no permission, but keep it off unless asked. Haptic tick on lock.

**Tests.** Compose: tap lock → `LockState.Locked`. Check that the shortcut adds no exported component beyond what
RV-C2 allows.

### RV-S6 · Medium · Require the PIN after reboot and every 72 h

**Problem.** Once biometric unlock is on, the PIN is never needed again. `SECURITY_DESIGN.md` says the secret is
required "periodically / after reboot". It also helps users not forget the PIN that actually protects the data.

**Fix.**
1. Store `lastPinUnlockWall` and `lastPinUnlockBootCount` (`Settings.Global.getInt(cr, Settings.Global.BOOT_COUNT)`)
   in `vault.json` on each successful PIN unlock.
2. The lock screen offers biometrics only if `bootCount == stored && now - lastPinUnlockWall < 72 h`. Otherwise it
   shows "Enter your PIN to re-enable fingerprint unlock."
3. Make 72 h a constant (match Android's strong-auth timeout); don't add a setting unless asked.

**Tests.** Unit-test the eligibility function; instrumented: tamper the stored boot count → biometric button hidden.

### RV-R2 · Medium · Don't tear the DB down under in-flight work

**Problem.** `lock()` (line 188) closes the DB and zeroes the DEK immediately. Work that can be in flight at that
moment:
- A Save tapped just before screen-off, which with the immediate timeout locks at once (`EncounterEditViewModel`
  save on `viewModelScope`).
- An export or restore left running when the user switches away (`BackupViewModel`): it fails mid-way; a restore
  rolls back, but the user has to start again.
- `GalleryViewModel.onCleared` (line 547), which launches `deletePhotos(pending)` on
  `CoroutineScope(SupervisorJob() + Dispatchers.IO)` with **no exception handler**. If it runs after a lock,
  `session.database()` throws, and an uncaught exception on that scope crashes the process (**verify**).

**Fix.**
1. A writer gate in `SessionManager`: `suspend fun <T> withSession(block: suspend () -> T): T` increments an active
   count (under a `Mutex` or an `AtomicInteger` + `CompletableDeferred`). `lock()` stops new entries, then waits up to
   5 s for the count to reach zero before closing. Writes go through it, starting with repository mutators and
   backup/restore.
2. While `BackupViewModel.busy`, `onAppBackgrounded` doesn't lock; it defers until the job finishes, then applies
   the normal policy. Show "Keep Tryst open until the backup finishes" during runs.
3. Wrap the `onCleared` commit in `runCatching` and route it through `withSession`. If the session is gone, the
   delete is lost and the photos simply stay, which is the safe failure.

**Tests.** Instrumented: start a save, call `lock()` concurrently → the save completes, then it locks. Kill the
`onCleared` path after lock → no crash.

### RV-R3 · Medium · ViewModels may outlive a lock (**verify**)

**Hypothesis.** On lock, `MainActivity` swaps `TrystApp()` out of composition, but nav back-stack ViewModels live in
the activity's `ViewModelStore` through `NavControllerViewModel`. After unlock, a fresh `rememberNavController()`
creates new entries, so the old ViewModels may never be cleared. That keeps dead flow collectors and, worse,
`GalleryViewModel.thumbCache`'s **decrypted bitmaps in RAM while locked**. `TrystApp`'s own `hiltViewModel()` calls
(for example `CycleSettingsViewModel`) are activity-scoped and certainly survive.

**Verify.** Temporarily log in `onCleared` of `GalleryViewModel`, `HistoryViewModel` and `InsightsViewModel` (debug
build), unlock → open Photos → lock. If nothing logs, the hypothesis holds.

**Fix.** Give each unlocked session its own `ViewModelStoreOwner`: in `MainActivity`, under `LockState.Unlocked`,
`val owner = remember { SessionViewModelStoreOwner() }`, `DisposableEffect(Unit) { onDispose {
owner.viewModelStore.clear() } }`, then `CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
TrystApp() }`. Every ViewModel created inside then dies with the session. Pair this with RV-P4, which makes the
thumbnail cache session-scoped and cleared in `lock()`, so both paths drop the bitmaps.

**Tests.** Instrumented: unlock → create a `GalleryViewModel` → lock → assert `onCleared` ran (a test hook or a
counting fake).

### RV-S10 · Low · Key-material hygiene

**Fix.**
- `SessionManager.mediaKey()` (line 72) derives a new, never-zeroed 32-byte copy per call (every photo open). Derive
  it once in `openSession`, hold it beside `dek`, zero both in `lock()` and `deleteAllData()`, and return the cached
  array. Callers must not retain it.
- `Vault.unlock`, `verifyPin` and `persist`: `fill(0)` `pinKey`, `inner` and the decrypted DEK copy on failure paths
  in `finally`. `SessionKeys.databaseKey` output is already zeroed by SQLCipher (`clearPassphrase = true`).
- PINs travel as `String` (immutable). Accept that and document it, or switch the PIN pad → ViewModel → `Pbkdf2` path to
  `CharArray` and clear it after derive.

---

## 0.8.0: alongside the Insights rework (INS-1)

### RV-P3 · Medium · One shared encounters flow + narrow queries

**Problem.** `EncounterDao.observeAllWithDetails()` (encounters plus five `@Relation` queries) is collected
independently by `GalleryViewModel` (3×: lines ~250, ~265, ~354), `SearchViewModel` (2×), `InsightsViewModel` (2×:
the cold `encounters` flow feeds both `availableYears` and `insights`), `HistoryViewModel`, `AchievementsViewModel` and
`EncounterEditViewModel`. Each re-queries on any write to encounters, partners, positions, tags, media or locations.

**Fix.**
1. In `EncounterRepository`: `val all: Flow<List<EncounterWithDetails>>`, `shareIn(sessionScope,
   SharingStarted.WhileSubscribed(5_000), replay = 1)`, where `sessionScope` is created in `openSession` and cancelled
   in `lock()` (it must never outlive the DB).
2. Add narrow DAO queries: `observeYears()` (`SELECT DISTINCT CAST(strftime('%Y', startAt/1000, 'unixepoch',
   'localtime') AS INTEGER) …`) for every year picker, and `observeReassignTargets()` (id, startAt, partner names) for
   the gallery.
3. `distinctUntilChanged()` on derived flows.
4. Because the rework rewrites `InsightsViewModel` anyway, build it on the shared flow from the start.

**Tests.** Existing tests stay green; add a DAO test for `observeYears` (time-zone edge: a tryst at 23:30 local on 31
Dec).

### RV-P6 · Low · Insights recompute cost (watch item)

`InsightsEngine.compute` runs over the whole log on every emission and scope change. That's fine at today's sizes.
During INS-1, time it on a synthetic 5,000-tryst dataset (`tools/dataset/generate_dataset.py`). Only if it takes over
about 100 ms on a mid-range phone, memoize per scope or push the counts into SQL.

---

## 0.8.1: with BKP-1 + BKP-4 + SEC-1 (backup format bump)

### RV-S5 · Medium · Backup password strength + header as AAD (joins SEC-1)

**Problem.** The minimum backup password is 6 characters (`SettingsScreen.kt:648`), and the KDF is PBKDF2-SHA256 at
600k iterations. Backups live off-device (Downloads, cloud drives, Sanctum), where an attacker gets unlimited offline
GPU guesses; a 6-letter lowercase password falls in hours. Separately, `BackupCrypto` uses a constant AAD
(`"tryst-backup-v1"`); the clear header (magic, version, salt, iterations) isn't bound to the ciphertext.

**Fix, as part of SEC-1's format v3.**
1. KDF: Argon2id (vet a FOSS implementation; BouncyCastle `Argon2BytesGenerator` is pure Java). Store its params
   (memory, iterations, parallelism) in the header, and bound them on read like `MIN/MAX_ITERATIONS` today. v1/v2
   keep restoring via PBKDF2.
2. AAD = the exact header bytes (magic ‖ version ‖ KDF id ‖ params ‖ salt), so any header edit fails authentication.
3. Password policy: a minimum of 12 characters, or a strength estimate (a small local scorer, no dependency needed:
   length + character classes + a short common-password list in assets) with a "weak" warning and a confirm. Show the
   rule in the dialog.
4. Docs: EXPORT_FORMAT v3, SECURITY_DESIGN §backup, THREAT_MODEL (offline attack on exported file).

**Tests.** `BackupRoundTripTest` for v3; v1 and v2 fixtures still restore; a flipped header byte → `DAMAGED` (or
`WRONG_PASSWORD`, matching today's classify rules).

### RV-R4 · Medium · Delete a failed export; open with `"wt"`

**Problem.** `BackupViewModel.export` (around line 111) opens `openOutputStream(uri)`, mode `"w"`. On failure the
truncated file stays at the user's chosen location and may later be trusted. Some document providers don't truncate on
`"w"`, so overwriting a larger existing file can leave trailing garbage.

**Fix.** `openOutputStream(uri, "wt")`. On any failure, `DocumentsContract.deleteDocument(cr, uri)` inside
`runCatching`, and say "the partial file was removed". BKP-1's automatic backups use the same path.

### RV-I4 · Auto-verify every backup

**Fix.** After a successful export, run `BackupManager.inspect(password, freshStream, fullCheck = true)` on the file
just written, and show the result: "Backup saved and verified: 312 trysts, 48 photos, settings included." If
verification fails, mark the backup failed (and apply RV-R4's cleanup). BKP-1's scheduled backups verify the same
way, and the backup reminder only counts verified backups. It doubles the export time, so show the second phase
in the progress bar.

### RV-R5 · Low · Roll staged restore blobs forward on unlock

**Problem.** In `BackupManager.importInternal`, if the process dies between the Phase 2 commit and Phase 3
`promoteStaged`, the DB points at blobs that only exist as `*.enc.staging`. The next restore's `finally`
(`clearAllStaged`) deletes them.

**Fix.** On `openSession`, after the DB opens: for each `*.enc.staging`, if any of the four reference columns (media.id,
person_photo.mediaBlobId, partners.photoMediaId, profile.photoMediaId) holds its id and the live `.enc` is missing,
promote it; otherwise delete it.

**Tests.** Instrumented: write a staged blob plus its DB row with no live file → unlock → it's promoted and the photo
opens.

---

## 0.8.2: with DEL-1 (selective erase)

### RV-S9a · Low · `PRAGMA secure_delete` (joins DEL-1's hardening)

**Problem.** SQLCipher keeps deleted rows in freed pages. They're encrypted, but anyone who later obtains the key (for
example a coerced PIN) plus a forensic image can recover "deleted" trysts.

**Fix.** In `TrystDatabaseFactory.create` (line 34), add a callback `onOpen { db.execSQL("PRAGMA secure_delete = ON") }`.
It zeroes freed content as it's deleted, which matters more once DEL-1 makes deleting a feature. Keep DEL-1's planned
`VACUUM` after bulk deletes. The per-photo equivalent is RV-S9b.

### RV-R8 · Low · Orphan-blob sweep

**Problem.** `EncounterRepository.attachMedia` (line 55) writes the blob before the row, so a failed upsert orphans it.
`EncryptedMediaStore.deleteOrphans` only runs in a wipe-first restore.

**Fix.** A `MediaGc` that runs after unlock, at most once a day (marker in the encrypted DB, or in memory per session).
It deletes `*.enc` blobs older than 1 hour that none of the four reference columns mention. The age guard avoids
racing an in-progress attach. DEL-1 calls it after a selective erase.

---

## 0.8.3: with PPL-1 + META-2 follow-up (photo work)

### RV-I2 · "Strip location from new photos" toggle

**Problem.** THREAT_MODEL R-GEO accepts that GPS coordinates are kept, both in the encrypted blob's EXIF and on the
`media` row.

**Fix.** Settings → Gallery: **Strip location from new photos**, on by default for new installs. Existing installs
get a one-time prompt in "What's new" rather than a silent change. When on, at attach time:
- Don't store `latLon` or `altitudeM` on the row.
- Remove the GPS IFD from the bytes before encrypting. `ExifInterface` can't write to a stream, so write the
  decrypted copy to a private temp file under `cacheDir`, strip it with `ExifInterface(file)` + `saveAttributes()`,
  encrypt it, then delete the temp file in `finally`, the same handling as camera captures.
- Camera, lens and time details stay.

Optional: a one-off "Strip location from all existing photos" action. Docs: THREAT_MODEL R-GEO, REQUIREMENTS.

### RV-R6 · Low · Refresh photo metadata after an edit

**Problem.** `EncounterRepository.replacePhotoBytes` (line 141) updates the bytes and mime type, but not `width`,
`height` or `orientation`. After a 90° rotate, the stored dimensions are swapped, and the info panel and any layout
that reads the row are wrong. The same applies to the person-photo path if it has an equivalent.

**Fix.** After `promoteStaged`, re-read `PhotoMetadata` from the new blob, merge only the dimension and orientation
fields (keep capture time, GPS and camera from the original), and upsert.

### RV-R7 · Low · Editor: lossless rotate, region-decoded crop

**Problem.** `PhotoTransforms.decodeUpright` (line 44) fully decodes the original. A 50 MP photo is about 200 MB as
ARGB, an OOM risk on mid-range phones. Every rotate re-encodes the JPEG at quality 92, so quality degrades with each
turn.

**Fix.**
- **Rotate:** don't touch the pixels. Rewrite only the EXIF `Orientation` tag. Decrypt to a private temp file, use
  `ExifInterface(file).rotate(degrees)` + `saveAttributes()`, re-encrypt, and delete the temp file. This is lossless
  and instant, and `ImageDecoder` and `MediaImages` already honor the tag.
- **Crop:** use `BitmapRegionDecoder` for just the crop rect, with `inSampleSize` if the output would exceed about
  4096 px on its long edge, then encode once.
- Keep `computeCropRectPx` and `snapToAspect` as they are (they're JVM-tested).

**Tests.** Extend `PhotoTransformsInstrumentedTest`: rotate ×4 leaves the bytes' pixel data unchanged and only the
tag cycles; crop on a 12,000 × 9,000 synthetic JPEG doesn't OOM.

---

## 0.8.4: photos performance

### RV-P1 · High · Encrypted thumbnails + single-pass decode

**Problem.** `MediaImages.decodeSampled` (`ui/common/MediaImages.kt:45`) opens **three** decrypting streams per
thumbnail: bounds, decode and EXIF. The bounds and EXIF passes each still decrypt at least the first 1 MiB Tink
segment; the decode pass decrypts the whole file. `GalleryViewModel.aspectRatio` (line 637) opens two more. A Photos
screen of 40 tiles over 5 MB originals is roughly 300 MB of AES-GCM, plus full-size JPEG decodes.

**Fix, in two steps (step A can ship alone).**
- **A. Single pass.** Replace `decodeSampled` with `ImageDecoder` (minSdk 31 has it). Decrypt once into a pooled
  `ByteArray` (or wrap the stream in `ImageDecoder.createSource(ByteBuffer)`). In
  `setOnHeaderDecodedListener { decoder, info, _ -> decoder.setTargetSampleSize(...)` (or `setTargetSize`) `}`,
  ImageDecoder reads the header, downsamples and applies EXIF orientation itself, which also removes the manual
  `ExifOrientation.upright` step. For aspect ratio, use the `width` and `height` already stored on the media row
  (oriented), decoding only when they're null.
- **B. Encrypted thumbnails.** At attach, restore and edit time, write `media/<id>.thumb.enc`: WebP, 512 px long edge,
  quality about 80, encrypted with the media key, AAD `"thumb:" + id`. Grid tiles, filmstrips, strips and avatars load
  the thumb when `reqPx <= 512`; the viewer loads the original. Lazily backfill missing thumbs on first view (and in
  RV-R8's GC pass). Delete thumbs with their blob. Backups don't include thumbs; they're regenerated after restore.
  `EncryptedMediaStore.fileFor` keeps its Zip-Slip validation for the thumb path.

**Tests.** Instrumented: attach → a thumb exists and decrypts, with AAD mismatch rejected; delete → both files gone;
restore → thumbs regenerate. A rough benchmark (log only): time to decode 40 tiles before and after on the emulator.

**Done when** the grid never decrypts an original to draw a tile.

### RV-P4 · Medium · One session-scoped thumbnail cache

**Problem.** `thumbCache` (24 MB, line 715) belongs to `GalleryViewModel`. History cards, partner strips and the
profile decode the same tiles again, and (RV-R3) the cache may survive a lock.

**Fix.** A `@Singleton ThumbnailCache` (LRU, about 1/8 of `ActivityManager.memoryClass`, capped at 48 MB), keyed by
`blobId + revision + sizeBucket`, used by every image surface. `SessionManager.lock()` and `deleteAllData()` call
`evictAll()`.

### RV-R9 · Low · Atomic `promoteStaged`

**Problem.** `EncryptedMediaStore.promoteStaged` (line 95) deletes the target and then renames, so there's a moment
with no file at all. Its copy fallback isn't atomic either.

**Fix.** `Files.move(staged.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
StandardCopyOption.REPLACE_EXISTING)`. The staging file sits in the same directory, so a cross-filesystem fallback
isn't needed; if the move throws, surface the error instead of copying.

---

## 0.9.0: key hierarchy (vault and DB-key migrations; plan as its own release)

These three change on-disk key material. Ship them together, behind one migration that's tested on real old-format
data, with a pre-migration prompt to make a verified backup (RV-I4).

### RV-S4 · Medium · Harden the lockout counter / KEK

**Problem.** Already a documented residual risk in SECURITY_DESIGN §6, also flagged in the August audit.
`vault.json`'s `attempts` is a plain field. A root attacker restores an older copy of the file to reset it and
brute-forces on-device: 10⁶ six-digit PINs at about 0.5 s each is roughly a week. The counter is also persisted only
*after* the PBKDF2 check.

**Fix (layered; each step stands alone).**
1. **`setUnlockedDeviceRequired(true)`** on the KEK spec (`SecureKeyStore.spec`, line 70). The KEK is then unusable
   while the *phone* is locked, which defeats attacks on a seized, locked device (the THREAT_MODEL T2 case). Existing
   keys can't gain the flag, so at the next successful unlock generate a new alias (`tryst_vault_kek_v2`), re-wrap
   `inner` under it, write the vault atomically (RV-R1), then delete the old alias. Test on StrongBox and TEE: some
   older StrongBox implementations reject this flag, so catch the error and fall back with the flag kept on the TEE
   key.
2. **Rotate the KEK on every failed attempt.** Generate a fresh alias, re-wrap, then delete the previous alias.
   A restored older copy of `vault.json` then references a deleted key and can't be decrypted. This doesn't stop an
   attacker who also snapshots and restores the Keystore database, but it raises the bar from copying one file to
   rolling back system keystore state.
3. **Optional passphrase.** Let users choose an alphanumeric passphrase instead of the 6-digit PIN at setup and in
   change-PIN, using the same Vault. This is the one change that defeats on-device brute force outright.
4. **Increment before verify.** Persist `attempts + 1` before calling `Pbkdf2.derive`, and reset it to 0 on success.
   (Ship this step early, in 0.7.9 with RV-I1; it's just reordering.)

**Docs.** SECURITY_DESIGN (KEK rotation, unlocked-device binding) and THREAT_MODEL T2 residual risk, rewritten.

### RV-P2 · Medium · Raw SQLCipher key (skip the second KDF)

**Problem.** `TrystDatabaseFactory.create` passes the 32-byte `SessionKeys.databaseKey` as a *passphrase*, so SQLCipher
runs its own PBKDF2-HMAC-SHA512 (256k iterations, the SQLCipher 4 default) on every open, on top of the 600k PIN
derivation. The input is already a uniformly random 256-bit key, so the second KDF adds latency and no security.

**Fix.**
1. Pass the key in raw form: the bytes of `"x'" + hex(key) + "'"`. Confirm the exact raw-key syntax that
   `sqlcipher-android`'s `SupportOpenHelperFactory` accepts, and that the hex string can be zeroed after open.
2. Migration: open with the old form, then `PRAGMA rekey = "x'…'"`, then reopen with the new form. Record
   `dbKeyFormat = 2` in `vault.json` so the factory knows which form to use.
3. Measure unlock time before and after on a real phone; record the numbers in DECISIONS.

**Tests.** `DbEncryptionTest`: an old-format DB migrates and reopens; the raw-key DB still can't be read without the
key; the file header is still random.

### RV-S9b · Low · Per-blob media keys (crypto-shred on delete)

**Problem.** Every photo is encrypted under the one session media key. Unlinked `.enc` files can be carved from flash,
and with a later-coerced PIN they decrypt, so "deleted" photos come back.

**Fix.** On attach, generate a random 256-bit key per blob, encrypt the blob with it (AAD as today), and store that key
wrapped by the media key in a new nullable column (`media.blobKey`, `person_photo.blobKey`, plus a small `avatar_key`
mapping for avatar-only blobs). Deleting the row destroys the key; with RV-S9a's `secure_delete` the key bytes are
zeroed too. Existing blobs keep working (null `blobKey` → session media key), and an optional background re-encrypt
migrates them. Backups are unaffected: export decrypts, and restore re-encrypts with new per-blob keys. This is a
schema bump with an additive migration and a migration test.

### RV-S11 · Low · Move usage metadata out of plaintext prefs

**Problem.** The `tryst_general` SharedPreferences (plaintext XML in `shared_prefs/`) hold `lastBackupAt`,
`cycleEnabled`, cycle-calendar owner ids and seen tips. A forensic image shows the app is in use, when it was last
backed up, and that cycle tracking is on.

**Fix.** Split the prefs into a *pre-unlock* set (theme, auto-lock timeout, haptics, which the lock screen needs) and
a *session* set held in a small `settings` key-value table in the encrypted DB. Migrate on first unlock, then delete
the old keys. `PrefsBackup` reads both. Gallery and Insights layout prefs move too, unless the lock screen needs
them.

---

## Any time: CI and supply chain

### RV-C2 · Medium · Invert the network guard into a permission allowlist

**Problem.** `CheckNoNetworkPermissionTask` (`app/build.gradle.kts`) string-matches three permission names. It would
miss `CHANGE_NETWORK_STATE`, or anything new a dependency merges in.

**Fix.** Parse the merged manifest (an XML parser, not `contains`), and fail on any `<uses-permission>` whose name
isn't in `allowedPermissions = setOf(…)`. That set is empty today; `HIDE_OVERLAY_WINDOWS` joins it with RV-S7.
Keep the three network names as a hard deny even if someone adds them to the allowlist. Also fail on any exported
`activity`, `service`, `receiver` or `provider` other than `MainActivity` (plus RV-I3's shortcut trampoline if it's
exported). Rename the task to `checkManifestPolicy*`, but keep the `checkNoNetwork*` names as aliases so docs and
habits still work.

### RV-C4 · Medium · Dependabot + OSV scan

**Fix.**
1. `.github/dependabot.yml` with ecosystems `gradle` (the version catalog) and `github-actions`, run weekly. Group
   `net.zetetic:*`, `com.google.crypto.tink:*` and `androidx.room:*` into a "crypto-and-db (manual review)" group, so
   they arrive as one PR you review deliberately, per the catalog's policy comment. Ignore AGP, Kotlin and KSP, which
   the IDE drives.
2. A CI job running `google/osv-scanner-action` against a Gradle dependency lockfile (enable
   `dependencyLocking { lockAllConfigurations() }`, which also makes builds more reproducible).
3. Today's versions to review first: SQLCipher 4.6.1 (carries upstream SQLite fixes), Tink 1.15.0, androidx.biometric
   1.1.0, exifinterface 1.3.7.

### RV-C6 · Low · CI-built unsigned release + published hash

**Fix.** On `v*` tags, a workflow job builds the unsigned release APK, uploads it as an artifact, and writes its
SHA-256 into the job summary. That gives F-Droid's reproducible-build verification an independent reference besides
the Windows build from `release.ps1`.

### RV-P5 · Low · Baseline profile

Same item as **PERF-1** in ROADMAP_FUTURE; tracked there. Note that `androidx.profileinstaller` merges in an exported
`ProfileInstallReceiver` (guarded by the `DUMP` permission). Add it to RV-C2's exported-component allowlist, and
confirm `checkNoNetworkRelease` still passes.

---

## Not tested

The emulator pass was not run on 2026-11-29: Android Studio and its embedded emulator could only be granted click
access, so the dataset password couldn't be typed. Items marked **verify** (RV-R2's crash path, RV-R3) need that
on-device check. RV-S1's freeze behavior should be confirmed on a real phone, where the cached-apps freezer is
active.
