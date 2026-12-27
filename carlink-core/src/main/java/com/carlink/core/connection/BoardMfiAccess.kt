package com.carlink.core.connection

import android.content.Context
import android.os.Process
import android.os.SystemClock
import com.carlink.core.diagnostics.EventLog
import com.shilapi.xcertplay.adb.AdbKeys
import com.shilapi.xcertplay.adb.LocalAdb
import java.io.Closeable

/**
 * Read and write access for this app to the one I2C bus with Apple's chip, where only the file's permissions are in
 * the way ([BoardMfi.Search.NoAccess]). It asks the stereo's own ADB (127.0.0.1:5555). Many AC8257 units have
 * engineering firmware, whose ADB can run as root (`adb root`): then it is switched to root for this one command and
 * back again. Nothing on /system or /vendor changes, and the device file gets its own permissions back when the
 * stereo restarts.
 *
 * Only ever after the driver asked for it; [again] repeats a grant that worked, without showing anything.
 */
object BoardMfiAccess {
    enum class Result { GRANTED, NO_ADB, NOT_APPROVED, NOT_ROOT, REFUSED }

    /** The bus of Apple's chip on AC8257 units (docs/ASSESSMENT.md); the only one this ever opens up. */
    const val AUTOCHIPS_BUS = "/dev/i2c-6"

    /** What this needs of [LocalAdb], so every branch is testable. */
    internal interface Adb : Closeable {
        fun connect(mayAsk: Boolean): LocalAdb.Access
        fun shell(command: String): String?
        fun service(name: String): String?
    }

    /** The driver's request: the stereo may show "Allow USB debugging?" once. Blocking. */
    fun ask(context: Context): Result = run(context, mayAsk = true).also {
        if (it == Result.GRANTED) prefs(context).edit().putBoolean(KEY_GRANTED, true).apply()
    }

    /** After a restart, for a driver who asked once and got it. Blocking. */
    fun again(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GRANTED, false) && run(context, mayAsk = false) == Result.GRANTED

    private fun run(context: Context, mayAsk: Boolean): Result {
        val app = context.applicationContext
        val result = runCatching { grant(mayAsk, Process.myUid(), SystemClock::sleep) { open(app) } }.getOrDefault(Result.NO_ADB)
        EventLog.add("CarLink", "Board MFi chip access over the stereo's ADB: $result")
        return result
    }

    private fun open(context: Context): Adb {
        val adb = LocalAdb(AdbKeys.load(context))
        return object : Adb {
            override fun connect(mayAsk: Boolean) = adb.connect(mayAsk)
            override fun shell(command: String) = adb.shell(command)
            override fun service(name: String) = adb.service(name)
            override fun close() = adb.close()
        }
    }

    /** The file's owner becomes this app; its group, which the stereo's own services use, stays as it is. */
    internal fun command(uid: Int): String {
        require(uid >= Process.FIRST_APPLICATION_UID)
        return "chown $uid $AUTOCHIPS_BUS && chmod u+rw $AUTOCHIPS_BUS && echo granted"
    }

    internal fun grant(mayAsk: Boolean, uid: Int, sleep: (Long) -> Unit, open: () -> Adb): Result {
        open().use { adb ->
            when (adb.connect(mayAsk)) {
                LocalAdb.Access.READY -> Unit
                LocalAdb.Access.NOT_APPROVED -> return Result.NOT_APPROVED
                else -> return Result.NO_ADB
            }
            if (adb.isRoot()) return adb.own(uid)
            // Production firmware refuses root; don't restart its ADB for nothing.
            if (adb.shell("getprop ro.debuggable")?.trim() != "1") return Result.NOT_ROOT
            adb.service("root:")
        }
        // adbd restarts itself as root; the driver's approval of the key stays.
        repeat(ROOT_TRIES) {
            sleep(ROOT_WAIT_MILLIS)
            open().use { adb ->
                if (adb.connect(mayAsk = false) == LocalAdb.Access.READY && adb.isRoot()) {
                    return try { adb.own(uid) } finally { runCatching { adb.service("unroot:") } }
                }
            }
        }
        return Result.NOT_ROOT
    }

    private fun Adb.isRoot() = shell("id -u")?.trim() == "0"
    private fun Adb.own(uid: Int) =
        if (shell(command(uid))?.trim()?.endsWith("granted") == true) Result.GRANTED else Result.REFUSED

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("carlink_board_mfi", Context.MODE_PRIVATE)
    private const val KEY_GRANTED = "access_granted_once"
    private const val ROOT_TRIES = 8
    private const val ROOT_WAIT_MILLIS = 750L
}
