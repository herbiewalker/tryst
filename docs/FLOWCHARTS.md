# Tryst — Logic Flowcharts

> **Status:** Live — v0.7.9 / schema v23. Visual maps of how the app's core logic works, so a change can be
> reasoned about before touching code. Diagrams are [Mermaid](https://mermaid.js.org/) — they render on
> GitHub and in most Markdown viewers. Keep these in sync when the corresponding code changes.

Contents: [Lock lifecycle](#1-app-lock-lifecycle-state-machine) ·
[Key model](#2-key-model-dek-double-wrap) · [Unlock sequence](#3-unlock-sequence) ·
[Layered data flow](#4-layered-architecture--data-flow) · [Encounter save](#5-encounter-save-flow) ·
[Insights pipeline](#6-insights-pipeline) · [Backup export/import](#7-backup-export--import) ·
[Auto-lock handoff](#8-auto-lock--picker-handoff) · [Achievements](#9-achievements-derivation) ·
[Cycle tracking](#10-cycle-tracking-log-defaults-predictions).

---

## 1. App lock lifecycle (state machine)

`SessionManager.state: StateFlow<LockState>` drives `MainActivity`, which renders the setup screen,
the lock screen, or the unlocked app. While **Unlocked** the DEK is in memory and the SQLCipher DB is
open; every other state has the DEK zeroed and the DB closed.

```mermaid
stateDiagram-v2
    [*] --> NeedsSetup: vault not initialized
    [*] --> Locked: vault initialized
    NeedsSetup --> Unlocked: setupPin(pin)
    Locked --> Unlocked: unlockWithPin(pin)
    Locked --> Unlocked: unlockWithBiometric(cipher), same boot and PIN entered in last 72 h
    Locked --> NeedsSetup: 10 wrong PINs → vault self-wipe
    Unlocked --> Locked: lock() / lock button or shortcut / auto-lock
    Unlocked --> NeedsSetup: deleteAllData()

    note right of Unlocked
        DEK in memory · SQLCipher DB open
    end note
    note right of Locked
        DEK zeroed · DB closed
    end note
```

## 2. Key model (DEK double-wrap)

One random 256-bit **Data Encryption Key (DEK)** protects everything. It is persisted on disk only
**double-wrapped**: an inner layer from the app PIN, an outer layer from a hardware-backed Android
Keystore key. The DB and media keys are *derived* from the DEK (HMAC subkeys via `SessionKeys`), so
they never need separate storage. See [SECURITY_DESIGN.md](SECURITY_DESIGN.md).

```mermaid
flowchart TD
    PIN["6-digit app PIN"] -->|"PBKDF2-HMAC-SHA256<br/>600k iters + random salt"| pinKey["pinKey"]
    DEK["Random 256-bit DEK<br/>(generated once at setup)"]
    DEK -->|"AES-GCM encrypt with pinKey"| inner["inner-wrapped DEK"]
    KSkey["Android Keystore AES-256-GCM key<br/>(StrongBox if available · non-exportable)"]
    inner -->|"AES-GCM encrypt with Keystore key"| blob[("vault blob on disk<br/>+ salt · iter · attempt counter")]
    KSkey -.protects.-> blob

    DEK ==>|"SessionKeys.databaseKey (HMAC)"| dbk["SQLCipher DB key"]
    DEK ==>|"SessionKeys.mediaKey (HMAC)"| mk["Tink media key"]

    DEK -->|"copy wrapped by 2nd auth-gated Keystore key"| bio[("biometric blob<br/>(BiometricVault)")]
```

## 3. Unlock sequence

Unlock peels the two wrap layers (Keystore outer, PIN-derived inner). A wrong PIN fails the inner
AEAD authentication. Each try is counted before it is checked; after the 5th, 7th and 9th wrong PIN the pad waits
30 s, 2 min and 5 min, and after 10 failures the vault self-wipes (D-78).

```mermaid
sequenceDiagram
    actor User
    participant Lock as LockScreen / LockViewModel
    participant SM as SessionManager
    participant V as Vault
    participant KS as Android Keystore
    participant DBF as TrystDatabaseFactory

    User->>Lock: enter PIN
    Lock->>SM: unlockWithPin(pin)
    SM->>V: unlock(pin)
    V->>KS: strip outer layer (Keystore key)
    V->>V: PBKDF2(pin, salt, iter) → pinKey;<br/>strip inner layer
    alt wrong PIN
        V-->>SM: WrongPinException (already counted)
        Note over V: 10 fails → wipe() → NeedsSetup
    else correct PIN
        V-->>SM: DEK
        SM->>DBF: create(databaseKey(DEK)) + force-open
        Note over SM: a bad key fails here, not later
        SM-->>Lock: state = Unlocked
    end
```

## 4. Layered architecture & data flow

MVVM + repository, unidirectional. UI never touches crypto or the DB directly; everything sensitive
flows through `SessionManager` (which only yields a DB/keys while unlocked).

```mermaid
flowchart TD
    subgraph ui["ui/* — Compose screens + ViewModels + nav + theme"]
        Screen["Screen (Compose)"] --> VM["ViewModel (StateFlow)"]
    end
    subgraph data["data/*"]
        Repo["Repositories"]
        DAO["Room DAOs"]
        MediaStore["EncryptedMediaStore"]
        Engine["stats/InsightsEngine (pure Kotlin)"]
    end
    subgraph core["core/*"]
        Session["session/SessionManager"]
        Vault["security/Vault + BiometricVault"]
        Crypto["crypto/MediaCrypto · BackupCrypto"]
    end

    VM --> Repo
    VM --> Engine
    Repo --> Session
    Repo --> DAO
    Repo --> MediaStore
    Session --> Vault
    DAO --> SQL[("SQLCipher DB (encrypted)")]
    MediaStore --> Crypto
    Crypto --> Blobs[("Tink AES-GCM blobs<br/>app-internal storage")]
    Session -. opens/closes .-> SQL
```

## 5. Encounter save flow

Photos are *staged* on pick and only committed (encrypted) on Save; the encounter row and all its
M:N links are written in one transaction.

```mermaid
flowchart TD
    A["EncounterEditScreen: Save"] --> B["EncounterEditViewModel.save()"]
    B --> C{"staged photos?"}
    C -->|yes| D["repository.attachMedia()<br/>encrypt via Tink → app-internal"]
    C -->|no| E
    D --> E["build EncounterEntity<br/>(incl. per-orgasm types and finishes, D-76)"]
    E --> F["EncounterRepository.save()"]
    F --> G["EncounterDao.upsertWithRelations()<br/>(@Transaction: encounter + partner/position/tag refs)"]
    G --> H[("SQLCipher DB")]
```

## 6. Insights pipeline

Eight reactive sources (the encounter log plus seven custom-catalog label streams, orgasm types included) are combined
and folded into an immutable `Insights` off the main thread; the screen layers user customization
(order/hidden/per-card chart style) on top, with stable per-type colors. The engine is pure Kotlin
(JVM-unit-tested, no Android).

```mermaid
flowchart LR
    R1["EncounterRepository.observeAll()"] --> CMB["combine"]
    R2["ActRepository.observeCustom()"] --> CMB
    R3["PositionRepository.observeCustom()"] --> CMB
    R4["KinkRepository.observeCustom()"] --> CMB
    R5["ToyRepository.observeCustom()"] --> CMB
    R6["OccasionRepository.observeCustom()"] --> CMB
    R7["EjaculationLocationRepository.observeCustom()"] --> CMB
    R8["OrgasmTypeRepository.observeAll()"] --> CMB
    CMB -->|"map on Dispatchers.Default"| ENG["InsightsEngine.compute()"]
    ENG --> INS["Insights (totals, streaks, tallies, trends)"]
    INS --> SCR["InsightsScreen"]
    PREFS["InsightsPreferences<br/>(stat/section order · hidden · per-card style)"] --> SCR
    SCR --> CH["TrendChart / BreakdownChart<br/>+ TypeColors.colorFor(label)"]
    CYC["CycleRepository (periods, days, symptoms)"] -->|"chosen person + time window"| CSE["CycleStatsEngine.compute()"]
    CSE --> CC["Cycle section (only while cycle tracking is on)"]
    CC --> SCR
```

## 7. Backup export / import

Live data is device-bound (Keystore-wrapped DEK), so backups are **re-encrypted** under a key derived
from the user's backup password — not a raw DB copy. See [EXPORT_FORMAT.md](EXPORT_FORMAT.md).

```mermaid
flowchart TD
    subgraph Export
        X1["BackupManager.export()"] --> X2["dump every table → data.json"]
        X1 --> X3["decrypt each media blob"]
        X1 --> X7["PrefsBackup: settings stores → settings.json<br/>(if Include my settings)"]
        X2 --> X4["ZIP (data.json + settings.json + media/&lt;id&gt;)"]
        X3 --> X4
        X7 --> X4
        X4 --> X5["BackupCrypto: PBKDF2(password,salt,iter)<br/>→ Tink AES-GCM-HKDF stream"]
        X5 --> X6[(".tryst file via SAF")]
    end
    subgraph Import
        I0["inspect(): read data.json only"] --> PV{"preview: what it holds;<br/>replace would delete newer data?"}
        PV -- "cancel" --> STOP["nothing changes"]
        PV -- "restore / merge instead / replace anyway" --> I1
        I1[(".tryst file")] --> I2["BackupCrypto: decrypt stream<br/>(wrong password → AEAD auth fail)"]
        I2 --> I3["unzip data.json + media"]
        I3 --> SV{"backup schemaVersion<br/>newer than this app?"}
        SV -- yes --> REJ["refuse: newer version<br/>(nothing written)"]
        SV -- no --> I8{"Replace my current data?<br/>(default on)"}
        I8 -- yes --> I9["wipe + restore in one transaction<br/>(media staged, swapped in on success)"]
        I8 -- no --> I4["INSERT OR REPLACE rows on top<br/>(defer_foreign_keys)"]
        I3 --> I10["PrefsBackup: apply settings.json if present,<br/>then reload every settings store in memory"]
        I3 --> I5["re-encrypt media under this device's key"]
    end
```

## 8. Auto-lock & picker handoff

Backgrounding locks after the user's **auto-lock delay** (Settings → Security and privacy; default **immediate**). Handing off
to the OS photo picker, camera or file picker unavoidably backgrounds the app, so those launches buy a one-shot
grace of 5 minutes (or the delay, if longer). The limit is checked from elapsed time when the app comes back
(`ON_START`), because a timer in a backgrounded process may never run (`AutoLockPolicy`).

```mermaid
flowchart TD
    BG["App backgrounded (ProcessLifecycle ON_STOP)"] --> Q{"picker/camera handoff?"}
    Q -->|"yes"| G["allowed = max(5 min, delay)"]
    Q -->|"no"| T["allowed = delay"]
    G --> Z{"allowed = 0?"}
    T --> Z
    Z -->|"yes (immediate)"| L["lock(): close DB · zero DEK · state = Locked"]
    Z -->|"no"| D["note elapsed time · schedule backup lock()"]
    D -->|"timer runs while away"| L
    D -->|"app foregrounded (ON_START)"| C{"away ≥ allowed?"}
    C -->|"yes"| L
    C -->|"no"| U["cancel timer · stay unlocked"]
```

## 9. Achievements (derivation)

Like insights, achievements hold **no state** — `AchievementEngine` replays the chronologically-sorted
log against each static `AchievementDef` to derive progress and the date it unlocked. The Insights
screen shows a teaser; the trophy icon opens the full screen.

```mermaid
flowchart LR
    LOG["EncounterRepository.observeAll()"] -->|"map on Dispatchers.Default"| EV["AchievementEngine.evaluate()<br/>(sort by date, replay)"]
    CAT["Achievements.catalog (67 static defs)"] --> EV
    EV -->|"per def, by Rule"| RULES["Count / Sum / Distinct / Streak"]
    RULES --> ST["AchievementStatus<br/>(current · unlocked · unlockedAt)"]
    ST --> SUM["summarize() → teaser rollup"]
    ST --> SCREEN["AchievementsScreen (grouped, progress bars)"]
    SUM --> TEASER["Insights teaser card → 'See all'"]
```


## 10. Cycle tracking (log, defaults, predictions)

Optional (Settings → Cycle tracking, CYC-1). One tap logs a whole period: `CycleDefaults` fills the most likely
length and per-day flow from what was actually entered for that person, and flags every filled value as an
estimate. `CyclePredictor` turns logged start dates into stats and a next-period range. Both are pure and
JVM-tested (D-64, D-65). Estimates never feed the next guess. From 0.7.4 on, period days can carry symptoms
(D-73), and `CycleDays` puts each person's cycle day on trysts, the Search Period filter and the Insights Cycle
section (D-74, D-75).

```mermaid
flowchart TD
    TAP["Started today / Another day<br/>(self or any partner)"] --> OV{"inside another period<br/>for this person?"}
    OV -->|yes| REF["refuse · overlap dialog"]
    OV -->|no| LEN{"2+ periods with a real end?"}
    LEN -->|yes| MED["usual length = median of recent real lengths"]
    LEN -->|no| STD["standard 5 days"]
    MED --> FLOW["per day: most-entered flow on that day<br/>(ties → heavier), else standard pattern"]
    STD --> FLOW
    FLOW --> SAVE["cycle_period (endEstimated) + cycle_day rows (estimated)"]
    SAVE --> EDIT["editing a day or picking the real end clears its flag"]

    SAVE --> GAPS["cycles = gaps between logged starts<br/>(last 6, gaps over 90 days ignored)"]
    GAPS --> N{"3+ cycles?"}
    N -->|no| NEED["'Predictions start after N more cycles'"]
    N -->|yes| SPR{"longest − shortest > 9 days?"}
    SPR -->|yes| IRR["'Recent cycles vary too much'"]
    SPR -->|no| RANGE["next start ≈ last + median<br/>range covers shortest..longest (≥ 2 days each side)"]
    RANGE --> SHOW{"Show predictions on?"}
    SHOW -->|yes| UI["Cycle card + person stats"]
    SHOW -->|yes, and calendar switch on| CAL["Trysts calendar: outlined strip<br/>on likely days from today on"]
    SAVE --> LOGCAL["Trysts calendar (if its switch is on):<br/>solid strip per person on logged days"]
    SHOW -->|no| HIDE["stats only"]
    SAVE --> SYM["daily symptoms on period days<br/>(one shared list, mild / medium / strong)"]
    SAVE --> CD["CycleDays.from(periods)"]
    CD --> TRY["tryst screen: each person's cycle day,<br/>marked when on a period"]
    CD --> FIL["Search Period filter:<br/>any · during a period · not"]
    CD --> INS2["Insights Cycle section:<br/>trysts on period or not"]
    SAVE --> SYM["daily symptoms on period days<br/>(one shared list, mild / medium / strong)"]
    SAVE --> CD["CycleDays.from(periods)"]
    CD --> TRY["tryst screen: each person's cycle day,<br/>marked when on a period"]
    CD --> FIL["Search Period filter:<br/>any · during a period · not"]
    CD --> INS2["Insights Cycle section:<br/>trysts on period or not"]
```
