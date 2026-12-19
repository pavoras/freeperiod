package org.freeperiod.app.backup

import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.freeperiod.app.data.Repository
import org.freeperiod.app.data.SettingsStore
import org.freeperiod.engine.backup.BackupCodec

/** Folders picked in the system folder picker; access survives restarts until released. */
interface FolderAccess {
    /** Keeps access and returns the folder's display name. */
    fun keep(uri: String): String
    fun release(uri: String)
    fun open(uri: String): BackupFolder
}

/** A folder the user picked; the app only writes, lists and removes its own automatic backups there. */
interface BackupFolder {
    suspend fun names(): List<String>
    suspend fun write(name: String, bytes: ByteArray)
    suspend fun delete(name: String)
}

/** Keeps the automatic-backup password unreadable outside this device (Android Keystore in the app). */
interface PasswordSeal {
    fun seal(password: CharArray): String
    /** Null when the key is gone, e.g. after a device transfer. */
    fun open(sealed: String): CharArray?
}

const val AUTO_BACKUPS_KEPT = 5
// " (1)": a copy the folder made when an older version wrote twice in one minute; it sorts just before its original.
private val autoName = Regex("""freeperiod-auto-\d{4}-\d{2}-\d{2}-\d{4}( \(\d+\))?\.fpbackup""")
fun autoBackupName(now: LocalDateTime): String {
    fun two(value: Int) = value.toString().padStart(2, '0')
    val stamp = "${now.year.toString().padStart(4, '0')}-${two(now.month.number)}-${two(now.day)}-${two(now.hour)}${two(now.minute)}"
    return "freeperiod-auto-$stamp.fpbackup"
}

/** Names sort chronologically; other files in the folder are never touched. */
fun autoBackupsToDelete(names: List<String>, keep: Int = AUTO_BACKUPS_KEPT): List<String> =
    names.filter(autoName::matches).sortedDescending().drop(keep)

class AutoBackup(
    private val repository: Repository,
    private val settings: SettingsStore,
    private val seal: PasswordSeal,
    private val folders: FolderAccess,
    private val now: () -> LocalDateTime = ::localNow,
) {
    private val running = Mutex()

    /** Writes one encrypted backup and keeps the newest five; records the outcome for the backup screen. */
    suspend fun run(): Boolean = running.withLock {
        val config = settings.settings.first()
        val uri = config.autoBackupFolder ?: return@withLock false
        val ok = try {
            val password = config.autoBackupPassword?.let(seal::open) ?: throw IoException()
            val bytes = try {
                val snapshot = repository.snapshot()
                withContext(Dispatchers.Default) { BackupCodec.encode(snapshot, password) }
            } finally { password.fill('\u0000') }
            val target = folders.open(uri)
            target.write(autoBackupName(now()), bytes)
            bytes.fill(0)
            autoBackupsToDelete(target.names()).forEach { target.delete(it) }
            true
        } catch (_: Exception) { false }
        val date = now().date
        settings.update { it.copy(autoBackupLast = if (ok) date else it.autoBackupLast, autoBackupFailed = !ok) }
        ok
    }

    /** Stores the folder and the sealed password, then writes the first backup right away. */
    suspend fun enable(uri: String, password: CharArray, interval: AutoBackupInterval): Boolean {
        val previous = settings.settings.first().autoBackupFolder
        val name = try { folders.keep(uri) } catch (_: Exception) { return false }
        val sealed = seal.seal(password)
        if (previous != null && previous != uri) runCatching { folders.release(previous) }
        settings.update { it.copy(autoBackupFolder = uri, autoBackupFolderName = name, autoBackupInterval = interval,
            autoBackupPassword = sealed, autoBackupLast = null, autoBackupFailed = false) }
        return run()
    }

    suspend fun setInterval(interval: AutoBackupInterval) = settings.update { it.copy(autoBackupInterval = interval) }

    /** Forgets folder and password; backups already saved stay where they are. */
    suspend fun turnOff() {
        settings.settings.first().autoBackupFolder?.let { runCatching { folders.release(it) } }
        settings.update { it.copy(autoBackupFolder = null, autoBackupFolderName = null, autoBackupPassword = null,
            autoBackupLast = null, autoBackupFailed = false) }
    }
}

@OptIn(ExperimentalTime::class)
private fun localNow(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
