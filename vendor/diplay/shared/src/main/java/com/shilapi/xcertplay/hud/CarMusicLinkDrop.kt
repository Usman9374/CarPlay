package com.shilapi.xcertplay.hud

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager // CarPlay
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.shilapi.xcertplay.network.HiddenApis // CarPlay

/** The car's Bluetooth music link (A2DP sink), as far as the drop needs it. */
internal interface CarMusicLink {
    /** Addresses whose music link is up, or null while the profile can't be read. */
    fun connected(): List<String>?
    /** true accepted, false refused, null when the platform has no such call. */
    fun disconnect(address: String): Boolean?
    fun connect(address: String): Boolean?
    /** Whether the device is still paired with the car, or null when that can't be read. */
    fun bonded(address: String): Boolean?
}

/** The device whose music link DiPlay dropped, kept across an app kill until it is restored. */
internal interface CarMusicLinkJournal {
    fun dropped(): String?
    fun write(address: String?): Boolean
}

/** What to do and what the report says; no Android calls, so every branch is testable. */
internal class CarMusicLinkGuard(
    private val journal: CarMusicLinkJournal,
    private val what: String = "music", // CarPlay: the calls link (hands-free) uses the same rules
    private val consequence: String = "CarPlay music may pause", // CarPlay
) {
    /** Whether the last [drop] disconnected this session's link; counts toward the re-drop cap. */
    var dropped = false
        private set

    /** Drops this session's link if it is up, and returns the report line. */
    fun drop(link: CarMusicLink, address: String): String {
        val up = link.connected() ?: return "car Bluetooth $what drop skipped: the car's $what profile can't be read"
        if (up.none { it.equals(address, ignoreCase = true) }) {
            return "car Bluetooth $what not connected for this session's iPhone; nothing to drop yet"
        }
        // One note at a time: a link still noted for another iPhone is handed back first. If that doesn't go
        // through (refused, or no connect()), this session's drop still goes ahead and replaces the note, so
        // this iPhone isn't left paused behind a hand-back that can't succeed.
        val stale = runCatching { journal.dropped() }.getOrNull()
        val staleLine = if (stale != null && !stale.equals(address, ignoreCase = true)) restore(link) else null
        return listOfNotNull(staleLine, dropOwn(link, address)).joinToString("; ")
    }

    private fun dropOwn(link: CarMusicLink, address: String): String {
        // commit() first: an app kill after the call must leave the note that brings the link back.
        if (!runCatching { journal.write(address) }.getOrDefault(false)) {
            return "car Bluetooth $what drop skipped: the restore note could not be saved"
        }
        return when (link.disconnect(address)) {
            true -> {
                dropped = true
                "car Bluetooth $what dropped for this session's iPhone until CarPlay ends"
            }
            false -> {
                clear()
                "car Bluetooth $what drop refused by the head unit; $consequence"
            }
            null -> {
                clear()
                "car Bluetooth $what drop unavailable on this head unit; $consequence"
            }
        }
    }

    /** Brings back only a link DiPlay dropped. Returns the report line, or null when nothing was dropped. */
    fun restore(link: CarMusicLink): String? {
        val address = runCatching { journal.dropped() }.getOrNull() ?: return null
        when (link.bonded(address)) {
            false -> {
                clear()
                return "car Bluetooth $what not restored: the iPhone is no longer paired with the car"
            }
            null -> return "car Bluetooth $what restore postponed: Bluetooth can't be read; DiPlay retries when it opens"
            true -> Unit
        }
        val up = link.connected()
            ?: return "car Bluetooth $what restore postponed: the car's $what profile can't be read; DiPlay retries when it opens"
        if (up.any { it.equals(address, ignoreCase = true) }) {
            clear()
            return "car Bluetooth $what back: the link is up again"
        }
        return when (link.connect(address)) {
            true -> {
                clear()
                "car Bluetooth $what reconnect requested"
            }
            // No connect() to call (seen on an ECARX KX11, Android 9): a retry can't help.
            null -> {
                clear()
                "car Bluetooth $what can't be reconnected on this head unit: connect() is not available"
            }
            // A refused request may succeed later, so it keeps the note for a retry.
            false -> "car Bluetooth $what reconnect refused; DiPlay tries again when it opens"
        }
    }

    private fun clear() {
        runCatching { journal.write(null) }
    }

    companion object {
        /** Why this session leaves the car's music link alone, or null to drop it. */
        fun skipReason(enabled: Boolean, carBluetoothAudio: Boolean, address: String?): String? = when {
            !enabled -> "off in Settings"
            carBluetoothAudio -> "car Bluetooth music left on: CarPlay audio plays over the car's Bluetooth"
            address == null -> "car Bluetooth music left on: no iPhone known for this session"
            else -> null
        }

        /** Whether a state change of [device] means the car's music link to [phone] is (coming) up. */
        fun linkUp(state: Int, device: String?, phone: String?): Boolean =
            phone != null && device.equals(phone, ignoreCase = true) &&
                (state == BluetoothProfile.STATE_CONNECTED || state == BluetoothProfile.STATE_CONNECTING)
    }
}

