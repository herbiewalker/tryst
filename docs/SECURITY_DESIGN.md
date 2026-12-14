# Tryst — Security & Encryption Design

> **Status:** Live — v0.7.9 / schema v23. The implemented security design. Key model = **Keystore-only** with a
> distinct app PIN (§1 Decision); the rest of this doc describes what ships.

---

## 1. The master key: as built

All user data is encrypted with a **Data Encryption Key (DEK)**, protected by a hardware-backed Android Keystore
key and a distinct **6-digit app PIN** run through **PBKDF2-HMAC-SHA256**. There is no passphrase and no Argon2id
in the vault today. The options weighed before building it are at the end of this section, as history.

### Decision (M2): Keystore-only, with a distinct app PIN

Chosen for UX. The original recommendation was Option A; the user accepted Option B's weaker
guarantee against forensic seizure in exchange for not having to remember a passphrase. The
`DatabaseKeyProvider` seam means an optional passphrase mode can be added later with no rework.

**Implemented design:**
- Random 256-bit **DEK** (generated once at first setup) encrypts the SQLCipher DB and is the
  media key material.
- The DEK is persisted on disk **double-wrapped**: `Enc(KEK_keystore, Enc(pinKey, DEK))` where
  - `KEK_keystore` = a non-exportable **Android Keystore** AES-256-GCM key (StrongBox when the
    device supports it), and
  - `pinKey` = a key derived from a **distinct 6-digit app PIN** (separate from the device lock)
    via a slow KDF (PBKDF2-HMAC-SHA256, **600,000 iterations** per OWASP 2023 — the count is stored
    per-vault in the `iter` field, so it can be raised without breaking existing vaults; abstracted,
    upgradeable to Argon2id).
- **Unlock:** the Keystore strips the outer layer; the entered PIN derives `pinKey` to strip the
  inner layer → DEK in memory. A wrong PIN causes an AEAD auth failure → failed-attempt counter.
- **Lockout (0.7.9, D-78):** after 10 failed attempts the vault self-wipes (wrapped blobs + Keystore keys deleted).
  Before that, tries are slowed: from the 5th wrong PIN the next try is refused for 30 s, from the 7th for 2 min and
  at the 9th for 5 min (`VaultPolicy.lockoutMsAfter`). A refused try is not checked and not counted. The lock screen
  shows the countdown and disables the pad, and from the 5th miss it says how many more wrong PINs erase everything.
  The count is **written to disk before the key derivation starts**, so killing the app mid-check can't skip a
  count; a try that was counted but never finished stays counted. A good PIN clears the count and any wait.
  The wait is stored in `vault.json` as both a monotonic end time and a wall-clock end time. Inside one boot the
  monotonic clock decides, so moving the clock changes nothing. After a reboot (the boot count changed, or the
  monotonic clock went backwards) the wall clock takes over, which root can move; that is accepted, since a rooted
  device is the residual risk below and RV-S4 (0.9.0) covers it. The wait is capped at its own window, so a wrong
  wall clock can't lock the owner out for longer.
- **Biometric needs a recent PIN (0.7.9, RV-S6):** each good PIN entry stamps `vault.json` with the monotonic time
  and the boot count (`Settings.Global.BOOT_COUNT`). The lock screen offers biometric unlock only on the same boot
  and within 72 hours of that stamp (`VaultPolicy.biometricEligible`); otherwise it asks for the PIN and says why.
  The PIN stays the root of trust and the data-encryption key itself is unchanged, so this is a policy on the lock
  screen, not a new cryptographic layer. A vault written before 0.7.9 has no stamp, so the first launch after the
  update asks for the PIN once.
- **No screen state across a lock (0.7.9, RV-R3):** the unlocked UI has its own `ViewModelStore` (`SessionScope`),
  emptied when the session closes, so ViewModels, their collectors and decrypted thumbnails do not stay in memory
  while locked.
- **Lock waits for work in flight (0.7.9, RV-R2):** `SessionManager.withSession` marks a save, delete, backup or restore as
  in flight. Locking shows the lock screen at once but keeps the database and keys open until that work ends, or
  5 seconds, whichever is first, then closes the database and zeroes the DEK and the cached media key. A backup or
  restore also holds off the background auto-lock and applies it when it ends. The media key is derived once per
  session (RV-S10) instead of a new copy per photo.
- **Key copies are zeroed (0.7.9, RV-S10, vault part):** the derived PIN key, the Keystore-unwrapped inner blob and
  the checked DEK copy are cleared in `finally` blocks on every path in `Vault.unlock`, `verifyPin` and `persist`.
  The PIN itself still travels as an immutable `String` from the keypad; switching that path to a character array
  that is cleared after the derive is possible, but adds little while the Keystore key and the PBKDF2 output are the
  real protection, so it is documented rather than changed.
