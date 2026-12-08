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
package app.tryst.core.security

import android.util.AtomicFile
import java.io.IOException

/**
 * Replaces the file's contents so that a crash or power loss leaves either the old text or the new, never an
 * empty file: [AtomicFile] writes a sibling, forces it to disk, and only then renames it over the original.
 * For the small key files, where a lost write means lost data.
 */
internal fun AtomicFile.writeDurably(content: String) {
    val out = startWrite()
    try {
        out.write(content.toByteArray())
        finishWrite(out)
    } catch (e: IOException) {
        failWrite(out)
        throw e
    }
}

/** The file's text, after [AtomicFile] has cleaned up anything an interrupted write left behind. */
internal fun AtomicFile.readString(): String = String(readFully())

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