/**
 * Optional: while a CarPlay session runs, drop the car's own Bluetooth music link (A2DP sink) to this
 * session's iPhone, and again each time the car brings it back.
 *
 * In the stock Android 9 sink, an A2DP stream that starts while the sink holds no audio focus gets an
 * AVRCP pause straight away, so the iPhone pauses CarPlay music (#877, #1343). Only the music link goes;
 * calls (HFP) and the pairing stay. Some seconds after the session ends, unless a new session took over,
 * only a link DiPlay dropped is connected again, if the iPhone is still paired. A note saved before each drop brings the link back after an app kill.
 * The calls are hidden platform methods; a head unit that refuses them is reported, not retried. On an ECARX
 * KX11 (Android 9) disconnect() works, but connect() throws NoSuchMethodException, so DiPlay can't bring the
 * link back there; after a session it stayed down for at least a minute.
 */
object CarMusicLinkDrop : CarBluetoothLinkDrop(CarBluetoothLinkKind.MUSIC)

/**
 * CarPlay: the same for the car's hands-free (calls) link. While it is up, iOS can send a call to the car's own
 * Bluetooth instead of CarPlay, and the driver has to pick CarPlay again in the call's audio list. It is never
 * dropped during a call the car itself carries ([CarBluetoothLinkDrop.carCarriesCall]).
 */
object CarCallLinkDrop : CarBluetoothLinkDrop(CarBluetoothLinkKind.CALLS)

/** CarPlay: what tells the two links apart. The profiles and their actions are hidden from the public SDK. */
internal enum class CarBluetoothLinkKind(
    val what: String, val consequence: String, val prefs: String, val profile: Int, val action: String,
) {
    MUSIC("music", "CarPlay music may pause", "diplay_car_music_link", 11, // BluetoothProfile.A2DP_SINK
        "android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED"),
    CALLS("calls", "calls may play over the car's own Bluetooth", "carplay_car_call_link", 16, // BluetoothProfile.HEADSET_CLIENT
        "android.bluetooth.headsetclient.profile.action.CONNECTION_STATE_CHANGED"),
}

open class CarBluetoothLinkDrop internal constructor(private val kind: CarBluetoothLinkKind) {
    private companion object {
    const val TAG = "DiPlay-CarMusicLink"
    const val KEY_DROPPED = "dropped_address"
    /** CarLink: #202 BluetoothProfile.HEADSET_CLIENT, hidden from the public SDK. */
    const val PROFILE_HEADSET_CLIENT = 16
    /** The car may report the link several times in a row; one try per burst. */
    const val DEBOUNCE_MILLIS = 500L
    /**
     * A wireless session that reconnects comes back within seconds; restoring at once would hand the next
     * session a link that pauses its music before it can be dropped again.
     */
    const val RESTORE_DELAY_MILLIS = 20_000L
    /** A profile proxy that never answers must not hold the queue. */
    const val PROXY_TIMEOUT_MILLIS = 5_000L
    /** At most this many drops in [DROP_WINDOW_MILLIS]; then the session leaves the link alone. */
    const val MAX_DROPS_PER_WINDOW = 5
    const val DROP_WINDOW_MILLIS = 60_000L
    /** CarPlay: how soon to look again when the car's own call kept its link. */
    const val CALL_RECHECK_MILLIS = 5_000L
    }

    private var waitingForCall = false // CarPlay

    private val main by lazy { Handler(Looper.getMainLooper()) }