- **Durable writes (0.7.8):** `vault.json` and `bio.json` are written through `android.util.AtomicFile`, so the new
  copy is forced to disk before it replaces the old one. A crash or power loss leaves one or the other, never an
  empty file. This matters because `vault.json` holds the only wrapped copy of the DEK.
- **Biometric (M2b):** a second Keystore key with `setUserAuthenticationRequired(true)` wraps a
  copy of the DEK for fingerprint/face unlock; the PIN remains the fallback.
- **Change PIN (M8):** re-wraps the **already-unlocked** in-memory DEK under a new PIN
  (`Vault.reprotect`) after a **non-counting** `Vault.verifyPin` confirms the current PIN — so it never
  touches the self-wipe counter and a mistyped current PIN can't wipe or lose data. The DB key and the
  biometric wrap (both DEK-derived, PIN-independent) are untouched. (The earlier `Vault.changePin` routed
  through `unlock()` and the wipe counter — removed.)

**Residual risks (honest):**
- A short PIN is brute-forceable in principle. The hardware-bound outer layer means a *disk image
  alone* can't crack it (the Keystore key can't be extracted), but a **rooted, live device** could
  attempt an on-device brute force. The slow KDF + self-wipe raise the cost; a passphrase would be
  strictly stronger.
- The attempt counter lives in the (encrypted-at-rest) vault file, not tamper-proof hardware, so it
  deters casual on-device guessing more than a determined forensic attacker. (Upgrade path:
  Keystore-backed monotonic counter.)

> `minSdk 31` gives modern Keystore behavior and StrongBox on supporting devices.


### Historical: the options considered before M2

**Not what ships.** Kept so the trade-off behind the decision stays readable.

#### Option A — Passphrase as root of trust (+ biometric convenience)  (not built)
- At first run the user sets a **passphrase**.
- Derive a **Key Encryption Key (KEK)** from it with **Argon2id** (tuned params + random salt).
- Generate a random **DEK**; store it only as `Enc_KEK(DEK)` (wrapped).
- For daily use, also store `Enc_KeystoreKey(DEK)` where the Keystore key is **biometric-gated**
  and hardware-backed → user unlocks with fingerprint/face without typing the passphrase.
- The **passphrase is still required** periodically / after reboot / if biometrics fail, and is
  the only thing that can recover data.

**Pros:** Strongest against device seizure (T2) — without the passphrase the DEK is
unrecoverable even on a rooted device, because the Keystore wrapper is gated and the passphrase
wrapper needs the secret. Survives device loss (passphrase + export = recoverable).
**Cons:** Forgotten passphrase = permanent data loss (must be made explicit at setup). Slightly
heavier first-run UX.

#### Option B — Keystore-only (PIN/biometric, no passphrase)
- Generate a random DEK, wrap it with a hardware-backed Keystore key gated by device
  biometric/PIN. No separate passphrase.

**Pros:** Smoothest UX, nothing to memorize.
**Cons:** Weaker vs. a sophisticated T2 with the unlocked/rooted device; recovery is tied to the
device + its lock; export needs its own independent password anyway.

---

## 2. Data-at-rest encryption

- **Database:** Room over **SQLCipher** (AES-256). DB opened with the DEK; key bytes zeroed
  from memory ASAP after use.
- **Media (photos):** never via MediaStore. Stored in app-internal storage as
  **AES-256-GCM** streams (Google Tink) under a media key derived/wrapped from the DEK.
  Decrypted only in-memory for display; no decrypted temp files.
- **Preferences:** non-sensitive prefs in plain `SharedPreferences`: `tryst_appearance` (theme / Material You),
  `tryst_insights` (Insights layout), `tryst_gallery` (Photos layout) and `tryst_general` (auto-lock timeout,
  haptics, calendar week-start, backup reminder, cycle tracking switches). Android auto-backup never sees them
  (`allowBackup=false`); since v0.6.0 they travel only inside the password-encrypted export as `settings.json`
  (QOL-5), and only if the user leaves "Include my settings" on. Anything sensitive would be encrypted; none is
  stored in prefs. Cycle data (periods, per-day flow, daily symptoms) is health data and lives in the SQLCipher DB
  like every other entry.

## 3. App lock & UI hardening

- App lock on cold start and on background (`ProcessLifecycle ON_STOP` →
  `SessionManager.onAppBackgrounded()`). The lock delay is **user-configurable** (Settings → Security and privacy;
  `GeneralPreferences.autoLockTimeoutMs`), **default immediate (0)**. A non-zero timeout keeps the DEK in memory
  for that window while backgrounded, the opt-in trade-off documented as THREAT_MODEL **R-LOCK** / DECISIONS
  **D-31**.
