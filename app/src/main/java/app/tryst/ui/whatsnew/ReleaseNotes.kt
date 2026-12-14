// SPDX-License-Identifier: GPL-3.0-or-later
// ╭──────────────────────────────────────────────────────────────────╮
// │  ┌●───●───●───●───●───●───●───●───●───●───●───●───●───●───●───┐  │
// │  │                                                            │  │
// │  ●   ██╗  ██╗    ██╗    ██╗                                   ●  │
// │  │   ██║  ██║    ██║    ██║           herbiewalker            │  │
// │  │   ███████║    ██║ █╗ ██║──●──●──●──┐                       │  │
// │  │   ██╔══██║    ██║███╗██║           │                       │  │
// │  ●   ██║  ██║    ╚███╔███╔╝           ●───⏣  code · tools     ●  │
// │  │   ╚═╝  ╚═╝     ╚══╝╚══╝                    homelab         │  │
// │  │                                                            │  │
// │  └●───●───●───●───●───●───●───●───●───●───●───●───●───●───●───┘  │
// ╰──────────────────────────────────────────────────────────────────╯
package app.tryst.ui.whatsnew

/**
 * One released version's user-facing notes. Bundled in-app (the app has no network, so nothing is
 * fetched) and shown both in the What's-new screen and the one-time post-update popup.
 *
 * Keep this in sync with the F-Droid changelog files under
 * `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` and the repo `CHANGELOG.md`:
 * on every release, bump `versionCode`/`versionName` in `app/build.gradle.kts`, add a matching
 * `<versionCode>.txt`, and prepend a new [ReleaseNote] here (newest first).
 */
data class ReleaseNote(
    val versionName: String,
    val versionCode: Long,
    val date: String,
    val highlights: List<String>,
)