    // Main thread only.
    private var owner: Any? = null
    private var address: String? = null
    private var log: (String) -> Unit = {}
    private var proxy: BluetoothProfile? = null
    private var proxyRequested = false
    private val waiting = mutableListOf<(BluetoothProfile?) -> Unit>()
    private var receiver: BroadcastReceiver? = null
    private var unavailable = false // the platform has no disconnect(); not asked again in this process
    private var app: Context? = null
    private var restoreLog: (String) -> Unit = {}
    private var restorePending = false
    private var dropMissedProxy = false
    private var capped = false
    private val dropTimes = ArrayDeque<Long>()
    private val drop = Runnable { withProxy { dropWith(it) } }
    private val restoreLater = Runnable { restore(restoreLog) }
    // The request stays outstanding: a late proxy is kept for the next call instead of asking twice.
    private val proxyTimeout = Runnable { if (proxy == null && waiting.isNotEmpty()) flush(null) }

    /**
     * Drops the link for [owner]'s session if [enabled]. [address] is this session's iPhone: the device the
     * wireless iAP2 link was opened to, or the iPhone chosen in DiPlay for a wired session.
     */
    fun start(
        context: Context,
        owner: Any,
        enabled: Boolean,
        carBluetoothAudio: Boolean,
        address: String?,
        stillActive: () -> Boolean,
        log: (String) -> Unit,
    ) {
        val appContext = context.applicationContext
        main.post {
            app = appContext
            // A late start behind its own stop must not leave a drop that nothing ends.
            if (!stillActive()) return@post
            val skip = CarMusicLinkGuard.skipReason(enabled, carBluetoothAudio, address)
                ?: if (unavailable) "car Bluetooth ${kind.what} drop unavailable on this head unit; ${kind.consequence}" else null
            if (skip != null) {
                if (enabled) log(skip)
                // This session leaves the link alone: end any earlier drop, also one of a replaced controller,
                // and hand back a link a killed session left dropped.
                if (this.owner != null) end(log) else scheduleRestore(log)
                return@post
            }
            main.removeCallbacks(restoreLater)
            restorePending = false
            if (this.owner === owner && this.address.equals(address, ignoreCase = true)) {
                // A new session of the same controller starts with a fresh re-drop budget.
                if (capped) {
                    resetCap()
                    register(appContext)
                }
                scheduleDrop()
                return@post
            }
            // A replacement controller takes over; the saved note stays, so its restore still runs at the end.
            unregister()
            resetCap()
            this.owner = owner
            this.address = address
            this.log = log
            register(appContext)
            withProxy { if (this.owner === owner) dropWith(it) }
        }
    }

    /** Ends [owner]'s drop and later connects the link again if DiPlay dropped it; an older owner can't end a newer one. */
    fun stop(context: Context, owner: Any, log: (String) -> Unit) {
        val appContext = context.applicationContext
        main.post {
            if (this.owner !== owner) return@post
            app = appContext
            end(log)
        }
    }

    /** Brings back a link left dropped by a session that ended without a clean close (app kill, crash). */
    fun restoreIfNeeded(context: Context) {
        val appContext = context.applicationContext
        main.post {
            app = appContext
            // A restore already queued by a session end keeps its timer and its report logger.
            if (owner != null || restorePending) return@post
            scheduleRestore { Log.i(TAG, it) }
        }
    }

    private fun resetCap() {
        capped = false
        dropTimes.clear()
    }

    private fun end(log: (String) -> Unit) {
        owner = null
        address = null
        this.log = {}
        unregister()
        resetCap()
        main.removeCallbacks(restoreLater)
        restorePending = false
        scheduleRestore(log)
    }

    private fun scheduleRestore(log: (String) -> Unit) {
        val appContext = app ?: return
        if (restorePending) return
        if (journal(appContext).dropped() == null) {
            closeProxyIfIdle() // nothing to hand back: release the session's proxy now
            return
        }
        main.removeCallbacks(restoreLater)
        restorePending = true
        restoreLog = log
        main.postDelayed(restoreLater, RESTORE_DELAY_MILLIS)
    }

