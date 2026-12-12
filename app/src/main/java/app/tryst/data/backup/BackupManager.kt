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
package app.tryst.data.backup

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.tryst.core.crypto.BackupCrypto
import app.tryst.core.security.Pbkdf2
import app.tryst.core.session.SessionManager
import app.tryst.data.db.CatalogAdoption
import app.tryst.data.db.CatalogSeeds
import app.tryst.data.media.EncryptedMediaStore
import app.tryst.ui.common.AppVersion
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Full encrypted backup / restore (M5). Because the live data is encrypted under a device-bound
 * Keystore key (not portable), a backup **decrypts** the data while unlocked and **re-encrypts** the
 * whole container under a key derived from the user's backup password. Restore reverses it,
 * re-encrypting media under the current device's key.
 *
 * File layout: `MAGIC(8) | version(1) | salt(16) | iterations(4 BE)` in the clear, then a
 * [BackupCrypto] stream of a ZIP: `data.json` (every table, generic column dump) + `media/<id>`
 * (decrypted photo bytes) + an optional `settings.json` (v2, QOL-5 — see [PrefsBackup]). See
 * docs/EXPORT_FORMAT.md.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val session: SessionManager,
    private val mediaStore: EncryptedMediaStore,
) {
    /** Writes an encrypted backup to [out]. Counts as long-running work: no auto-lock while it runs (RV-R2). */
    suspend fun export(
        password: String,
        out: OutputStream,
        includeSettings: Boolean = true,
        onProgress: (BackupProgress) -> Unit = {},
    ): ExportResult = session.withSession(longRunning = true) { exportInternal(password, out, includeSettings, onProgress) }

    @Suppress("CyclomaticComplexMethod") // Straight-line assembly of the backup container (header + zip entries).
    private suspend fun exportInternal(
        password: String,
        out: OutputStream,
        includeSettings: Boolean = true,
        onProgress: (BackupProgress) -> Unit = {},
    ): ExportResult = withContext(Dispatchers.IO) {
        onProgress(BackupProgress(BackupStage.PREPARING))
        val counted = CountingOutputStream(out)
        val db = session.database().openHelper.writableDatabase
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val iterations = Pbkdf2.DEFAULT_ITERATIONS

        counted.write(MAGIC)
        counted.write(CURRENT_FORMAT_VERSION)
        counted.write(salt)
        counted.write(ByteBuffer.allocate(4).putInt(iterations).array())
        counted.flush()

        var photoCount = 0
        val key = Pbkdf2.derive(password, salt, iterations)
        ZipOutputStream(BackupCrypto.encryptingStream(key, counted)).use { zip ->
            onProgress(BackupProgress(BackupStage.DATABASE))
            zip.putNextEntry(ZipEntry("data.json"))
            // "meta" (0.7.2, BKP-3) says what made the backup and when, so a restore can describe it first and
            // a too-new backup can name the version it needs. Older apps never read it.
            val root = dumpDatabase(db).put(
                "meta",
                JSONObject()
                    .put("appVersion", AppVersion.name(appContext))
                    .put("appVersionCode", AppVersion.code(appContext))
                    .put("createdAt", System.currentTimeMillis()),
            )
            zip.write(root.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            // App settings (theme/general/Insights-layout/gallery-layout — QOL-5). Optional per the
            // export dialog's toggle; never includes the PIN/vault/biometric config, which live outside
            // these plain SharedPreferences stores entirely.
            if (includeSettings) {
                zip.putNextEntry(ZipEntry("settings.json"))
                zip.write(PrefsBackup.dumpAll(appContext).toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            // Encounter photos (rows in the media table) AND partner avatars (blobs referenced only by
            // Partner.photoMediaId, with no media-table row) — both must be backed up. They share the
            // media/<id> namespace; import saves any such entry by id, and the restored rows point back.
            val blobIds = LinkedHashSet<String>()
            db.query("SELECT id FROM media").use { c -> while (c.moveToNext()) blobIds.add(c.getString(0)) }
            db.query("SELECT photoMediaId FROM partners WHERE photoMediaId IS NOT NULL").use { c ->
                while (c.moveToNext()) blobIds.add(c.getString(0))
            }
            db.query("SELECT photoMediaId FROM profile WHERE photoMediaId IS NOT NULL").use { c ->
                while (c.moveToNext()) blobIds.add(c.getString(0))
            }
            // Person portraits (v15+): each row references its own blob; include them all so a restore
            // brings the whole portrait album back.
            db.query("SELECT mediaBlobId FROM person_photo").use { c ->
                while (c.moveToNext()) blobIds.add(c.getString(0))
            }
            photoCount = blobIds.size
            var done = 0
            for (id in blobIds) {
                if (!mediaStore.fileFor(id).exists()) continue // skip a dangling reference rather than fail
                zip.putNextEntry(ZipEntry("media/$id"))
                mediaStore.open(id).use { it.copyTo(zip) } // decrypt → re-encrypted by the container
                zip.closeEntry()
                onProgress(BackupProgress(BackupStage.PHOTOS, ++done, blobIds.size))
            }
            onProgress(BackupProgress(BackupStage.FINISHING))
        }
        ExportResult(counted.count, countRows(db, "encounters"), countRows(db, "partners"), photoCount)
    }

    /**
     * Restore an encrypted backup. When [wipeFirst] is true (Bundle-E Q1), every row in the backup's
     * `TABLES` list is deleted before the backup rows are inserted — the whole wipe+restore runs in a
     * single DB transaction so a failure rolls both halves back. When false (advanced), the previous
     * `INSERT OR REPLACE` merge semantics apply (with the known cascade side-effect on cross-refs).
     */
    suspend fun import(
        password: String,
        input: InputStream,
        wipeFirst: Boolean = false,
        onProgress: (BackupProgress) -> Unit = {},
    ): ImportResult {
        val tracker = ReadTracker()
        try {
            return session.withSession(longRunning = true) { importInternal(password, input, wipeFirst, onProgress, tracker) }
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw classify(e, tracker)
        }
    }

    /**
     * Reads what a backup holds without changing anything (BKP-3). The quick form ([fullCheck] false) decrypts
     * only `data.json`, enough to describe the backup before a restore and to spot what a "replace" would lose.
     * The full form decrypts every byte, so a damaged or cut-short file is caught, and counts the photos it
     * actually holds: that's "Check a backup".
     */
    suspend fun inspect(
        password: String,
        input: InputStream,
        fullCheck: Boolean = false,
        onProgress: (BackupProgress) -> Unit = {},
    ): BackupSummary {
        val tracker = ReadTracker()
        try {
            return inspectInternal(password, input, fullCheck, onProgress, tracker)
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw classify(e, tracker)
        }
    }

    @Suppress("NestedBlockDepth")
    private suspend fun inspectInternal(
        password: String,
        input: InputStream,
        fullCheck: Boolean,
        onProgress: (BackupProgress) -> Unit,
        tracker: ReadTracker,
    ): BackupSummary = withContext(Dispatchers.IO) {
        onProgress(BackupProgress(BackupStage.PREPARING))
        val key = readHeaderAndDeriveKey(password, input)
        var root: JSONObject? = null
        var hasSettings = false
        var photosFound = 0
        ZipInputStream(BackupCrypto.decryptingStream(key, input)).use { zip ->
            // data.json comes first and settings.json, when present, right after it. A quick look stops at the
            // first photo instead of decrypting them all.
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null && (fullCheck || !entry.name.startsWith("media/"))) {
                tracker.entries++
                when {
                    entry.name == "data.json" -> {
                        root = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                        onProgress(BackupProgress(BackupStage.DATABASE))
                    }
                    entry.name == "settings.json" -> hasSettings = true
                    entry.name.startsWith("media/") -> {
                        // Reading through is what proves the bytes decrypt (each segment is authenticated).
                        zip.copyTo(DiscardingOutputStream)
                        photosFound++
                        onProgress(BackupProgress(BackupStage.PHOTOS, photosFound, root?.let(::expectedPhotoCount)))
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val data = root ?: throw BackupException(BackupError.DAMAGED)
        summarize(data, hasSettings, if (fullCheck) photosFound else null)
    }

    private fun summarize(root: JSONObject, hasSettings: Boolean, photosFound: Int?): BackupSummary {
        val db = session.database().openHelper.writableDatabase
        val schema = root.optInt("schemaVersion", 0)
        val backupTables = root.optJSONObject("tables")
        val meta = root.optJSONObject("meta")
        val comesBack = idsReferencedByTrysts(root)
        // A table the backup has no entry for at all predates it; "replace" empties it here and refills nothing.
        val wouldRemove = TABLES
            .filter { backupTables?.has(it) != true }
            .associateWith { countUserRows(db, it, comesBack) }
            .filterValues { it > 0 }
        return BackupSummary(
            schemaVersion = schema,
            appVersion = appVersionOf(root),
            createdAt = meta?.optLong("createdAt", 0L)?.takeIf { it > 0L },
            trysts = tableRows(root, "encounters"),
            partners = tableRows(root, "partners"),
            photos = expectedPhotoCount(root),
            periods = tableRows(root, "cycle_period"),
            hasSettings = hasSettings,
            newerThanApp = schema > db.version,
            olderThanApp = schema < db.version,
            replaceWouldRemove = wouldRemove,
            photosFound = photosFound,
        )
    }

    /**
     * Rows in [table] that a "replace" would really lose: starter entries seeded on install don't count (a fresh
     * install puts them back), and neither do category entries the backup's own trysts refer to, because restore
     * re-adopts those from the trysts that use them (`CatalogAdoption`). What's left is what the user made and
     * the backup knows nothing about.
     */
    private fun countUserRows(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String, comesBack: Set<String>): Int {
        // Join tables and cycle_day have no single id column; every row of theirs counts.
        if (!hasIdColumn(db, table)) return countRows(db, table)
        val skip = CatalogSeeds.seededIds(table) + comesBack
        var count = 0
        db.query("SELECT id FROM $table").use { c ->
            while (c.moveToNext()) if (c.getString(0) !in skip) count++
        }
        return count
    }

    private fun hasIdColumn(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Boolean = db.query("PRAGMA table_info(`$table`)").use { c ->
        val name = c.getColumnIndex("name")
        generateSequence { if (c.moveToNext()) c.getString(name) else null }.any { it == "id" }
    }

    /**
     * Every id the backup's trysts mention in any column, with the `custom:` prefix dropped so it matches a
     * catalog row id. Splitting every text value on non-id characters is enough.
     */
    private fun idsReferencedByTrysts(root: JSONObject): Set<String> {
        val rows = root.optJSONObject("tables")?.optJSONArray("encounters") ?: return emptySet()
        val ids = HashSet<String>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            for (key in row.keys()) {
                val value = row.opt(key) as? String ?: continue
                // Lists are "A,B", maps are "0=A,1=B", user entries are "custom:<uuid>"; ids themselves are only
                // letters, digits, '_' and '-', so splitting on anything else finds them all.
                value.replace(CUSTOM_ID_PREFIX, "").split(ID_SEPARATORS).filterTo(ids) { it.isNotEmpty() }
            }
        }
        return ids
    }

    /** The app version a backup says made it ("meta", 0.7.2+); null for older backups. */
    private fun appVersionOf(root: JSONObject): String? = root.optJSONObject("meta")?.optString("appVersion")?.takeIf { it.isNotBlank() }

    /**
     * Reads the clear header (`MAGIC | version | salt | iterations`), rejects what isn't a backup this build
     * understands, and derives the key. Leaves [input] positioned at the encrypted stream.
     */
    private fun readHeaderAndDeriveKey(password: String, input: InputStream): ByteArray {
        val magic = ByteArray(MAGIC.size).also { readFully(input, it) }
        if (!magic.contentEquals(MAGIC)) throw BackupException(BackupError.NOT_A_BACKUP)
        val formatVersion = input.read()
        val salt = ByteArray(SALT_BYTES).also { readFully(input, it) }
        val iterations = ByteBuffer.wrap(ByteArray(4).also { readFully(input, it) }).int
        val problem = when {
            formatVersion > MAX_FORMAT_VERSION -> BackupError.NEWER_VERSION
            formatVersion < MIN_FORMAT_VERSION -> BackupError.NOT_A_BACKUP
            // The iteration count comes from the (untrusted) file header. Bound it: a crafted value like
            // Int.MAX_VALUE would otherwise hang the app for minutes deriving the key (DoS).
            iterations !in MIN_ITERATIONS..MAX_ITERATIONS -> BackupError.NOT_A_BACKUP
            else -> null
        }
        if (problem != null) throw BackupException(problem)
        return Pbkdf2.derive(password, salt, iterations)
    }

    /** Turns whatever went wrong into a [BackupException] the screen can explain. */
    private fun classify(e: Exception, tracker: ReadTracker): BackupException = when {
        e.message?.contains("ENOSPC", ignoreCase = true) == true || e.message?.contains("No space left", ignoreCase = true) == true ->
            BackupException(BackupError.DISK_FULL, e)
        // Nothing decrypted yet: the key was wrong (or the file is broken from the first byte).
        (e is GeneralSecurityException || e is IOException) && tracker.entries == 0 -> BackupException(BackupError.WRONG_PASSWORD, e)
        e is GeneralSecurityException || e is IOException -> BackupException(BackupError.DAMAGED, e)
        else -> BackupException(BackupError.OTHER, e)
    }

    /** How many zip entries have been read, so a failure can be told apart: wrong password (none) vs damaged file (some). */
    private class ReadTracker {
        var entries = 0
    }

    @Suppress("CyclomaticComplexMethod", "NestedBlockDepth", "LongMethod") // Multi-phase restore is clearer inline than split.
    private suspend fun importInternal(
        password: String,
        input: InputStream,
        wipeFirst: Boolean,
        onProgress: (BackupProgress) -> Unit,
        tracker: ReadTracker,
    ): ImportResult = withContext(Dispatchers.IO) {
        onProgress(BackupProgress(BackupStage.PREPARING))
        val key = readHeaderAndDeriveKey(password, input)
        val db = session.database().openHelper.writableDatabase
        val stagedIds = mutableListOf<String>()
        var result: ImportResult? = null
        try {
            // Phase 1: drain the ZIP. Read data.json into memory; write every media blob to its
            // STAGING path (`<id>.enc.staging`) — never touching the live `<id>.enc` until after the
            // DB commit succeeds. A mid-loop failure here leaves the on-disk media/ dir and the DB
            // untouched (Bundle-C N5).
            var dataJson: JSONObject? = null
            var settingsJson: JSONObject? = null
            var expectedPhotos: Int? = null
            ZipInputStream(BackupCrypto.decryptingStream(key, input)).use { zip ->
                var entry: ZipEntry? = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    when {
                        name == "data.json" -> {
                            val json = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                            dataJson = json
                            expectedPhotos = expectedPhotoCount(json)
                            onProgress(BackupProgress(BackupStage.DATABASE))
                        }
                        name == "settings.json" -> settingsJson = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                        name.startsWith("media/") -> {
                            val id = name.removePrefix("media/")
                            mediaStore.saveStaged(id, zip)
                            stagedIds += id
                            onProgress(BackupProgress(BackupStage.PHOTOS, stagedIds.size, expectedPhotos))
                        }
                    }
                    tracker.entries++
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            val root = dataJson ?: throw IOException("Backup missing data.json")
            // A backup from a newer Tryst can carry tables and columns this build doesn't have: inserting it would
            // either fail on an unknown column or quietly drop whole tables (a v20 backup into 0.6.x loses every
            // period). Refuse it up front, before anything is written.
            if (root.optInt("schemaVersion", 0) > db.version) {
                throw BackupException(BackupError.NEWER_VERSION, madeWith = appVersionOf(root))
            }
            onProgress(BackupProgress(BackupStage.FINISHING))

            // Phase 2: DB transaction — wipe (if requested) + restore. Both halves commit as one
            // atomic unit, so a mid-restore failure rolls the wipe back and leaves the user's data
            // exactly where it was.
            db.beginTransaction()
            try {
                db.execSQL("PRAGMA defer_foreign_keys = TRUE")
                if (wipeFirst) {
                    // Children before parents so FK order is respected even without the pragma.
                    for (table in TABLES.reversed()) db.execSQL("DELETE FROM $table")
                }
                restoreDatabaseIntoTx(db, root)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }

            // Phase 3: promote staged blobs into their live paths. DB is now committed; the restored
            // media/person_photo/partner/profile rows expect these files to exist. Promotion happens
            // after commit so a failure here doesn't corrupt the DB rollback in Phase 2.
            for (id in stagedIds) mediaStore.promoteStaged(id)

            // Phase 4: (wipe-first only) drop any remaining blob whose id isn't in the restored set —
            // that's the previous user data's media files, orphaned now that no row references them.
            if (wipeFirst) mediaStore.deleteOrphans(stagedIds.toSet())

            // Settings (QOL-5): present only if the export included them. A backup that predates
            // this feature, or was made with the toggle off, simply leaves the device's current
            // theme/general/Insights/gallery settings untouched.
            settingsJson?.let { PrefsBackup.restoreAll(appContext, it) }

            // Restore inserts rows raw — it does NOT replay migrations — so a backup made before a
            // catalog trim can reintroduce since-removed built-in act/kink ids. Adopt them into the
            // custom tables exactly like MIGRATION_9_10 does; no-op for current backups (idempotent).
            CatalogAdoption.adoptUnknownIds(db)
            result = ImportResult(
                trysts = tableRows(root, "encounters"),
                partners = tableRows(root, "partners"),
                photos = stagedIds.size,
                withSettings = settingsJson != null,
                periods = tableRows(root, "cycle_period"),
            )
        } finally {
            // Any staging file left over (loop-fail before Phase 3, or Phase-3 rename failure) is
            // just accumulated junk if we don't clean it. Best-effort sweep — doesn't touch live blobs.
            mediaStore.clearAllStaged()
        }
        result ?: throw BackupException(BackupError.OTHER)
    }

    private fun tableRows(root: JSONObject, table: String): Int = root.optJSONObject("tables")?.optJSONArray(table)?.length() ?: 0

    /**
     * How many photo blobs a backup holds, worked out the same way export gathers them: distinct ids across
     * tryst photos, portrait-album rows and partner and profile avatars (older backups have avatars with no
     * album row). Used for the restore preview and the progress bars.
     */
    private fun expectedPhotoCount(root: JSONObject): Int {
        val tables = root.optJSONObject("tables") ?: return 0
        val ids = HashSet<String>()
        fun collect(table: String, column: String) {
            val rows = tables.optJSONArray(table) ?: return
            for (i in 0 until rows.length()) {
                rows.optJSONObject(i)?.optString(column)?.takeIf { it.isNotBlank() && it != "null" }?.let(ids::add)
            }
        }
        collect("media", "id")
        collect("person_photo", "mediaBlobId")
        collect("partners", "photoMediaId")
        collect("profile", "photoMediaId")
        return ids.size
    }

    private fun countRows(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Int = db.query("SELECT COUNT(*) FROM $table").use { if (it.moveToFirst()) it.getInt(0) else 0 }

    @Suppress("NestedBlockDepth")
    private fun dumpDatabase(db: androidx.sqlite.db.SupportSQLiteDatabase): JSONObject {
        val tables = JSONObject()
        for (table in TABLES) {
            val rows = JSONArray()
            db.query("SELECT * FROM $table").use { c ->
                while (c.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until c.columnCount) {
                        val col = c.getColumnName(i)
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> row.put(col, JSONObject.NULL)
                            Cursor.FIELD_TYPE_INTEGER -> row.put(col, c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> row.put(col, c.getDouble(i))
                            else -> row.put(col, c.getString(i))
                        }
                    }
                    rows.put(row)
                }
            }
            tables.put(table, rows)
        }
        return JSONObject().put("schemaVersion", db.version).put("tables", tables)
    }

    /**
     * Insert every backup row into the DB. Runs inside a caller-owned transaction so wipe+restore
     * can commit atomically when the caller wants that (Bundle-E Q1). The caller is responsible for
     * `beginTransaction` / `setTransactionSuccessful` / `endTransaction` and for setting
     * `defer_foreign_keys` before this method starts inserting.
     */
    @Suppress("CyclomaticComplexMethod", "NestedBlockDepth")
    private fun restoreDatabaseIntoTx(db: androidx.sqlite.db.SupportSQLiteDatabase, root: JSONObject) {
        val tables = root.optJSONObject("tables") ?: return
        for (table in TABLES) {
            val rows = tables.optJSONArray(table) ?: continue
            val notNullDefaults = notNullColumnDefaults(db, table)
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val values = ContentValues()
                val keys = row.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    // Column names come from the untrusted backup JSON, and the framework's
                    // insert() appends them into the SQL column list unquoted — so reject
                    // anything that isn't a plain SQL identifier (real columns always match)
                    // to deny SQL injection via a crafted key. Defence-in-depth: import already
                    // requires the backup's password (AEAD-authenticated).
                    if (!COLUMN_NAME.matches(k)) continue
                    when {
                        row.isNull(k) -> values.putNull(k)
                        else -> when (val v = row.get(k)) {
                            is Int -> values.put(k, v.toLong())
                            is Long -> values.put(k, v)
                            is Double -> values.put(k, v)
                            is Boolean -> values.put(k, if (v) 1L else 0L)
                            else -> values.put(k, v.toString())
                        }
                    }
                }
                if (table == "media") {
                    // The stored path is device-specific — point it at this device's media dir.
                    values.getAsString("id")?.let { values.put("encFilePath", mediaStore.fileFor(it).absolutePath) }
                }
                // Backfill any NOT NULL column the backup lacks with the live schema's DEFAULT.
                // A pre-Vn backup naturally omits every column added in Vn+ migrations; without
                // this, the first row we try to insert blows up on the column's NOT-NULL constraint
                // on any *fresh* install whose entity forgot @ColumnInfo(defaultValue=…). Rows that
                // do carry the key stay as-is (defer_foreign_keys still governs FK ordering).
                for ((col, default) in notNullDefaults) {
                    if (values.containsKey(col)) continue
                    when (default) {
                        is Long -> values.put(col, default)
                        is Double -> values.put(col, default)
                        else -> values.put(col, default.toString())
                    }
                }
                db.insert(table, SQLiteDatabase.CONFLICT_REPLACE, values)
            }
        }
    }

    /**
     * `PRAGMA table_info(t)` rows for every NOT NULL column of [table] that carries a SQL DEFAULT,
     * mapped `column → default value` (typed to what ContentValues will accept). Columns without a
     * DEFAULT are deliberately absent — restore can't invent one safely for them, so an
     * older-backup row missing a required column without any default still fails loudly rather than
     * silently getting a fabricated zero/blank.
     */
    @Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements") // Guard-clause loop over PRAGMA rows.
    private fun notNullColumnDefaults(
        db: androidx.sqlite.db.SupportSQLiteDatabase,
        table: String,
    ): Map<String, Any> {
        val defaults = mutableMapOf<String, Any>()
        db.query("PRAGMA table_info(`$table`)").use { c ->
            val nameIdx = c.getColumnIndex("name")
            val typeIdx = c.getColumnIndex("type")
            val notNullIdx = c.getColumnIndex("notnull")
            val defaultIdx = c.getColumnIndex("dflt_value")
            val pkIdx = c.getColumnIndex("pk")
            while (c.moveToNext()) {
                if (c.getInt(notNullIdx) == 0) continue
                if (c.getInt(pkIdx) != 0) continue // PKs must come from the row itself.
                if (c.isNull(defaultIdx)) continue
                val raw = c.getString(defaultIdx).trim().trim('\'') // SQLite quotes text defaults.
                val typed: Any = when (c.getString(typeIdx).uppercase()) {
                    "INTEGER" -> raw.toLongOrNull() ?: continue
                    "REAL" -> raw.toDoubleOrNull() ?: continue
                    else -> raw // TEXT / BLOB / no-affinity — pass the literal through.
                }
                defaults[c.getString(nameIdx)] = typed
            }
        }
        return defaults
    }

    private fun readFully(input: InputStream, buf: ByteArray) {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) throw IOException("Truncated backup")
            off += n
        }
    }

    private companion object {
        val MAGIC = "TRYSTBK1".toByteArray(Charsets.US_ASCII) // 8 bytes

        // v1: data.json + media/ only. v2 (QOL-5) adds an optional settings.json entry — purely
        // additive, so a v1 backup still imports fine (settingsJson is just never populated).
        const val MIN_FORMAT_VERSION = 1
        const val MAX_FORMAT_VERSION = 2
        const val CURRENT_FORMAT_VERSION = MAX_FORMAT_VERSION
        const val SALT_BYTES = 16

        // How a tryst refers to a user-made catalog entry: "custom:<row id>".
        const val CUSTOM_ID_PREFIX = "custom:"

        // Anything that can't be part of a catalog id (enum-style names or UUIDs).
        val ID_SEPARATORS = Regex("[^A-Za-z0-9_-]+")

        // A plain SQL identifier — used to vet untrusted backup column names before they reach the
        // framework's (unquoted) INSERT column list.
        val COLUMN_NAME = Regex("[A-Za-z_][A-Za-z0-9_]*")

        // Sane bounds for the file-supplied PBKDF2 iteration count (default is 600k). The upper
        // bound caps key-derivation time so a malicious header can't freeze the app.
        const val MIN_ITERATIONS = 100_000
        const val MAX_ITERATIONS = 5_000_000

        // Insert order respects foreign keys (parents first); defer_foreign_keys also guards it.
        // `profile` has no FKs (single self row) — order is irrelevant for it.
        //
        // `recent_searches` is deliberately ABSENT (D-42): a backup is the one artefact that leaves the
        // device, and the user's search terms have no business travelling in it. Because this list also
        // drives restore, an import leaves the local search history untouched rather than wiping it.
        val TABLES = listOf(
            "partners", "profile", "locations", "tags", "positions", "acts", "kinks", "toys",
            "occasions", "ejaculation_locations", "orgasm_types", "orientations",
            "encounters", "media", "person_photo",
            "encounter_partner", "encounter_position", "encounter_tag",
            // CYC-1 (v20). A period before its days, so the days' foreign key resolves on restore.
            "cycle_period", "cycle_day",
            // Symptoms (v22): the list before the log, so both foreign keys resolve on restore.
            "cycle_symptom", "cycle_symptom_log",
        )
    }
}

/** Swallows bytes; reading a photo entry through it is what verifies it without storing it anywhere. */
private object DiscardingOutputStream : OutputStream() {
    override fun write(b: Int) = Unit

    override fun write(b: ByteArray, off: Int, len: Int) = Unit
}

/** Counts the bytes that pass through, so an export can report how big the file it wrote is. */
private class CountingOutputStream(private val inner: OutputStream) : OutputStream() {
    var count = 0L
        private set

    override fun write(b: Int) {
        inner.write(b)
        count++
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        inner.write(b, off, len)
        count += len
    }

    override fun flush() = inner.flush()

    override fun close() = inner.close()
}

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