object ReleaseNotes {
    /** Newest first. The first entry is treated as the current release. */
    val all: List<ReleaseNote> = listOf(
        ReleaseNote(
            versionName = "0.7.9",
            versionCode = 31,
            date = "2026-12-13",
            highlights = listOf(
                "Lock at once from any main tab or the launcher icon. Wrong PINs now bring growing waits before the wipe.",
                "Fingerprint unlock asks for your PIN after a restart or 3 days, so the first unlock after this update needs it.",
                "Locking is tighter after camera and file pickers, and a lock waits for a save to finish.",
                "Settings is a short list of pages now, with photo privacy under Security and clearer explanations.",
            ),
        ),
        ReleaseNote(
            versionName = "0.7.7",
            versionCode = 30,
            date = "2026-11-28",
            highlights = listOf(
                "Each orgasm, yours and each partner's, can now have a type and a finish location, in one row of chips.",
                "Build your own list of orgasm types under Settings. Suggestions learn from each person's own picks.",
                "Insights shows your types, partners' types and where partners finished, and Search can filter by type.",
            ),
        ),
        ReleaseNote(
            versionName = "0.7.6",
            versionCode = 29,
            date = "2026-11-27",
            highlights = listOf(
                "Insights has a new Cycle card. Pick a person to see their cycle and period lengths over time.",
                "It also shows how their logged days split by flow, their most common symptoms, and trysts during a period.",
                "The Insights time window applies, and the card can be hidden, moved and restyled like the others.",
            ),
        ),
        ReleaseNote(
            versionName = "0.7.5",
            versionCode = 28,
            date = "2026-11-27",
            highlights = listOf(
                "A tryst now shows, under its date, where each person in it was in their cycle that day.",
                "Days that fell on a period are marked, for you and for each partner with periods logged.",
                "Search's More filters gain Period: any day, during a period, or not during one.",
            ),
        ),
        ReleaseNote(
            versionName = "0.7.4",
            versionCode = 27,
            date = "2026-11-27",
            highlights = listOf(
                "Log symptoms on period days. Build one list for everyone you track, with nothing preset.",
                "Tap a symptom on a period day for mild, again for medium, then strong, then off.",
                "Manage the list under Settings, Cycle tracking, Symptoms, or from Edit symptoms on a period.",
            ),
        ),
        ReleaseNote(
            versionName = "0.7.3",
            versionCode = 26,
            date = "2026-11-25",
            highlights = listOf(
                "Everyone now gets their own color, so two people's periods never look alike on the calendar.",
                "Colors are picked from a small pop-up: 24 colors, or slide to any custom shade. A letter marks a color someone else has.",
                "The Cycle tab leaves off people set as Male. Anyone with periods already logged still shows.",
            ),
        ),
        ReleaseNote(
            versionName = "0.7.2",
            versionCode = 25,
            date = "2026-11-25",
            highlights = listOf(
                "Period days can show on the Trysts calendar, one colored strip per person. Turn it on in Settings, Cycle tracking.",
                "Pick a color for each partner and for yourself. It's used on the calendar and in Insights.",
                "Restoring a backup now shows what it holds first, and warns if Replace would delete anything an older backup doesn't have.",
                "New in Settings: Check a backup reads a backup file and makes sure it opens, without restoring anything.",
            ),
        ),
        ReleaseNote(
            versionName = "0.7.1",
            versionCode = 24,
            date = "2026-11-25",
            highlights = listOf(
                "Each person in the Cycle tab now shows their usual cycle length and usual period length.",
                "After three cycles, Tryst estimates when the next period will start and shows it as a range. It stays hidden when recent cycles vary a lot, and Settings, Show predictions turns it off.",
            ),
        ),
        ReleaseNote(
            versionName = "0.7.0",
            versionCode = 23,
            date = "2026-11-25",
            highlights = listOf(
                "Optional cycle tracking. It's off until you turn it on in Settings, Cycle tracking, which adds a Cycle tab.",
                "Log a period for yourself or a partner with one tap. Tryst fills in the most likely length and flow for each day and marks them as estimated until you change them.",
                "Cycle data is encrypted like everything else, is included in backups, and has its own Delete cycle data action in Settings.",
            ),
        ),
        ReleaseNote(
            versionName = "0.6.6",
            versionCode = 22,
            date = "2026-11-24",
            highlights = listOf(
                "Bar charts in Insights now show the real heights. Every bar used to fill the chart, even though the numbers above them were different.",
                "Each Insights section only offers the chart styles it can draw. Activity and Satisfaction offer Bars and Line, the breakdowns offer Bars and Donut. Picking Donut on Activity used to quietly show bars instead.",
            ),
        ),
        ReleaseNote(
            versionName = "0.6.5",
            versionCode = 21,
            date = "2026-11-03",
            highlights = listOf(
                "A reminder to back up your data, and Settings now shows when your last backup was made. Exporting and restoring show progress, a summary of what was saved or brought in, and specific errors when something goes wrong.",
                "The calendar keeps its place when you open a tryst and come back, and a new tryst starts on the day you tapped.",
                "Old photos that were stored sideways now draw upright. You can rotate a photo from the partner and profile photo strip.",
                "Setting a photo as a profile picture no longer copies it or resets its date. The photo viewer stays open when you rotate the screen, and failed actions now say so.",
            ),
        ),
        ReleaseNote(
            versionName = "0.6.4",
            versionCode = 20,
            date = "2026-11-03",
            highlights = listOf(
                "Photos you import now keep their date, camera, lens and GPS location. The details sheet shows when and where each was taken, with Copy and Open in Maps (after a confirm). Imports use the system file picker, which hands over the original photo. Tryst still asks for no permissions and has no network, so there is no place name or map.",
                "Photos in a person's album can now be favourited and captioned, like photos on a tryst. The favourites filter and search include them.",
                "Back from a photo returns to the photo grid, and swiping up on a photo opens its details.",
                "A backup made in this version won't restore into older versions of Tryst.",
            ),
        ),
        ReleaseNote(
            versionName = "0.6.3",
            versionCode = 19,
            date = "2026-11-01",
            highlights = listOf(
                "Deleting photos can now be undone. The photos disappear at once and an Undo bar stays for six seconds, so there is no confirm dialog to tap through.",
                "Group the Photos grid by day, month or year by pinching past the tile-size limits. Double-tap zoom now animates, and the viewer shows the grid thumbnail while the full photo loads. A one-time tip on the Photos tab explains the gestures.",
                "Long-press any icon button to see what it does. The launcher icon now follows your wallpaper colours when themed icons are on.",
                "A new Completionist achievement unlocks once every other achievement is unlocked. It will relock whenever a release adds new achievements.",
            ),
        ),
        ReleaseNote(
            versionName = "0.6.2",
            versionCode = 18,
            date = "2026-10-31",
            highlights = listOf(
                "A new optional Orientation field on your profile and on partners. You write the labels yourself under Settings → Manage orientations, so nothing is preset. Clear it any time, and deleting a label removes it from everyone who had it.",
                "It shows on the Partners list and is included in encrypted backups. A backup made in this version won't restore into older versions of Tryst.",
            ),
        ),
        ReleaseNote(
            versionName = "0.6.1",
            versionCode = 17,
            date = "2026-10-31",
            highlights = listOf(
                "Swiping between photos works again in the full-screen viewer. You can also delete a photo from there, or swipe down to close it.",
                "Long-press a photo, then drag across others to select a run. The Photos tab now has a fast scroller: grab the thumb at the edge to jump through your timeline, with a month and year bubble.",
                "Zoom follows your fingers, a zoomed photo can't be dragged off screen, and the viewer's extra actions moved into a More menu so the toolbar stays tidy.",
            ),
        ),
        ReleaseNote(
            versionName = "0.6.0",
            versionCode = 16,
            date = "2026-09-30",
            highlights = listOf(
                "Your theme, Insights layout, and Photos layout settings now survive an encrypted backup — restore them on a new phone instead of starting from scratch. Turn it off per export, or reset just your preferences from Settings → Danger zone without touching any of your data.",
                "A warmer color palette pulled straight from the app icon's own gradient — purple and pink, in both light and dark mode.",
                "Settings screen cleanup: plainer rows, a clearer Save button in the encounter editor, and more consistent rounded corners throughout.",
            ),
        ),
        ReleaseNote(
            versionName = "0.5.8",
            versionCode = 15,
            date = "2026-09-06",
            highlights = listOf(
                "Fresh app icon: a T-heart mark on a pink-to-purple gradient. Replaces the placeholder flame that had been shipping since v0.2.",
                "Adaptive-icon setup so launcher shape masks (circle, squircle, teardrop) render cleanly on Android 12+.",
                "No feature or behaviour changes in this release — the app under the icon is v0.5.7 with the same features.",
            ),
        ),
        ReleaseNote(
            versionName = "0.5.7",
            versionCode = 14,
            date = "2026-08-31",
            highlights = listOf(
                "Optional re-auth to open the Photos tab. Turn it on in Settings → Gallery; the Photos tab then asks for biometric or your device screen lock before it opens. Handy when you sometimes hand the unlocked phone to someone.",
                "Pick a grace window so a quick tab switch away and back doesn't re-prompt (Immediate / 15s / 30s / 1 min / 5 min, default 30s).",
                "The toggle stays hidden on devices with no biometric and no screen lock, since the OS has no way to gate.",
            ),
        ),
        ReleaseNote(
            versionName = "0.5.6",
            versionCode = 13,
            date = "2026-08-31",
            highlights = listOf(
                "Photo captions surface under the tile too. When \"Show date · partner under tiles\" is on (Settings → Gallery), a photo's caption shows as a second line under its tile; the Feed layout shows up to two lines of caption below the date row.",
            ),
        ),
        ReleaseNote(
            versionName = "0.5.5",
            versionCode = 12,
            date = "2026-08-31",
            highlights = listOf(
                "CSV import gets its own full-screen page (Settings → Import from CSV). Every mapping field is now visible at once with room to breathe, plus a detected-rows summary and a hint about what column formats work.",
                "Bulk photo reassign has a full-screen tryst picker with a search field, so a large log no longer forces a long scroll.",
            ),
        ),
        ReleaseNote(
            versionName = "0.5.4",
            versionCode = 11,
            date = "2026-08-31",
            highlights = listOf(
                "Edit photos in place. From the photo viewer, tap the pencil to rotate 90° left or right, or open a full-screen cropper with corner handles and Free / 1 : 1 / 4 : 3 / 16 : 9 aspect presets.",
                "Edits replace the photo in place, still encrypted; embedded EXIF metadata (camera, GPS) is dropped in the re-encode.",
            ),
        ),
        ReleaseNote(
            versionName = "0.5.3",
            versionCode = 10,
            date = "2026-08-31",
            highlights = listOf(
                "Photo captions. Add a short note to any of your tryst photos from the photo viewer — searchable across the app, and included in your encrypted backup. Pick where the caption editor lives in Settings → Gallery → Photo captions: the info panel, a new top-toolbar button, both (the default), or off.",
                "Search now looks at photo captions too. Typing a caption phrase surfaces the tryst it belongs to.",
            ),
        ),
        ReleaseNote(
            versionName = "0.5.2",
            versionCode = 9,
            date = "2026-07-30",
            highlights = listOf(
                "Add new categories on the fly. Every catalog list in the encounter editor — acts, positions, kinks, toys, occasions, finish locations — now has an \"Add a new one…\" field at the bottom of its More… sheet. Type a name, tap Add, and it's saved AND selected for the current tryst — no more trip to Settings for a one-off entry.",
                "Fix: drilling into \"You\" from the People layout now has a back button and honours the system back gesture, so you can leave the self drill without closing the Photos tab.",
                "Fix: partner and profile pictures from older backups now show correctly in the partner editor and Your profile page. The strip used to render empty when the avatar came from a v13/v14 backup because it wasn't yet tracked as a portrait; the app now auto-adopts those blobs into the portrait album on first open.",
                "Import backup: new \"Replace my current data with the backup (recommended)\" checkbox — on by default — makes restore atomic and predictable. Turn it off if you deliberately want to merge two datasets.",
            ),
        ),
        ReleaseNote(
            versionName = "0.5.1",
            versionCode = 8,
            date = "2026-07-30",
            highlights = listOf(
                "Fix: drilling into \"You\" from the People layout no longer shows every partner's portrait album — only your own portraits and solo tryst photos appear, as intended.",
                "Fix: the Photos search bar now filters portraits too. Typing a partner's name returns their tryst photos and their portraits — not everyone else's portraits.",
                "Fix: \"Set as avatar for {partner}\" from the photo viewer now stores the new avatar in that partner's portrait album, so the strip in the partner editor shows a checkmark on it and lets you delete it later.",
                "Fix: deleting the portrait that is the current avatar now clears the avatar reference too, instead of leaving the partner (or your profile) pointing at a deleted picture.",
                "Fix: restoring an encrypted backup is now atomic — a mid-restore failure (disk full, corrupted file) leaves your existing data untouched instead of half-swapping the database.",
                "Privacy hardening: the import-diagnostic log line is now fully stripped from release builds.",
            ),
        ),
        ReleaseNote(
            versionName = "0.5.0",
            versionCode = 7,
            date = "2026-07-30",
            highlights = listOf(
                "Photos gallery. A new Photos tab collects every photo you've attached to a tryst in one browsable place — grouped by date, a flat grid, by partner, or a large feed. Tap for a full-screen viewer with pinch-zoom, swipe, slideshow, and a jump-to-tryst button.",
                "Multi-photo albums per person. Add several photos to any partner (or your own profile) from the full-screen partner editor, and pick any of them as their avatar. Portraits appear in the Photos gallery alongside encounter photos.",
                "Photo details on-device. An info button in the viewer shows a photo's embedded date, dimensions, camera, and coordinates when present — read straight from the file, nothing sent anywhere.",
                "Blur photos until tapped (optional). Turn it on in Settings → Gallery so the Photos tab opens blurred behind a Show-photos tap — handy if you might hand your unlocked phone to someone.",
                "Favourite photos and multi-select. Heart a photo, filter to favourites only, or long-press to bulk-favourite, delete, or move photos to a different tryst.",
                "Solo tryst photos are attributed to You. They appear alongside your self-profile portraits when drilling into your own person, instead of hiding in a nameless Solo bucket.",
                "Add-to-person from the viewer. Copy any photo into a partner's or your own portrait album in one tap — the source photo stays where it is.",
                "Fix: restoring an older backup on a fresh install now works (a NOT-NULL constraint on the new photo-favourite column no longer blocks import).",
            ),
        ),
        ReleaseNote(
            versionName = "0.4.0",
            versionCode = 6,
            date = "2026-07-11",
            highlights = listOf(
                "Search your whole history. A search icon on Trysts finds encounters by note, partner, and every category — acts, positions, kinks, and more — ignoring case and accents.",
                "Narrow results with filters: date window, partner, rating, and photos up front, plus a \"More filters\" sheet for place, mood, protection, weekday, time of day, duration, and the rest. Results update as you tap.",
                "Recent searches are remembered on this device, inside your encrypted database — never in plain settings, and never included in a backup.",
                "Insights has a time range. Focus every stat and chart on a year, a quarter, or a custom window; your choice is remembered.",
            ),
        ),
        ReleaseNote(
            versionName = "0.3.2",
            versionCode = 5,
            date = "2026-07-03",
            highlights = listOf(
                "Categories are now fully yours. Tryst ships only a couple of neutral starters and you build the rest — acts, kinks, positions, toys, occasions, and finish locations are all your own entries now.",
                "Occasions and finish locations joined the customizable set, so you can name them however you like.",
                "Each category gets its own polished management page under Settings → Categories: add, rename, or remove entries with room to breathe.",
                "Everything you'd already logged is kept and converted automatically — nothing is lost.",
                "Tip: re-export your backup after updating so a future restore keeps the new naming.",
            ),
        ),
        ReleaseNote(
            versionName = "0.3.1",
            versionCode = 4,
            date = "2026-07-03",
            highlights = listOf(
                "Positions and toys are now yours to customize too — Tryst ships a small, non-explicit starter set and you add or rename your own. Anything you'd already logged is kept and converted automatically.",
                "Add your own toys under Settings → Manage custom toys, just like custom acts, kinks, and positions.",
                "Tip: re-export your backup after updating so a future restore keeps the new naming.",
            ),
        ),
        ReleaseNote(
            versionName = "0.3.0",
            versionCode = 3,
            date = "2026-07-02",
            highlights = listOf(
                "Acts and kinks are now yours to customize — Tryst ships a small, non-explicit starter set and you add or rename your own. Anything you'd already logged is kept and converted automatically.",
                "Add your own kinks, just like custom acts and positions — they count fully in Insights and Achievements.",
                "Rename any custom act, kink, or position in place, and the change follows every logged tryst.",
                "New setting: open Trysts in calendar view by default.",
                "Your most-used options now surface right in the editor, so frequent picks are one tap away.",
                "Tip: re-export your backup after updating so a future restore keeps the new naming.",
            ),
        ),
        ReleaseNote(
            versionName = "0.2.0",
            versionCode = 2,
            date = "2026-06-21",
            highlights = listOf(
                "Redesigned calendar: tonal day chips with an activity heatmap, a month/week toggle, and swipe to change month.",
                "Ejaculation location is now multi-select per orgasm, with an \"in the shower\" option.",
                "New \"Friend / family's place\" location, plus more built-in positions and acts.",
                "One act moved to Kinks & BDSM, and clearer oral-position names — your history is migrated automatically.",
                "Haptics now buzz when enabled in Settings.",
                "Tip: re-export your backup after updating so a future restore keeps the new naming.",
            ),
        ),
        ReleaseNote(
            versionName = "0.1.0",
            versionCode = 1,
            date = "2026-06-13",
            highlights = listOf(
                "First public release of Tryst.",
                "Everything stays on this device — no account, no sync, and no internet access at all.",
                "Encrypted database and encrypted photo storage, locked behind your PIN with optional biometric unlock.",
                "Log encounters and partners in rich detail, and explore on-device Insights and Achievements.",
                "Move to a new phone with a single password-encrypted backup file.",
            ),
        ),
    )

    /** Notes for versions newer than [sinceVersionCode], newest first — drives the post-update popup. */
    fun since(sinceVersionCode: Long): List<ReleaseNote> = all.filter { it.versionCode > sinceVersionCode }
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