    private fun restore(log: (String) -> Unit) {
        restorePending = false
        restoreLog = {} // drops the ended controller held by its logger
        val appContext = app ?: return
        if (owner != null) return // a new session took the link over meanwhile
        if (journal(appContext).dropped() == null) {
            closeProxyIfIdle()
            return
        }
        withProxy { open ->
            if (owner == null) CarMusicLinkGuard(journal(appContext), kind.what, kind.consequence).restore(ProxyLink(open))?.let(log)
            closeProxyIfIdle()
        }
    }

    private fun dropWith(open: BluetoothProfile?) {
        val appContext = app ?: return
        val phone = address ?: return
        if (owner == null || unavailable || capped) return
        if (kind == CarBluetoothLinkKind.CALLS) { // CarPlay
            val inCall = carCarriesCall(appContext)
            if (inCall && !waitingForCall) log("car Bluetooth calls left on for now: the car itself carries a call")
            waitingForCall = inCall
            if (inCall) {
                main.removeCallbacks(drop)
                main.postDelayed(drop, CALL_RECHECK_MILLIS)
                return
            }
        }
        // A null proxy reads as an unreadable profile, so the report says why nothing was dropped;
        // a proxy that arrives later drops then.
        dropMissedProxy = open == null
        val link = ProxyLink(open)
        val guard = CarMusicLinkGuard(journal(appContext), kind.what, kind.consequence)
        val line = guard.drop(link, phone)
        if (link.missingDisconnect) unavailable = true
        log(if (kind == CarBluetoothLinkKind.MUSIC) "$line; ${callsLink()}" else line) // CarLink: #202
        if (guard.dropped) countDrop()
    }

    /** CarLink: #202 the car's own calls link (hands-free client) to any phone, right after the request; while it is up the iPhone says "Connected". */
    private fun callsLink(): String = "car Bluetooth calls link=" + runCatching {
        when (BluetoothAdapter.getDefaultAdapter()?.getProfileConnectionState(PROFILE_HEADSET_CLIENT)) {
            BluetoothProfile.STATE_CONNECTED -> "connected"
            null -> "no Bluetooth"
            else -> "not connected"
        }
    }.getOrDefault("unreadable")

    /** A car that keeps raising the link would flap Bluetooth next to HFP for a whole drive. */
    private fun countDrop() {
        val now = SystemClock.elapsedRealtime()
        dropTimes.addLast(now)
        while (dropTimes.isNotEmpty() && now - dropTimes.first() > DROP_WINDOW_MILLIS) dropTimes.removeFirst()
        if (dropTimes.size >= MAX_DROPS_PER_WINDOW) {
            capped = true
            unregister()
            log("car Bluetooth ${kind.what} keeps coming back (${dropTimes.size} drops in a minute); " +
                "DiPlay stops dropping it for this session")
        }
    }

    /** CarPlay: the car's own phone app holds the call mode; CarPlay's calls use MODE_IN_COMMUNICATION. */
    private fun carCarriesCall(appContext: Context): Boolean = runCatching {
        appContext.getSystemService(AudioManager::class.java)?.mode == AudioManager.MODE_IN_CALL
    }.getOrDefault(false)

    private fun scheduleDrop() {
        main.removeCallbacks(drop)
        main.postDelayed(drop, DEBOUNCE_MILLIS)
    }

