package com.carlink.core.connection

import com.carlink.core.connection.BoardMfiAccess.Result
import com.shilapi.xcertplay.adb.LocalAdb.Access
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardMfiAccessTest {
    private val uid = 10_123
    private val chown = BoardMfiAccess.command(uid)

    /** A stereo's adbd: `root:` works only on [debuggable] firmware, `unroot:` puts it back. */
    private inner class Stereo(
        var access: Access = Access.READY, var root: Boolean = false, val debuggable: Boolean = true,
        val rootWorks: Boolean = true, val refuses: Boolean = false,
    ) {
        val commands = mutableListOf<String>()
        val services = mutableListOf<String>()
        val asked = mutableListOf<Boolean>()
        var open = 0

        fun adb() = object : BoardMfiAccess.Adb {
            init { open++ }
            override fun connect(mayAsk: Boolean) = access.also { asked += mayAsk }
            override fun shell(command: String): String {
                commands += command
                return when (command) {
                    "id -u" -> if (root) "0" else "2000"
                    "getprop ro.debuggable" -> if (debuggable) "1" else "0"
                    chown -> if (root && !refuses) "granted" else "chown: Operation not permitted"
                    else -> error("unexpected command: $command")
                }
            }
            override fun service(name: String): String {
                services += name
                if (name == "root:" && rootWorks) root = true
                if (name == "unroot:") root = false
                return ""
            }
            override fun close() { open-- }
        }

        fun ask(mayAsk: Boolean = true) = BoardMfiAccess.grant(mayAsk, uid, {}) { adb() }.also { assertEquals("connections closed", 0, open) }
    }

    @Test fun onlyTheOneBusIsOpenedAndOnlyToThisApp() {
        assertEquals("chown 10123 /dev/i2c-6 && chmod u+rw /dev/i2c-6 && echo granted", chown)
        assertThrows(IllegalArgumentException::class.java) { BoardMfiAccess.command(0) }
    }

    @Test fun adbThatIsRootAlreadyIsLeftThatWay() {
        val stereo = Stereo(root = true)
        assertEquals(Result.GRANTED, stereo.ask())
        assertTrue(stereo.services.isEmpty())
    }

    @Test fun adbIsRootForTheOneCommandOnly() {
        val stereo = Stereo()
        assertEquals(Result.GRANTED, stereo.ask())
        assertEquals(listOf("root:", "unroot:"), stereo.services)
        assertFalse(stereo.root)
        assertEquals("only the first connection may show the stereo's question", listOf(true, false), stereo.asked)
    }

    @Test fun rootIsGivenBackEvenWhenTheChipIsRefused() {
        val stereo = Stereo(refuses = true)
        assertEquals(Result.REFUSED, stereo.ask())
        assertFalse(stereo.root)
    }

    @Test fun lockedFirmwareIsNotRestartedForNothing() {
        val stereo = Stereo(debuggable = false)
        assertEquals(Result.NOT_ROOT, stereo.ask())
        assertTrue(stereo.services.isEmpty())
        assertFalse(chown in stereo.commands)
    }

    @Test fun firmwareThatIgnoresTheRootRequestIsReported() {
        val stereo = Stereo(rootWorks = false)
        assertEquals(Result.NOT_ROOT, stereo.ask())
        assertFalse(chown in stereo.commands)
    }

    @Test fun noAdbAndNoApprovalAreToldApart() {
        assertEquals(Result.NO_ADB, Stereo(access = Access.UNREACHABLE).ask())
        assertEquals(Result.NO_ADB, Stereo(access = Access.UNSUPPORTED).ask())
        assertEquals(Result.NOT_APPROVED, Stereo(access = Access.NOT_APPROVED).ask())
    }

    /** After a restart nothing may pop up while driving. */
    @Test fun repeatingTheGrantNeverAsks() {
        val stereo = Stereo()
        assertEquals(Result.GRANTED, stereo.ask(mayAsk = false))
        assertTrue(stereo.asked.none { it })
    }
}