- **The limit is enforced on return, not by a timer (0.7.8).** `AutoLockPolicy` records the elapsed realtime when
  the app leaves, and `onAppForegrounded` (`ON_START`, before anything is drawn) locks if it was away too long.
  A delayed `lock()` is still scheduled so the key leaves memory sooner, but Android may freeze or defer it.
- **Picker and camera hand-offs** (`suppressNextAutoLock`) get a one-shot grace of 5 minutes, or the configured
  delay if that's longer, so the result isn't dropped. Staying away longer locks like any other trip to the
  background. See [FLOWCHARTS.md](FLOWCHARTS.md) §8.
- **Keyboards (0.7.8):** every text field asks for `IME_FLAG_NO_PERSONALIZED_LEARNING`, and backup password fields
  are declared as passwords (THREAT_MODEL **R-IME**).
- **Overlays (0.7.8):** other apps' overlay windows are hidden while Tryst is up (`HIDE_OVERLAY_WINDOWS`).
- `FLAG_SECURE` on all windows (no screenshots, redacted recents preview).
- DEK released into memory only while unlocked; cleared (zeroed) on lock/background.
- Re-auth before sensitive actions is **not** currently required beyond the app lock (a possible
  hardening: re-prompt before export/wipe).

## 4. Encrypted export / import (implemented, M5)

- User-initiated. Output = a single **password-encrypted** file (independent backup password) with a
  versioned cleartext header (magic, version, salt, iter) followed by a Tink **AES-256-GCM-HKDF**
  stream. The container key is **PBKDF2-HMAC-SHA256** over the password (same `Pbkdf2` as the PIN, 600k;
  iteration count is in the header so it can rise — a future format version may switch to Argon2id, the
  strongest case for a memory-hard KDF being the offline-attackable backup).
- Includes all tables (`data.json`, cycle tables included), the settings stores (`settings.json`, container v2) +
  decrypted media, re-encrypted under the device key on restore.
  Wrong password fails AEAD auth on first read. Round-trips losslessly.
- **Import-side input validation (Pass 9):** a backup file is untrusted input, so import validates it
  defensively — magic + version check; the header's PBKDF2 iteration count is bounded (100k–5M) so a
  crafted value can't hang the app on key derivation (DoS); media-blob ids (taken from the backup's ZIP
  entry names / `data.json`) are rejected if they contain path separators or `..`, and the resolved file
  is verified to stay inside the media dir, so a malicious backup can't write outside it (Zip-Slip). The
  guard lives in `EncryptedMediaStore.fileFor`, covering every read/write path. **DB column names** taken
  from the backup JSON are also validated against a plain SQL-identifier pattern before reaching the
  framework's unquoted `INSERT` column list, so a crafted backup can't inject SQL (`BackupManager.restoreDatabase`;
  added in the M8 security self-review). Regression-tested in `BackupRoundTripTest`.
- **Restore preview and newer-backup refusal (BKP-3, v0.7.2):** after the password, `BackupManager.inspect()`
  shows what the file holds before anything is replaced, and a backup written by a newer Tryst (higher schema
  or container version) is refused rather than half-restored, since it can carry tables and columns this build
  does not know.
- The format is documented and auditable in [EXPORT_FORMAT.md](EXPORT_FORMAT.md). Importing *other
  apps'* data is a separate generic **CSV importer** (M5b).

## 5. Anti-leak invariants (enforced in code & CI where possible)

- No `INTERNET` permission in any manifest. The build checks the merged manifest of every variant against an
  allowlist of permissions and exported components, so anything a dependency adds fails too.
- No analytics/ads/crash third-party SDKs.
- `allowBackup=false`, `fullBackupContent`/data-extraction rules exclude everything.
- Release builds strip/disable verbose logging; no sensitive data in logs ever.
- Secure deletion: overwrite/remove media files and vacuum DB on "delete all data".

## 6. Open items

- KDF: PBKDF2 set to 600k iterations (OWASP); optional upgrade to Argon2id (memory-hard) later.
- Keystore-backed monotonic attempt counter (harden lockout against file tampering).
- Decoy/duress mode — **deferred** (leave seams; do not build in v1).
- **2026-11-29 code review:** the 0.7.8 and 0.7.9 items (lock, durability, PIN waits, biometric re-auth, work in
  flight at lock) shipped together in v0.7.9 and are described above. The rest (KEK binding and rotation, per-blob
  keys and others) are specified in [audits/2026-11-29-code-review.md](audits/2026-11-29-code-review.md) and
  scheduled by D-77.