    private fun register(appContext: Context) {
        val stateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
                if (owner != null && CarMusicLinkGuard.linkUp(state, device?.address, address)) scheduleDrop()
            }
        }
        // Exported: the Bluetooth service sends this system broadcast.
        val registered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(stateReceiver, IntentFilter(kind.action), Context.RECEIVER_EXPORTED)
            } else {
                appContext.registerReceiver(stateReceiver, IntentFilter(kind.action))
            }
        }.isSuccess
        if (registered) receiver = stateReceiver
        else log("car Bluetooth ${kind.what}: can't watch the link; it is dropped once per session start only")
    }

    private fun unregister() {
        main.removeCallbacks(drop)
        receiver?.let { registered -> runCatching { app?.unregisterReceiver(registered) } }
        receiver = null
    }

    /**
     * Runs [block] on the main thread once the profile proxy is there, or with null if it can't be had in
     * time. A proxy lost to a Bluetooth service restart is asked for again here.
     */
    private fun withProxy(block: (BluetoothProfile?) -> Unit) {
        proxy?.let { return block(it) }
        val appContext = app ?: return block(null)
        waiting += block
        main.removeCallbacks(proxyTimeout)
        main.postDelayed(proxyTimeout, PROXY_TIMEOUT_MILLIS)
        if (proxyRequested) return
        proxyRequested = true
        val adapter = BluetoothAdapter.getDefaultAdapter()
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, connectedProxy: BluetoothProfile) {
                main.post {
                    main.removeCallbacks(proxyTimeout)
                    val held = proxy
                    if (held != null && held !== connectedProxy) {
                        runCatching { adapter?.closeProfileProxy(kind.profile, connectedProxy) }
                        return@post
                    }
                    proxy = connectedProxy
                    flush(connectedProxy)
                    if (owner != null && dropMissedProxy) scheduleDrop()
                    closeProxyIfIdle()
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                main.post {
                    proxy = null
                    proxyRequested = false
                }
            }
        }
        val asked = adapter != null && try {
            adapter.getProfileProxy(appContext, listener, kind.profile)
        } catch (error: Exception) {
            Log.w(TAG, "car Bluetooth ${kind.what} profile not reachable", error)
            false
        }
        if (!asked) {
            main.removeCallbacks(proxyTimeout)
            proxyRequested = false
            flush(null)
        }
    }

    private fun flush(open: BluetoothProfile?) {
        val blocks = waiting.toList()
        waiting.clear()
        blocks.forEach { it(open) }
    }

    private fun closeProxyIfIdle() {
        if (owner != null || waiting.isNotEmpty()) return
        // A request still on its way stays outstanding: its proxy is closed here when it arrives.
        val open = proxy ?: return
        runCatching { BluetoothAdapter.getDefaultAdapter()?.closeProfileProxy(kind.profile, open) }
        proxy = null
        proxyRequested = false
    }

    private fun journal(appContext: Context): CarMusicLinkJournal {
        val prefs = appContext.getSharedPreferences(kind.prefs, Context.MODE_PRIVATE)
        return object : CarMusicLinkJournal {
            override fun dropped(): String? = prefs.getString(KEY_DROPPED, null)
            override fun write(address: String?): Boolean = prefs.edit().putString(KEY_DROPPED, address).commit()
        }
    }

    /** The hidden A2DP-sink calls, by reflection. */
    private inner class ProxyLink(private val proxy: BluetoothProfile?) : CarMusicLink {
        /** The platform lacks disconnect(); set by [call]. A missing connect() only stops the restore. */
        var missingDisconnect = false
            private set

        private val adapter get() = BluetoothAdapter.getDefaultAdapter()

        override fun connected(): List<String>? {
            val open = proxy ?: return null
            return runCatching { open.connectedDevices.orEmpty().map { it.address } }.getOrNull()
        }

        override fun disconnect(address: String): Boolean? = call("disconnect", address)
        override fun connect(address: String): Boolean? = call("connect", address)

        // With Bluetooth off the bonded list is empty, which would read as "no longer paired".
        override fun bonded(address: String): Boolean? = runCatching {
            adapter?.takeIf { it.isEnabled }?.bondedDevices?.any { it.address.equals(address, ignoreCase = true) }
        }.getOrNull()

        /** CarPlay: Android 9 and 10 hide some of these calls from apps; the exemption covers only this profile's class. */
        private fun hiddenMethod(type: Class<*>, name: String): java.lang.reflect.Method = try {
            type.getMethod(name, BluetoothDevice::class.java)
        } catch (error: NoSuchMethodException) {
            if (Build.VERSION.SDK_INT !in 28..29 || !HiddenApis.exempt("L${type.name.replace('.', '/')};")) throw error
            type.getMethod(name, BluetoothDevice::class.java)
        }

        private fun call(name: String, address: String): Boolean? {
            val open = proxy ?: return false
            return try {
                val device = adapter?.getRemoteDevice(address) ?: return false
                hiddenMethod(open.javaClass, name).invoke(open, device) as? Boolean ?: false
            } catch (error: NoSuchMethodException) {
                if (name == "disconnect") missingDisconnect = true
                Log.w(TAG, "car Bluetooth ${kind.what}: no $name() here", error)
                null
            } catch (error: Exception) {
                // A refused call (permission, Bluetooth service restart) is reported, not retried here.
                Log.w(TAG, "car Bluetooth ${kind.what}: $name() refused", error)
                false
            }
        }
    }
}
