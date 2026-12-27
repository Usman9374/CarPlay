package com.carlink.core.entry

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.carlink.core.R
import com.carlink.core.connection.CarLinkCore
import com.carlink.core.connection.CarLinkHost
import com.carlink.core.connection.Connection
import com.carlink.core.detect.HeadUnitDetector
import com.carlink.core.diagnostics.EventLog
import com.carlink.core.settings.CarLinkPreferences

/** When a wake signal counts as the car starting. Pure, for tests; times are milliseconds since boot, sleep included. */
internal class CarStartPolicy {
    private var lastStartAt = Long.MIN_VALUE
    private var screenOffAt = Long.MIN_VALUE

    /** One ignition sends several signals (quick boot, screen on, a restarted listener): only the first of a burst counts. */
    fun starts(now: Long): Boolean {
        if (lastStartAt != Long.MIN_VALUE && now - lastStartAt in 0 until BURST_MILLIS) return false
        lastStartAt = now
        return true
    }

    fun screenOff(now: Long) { screenOffAt = now }

    /** The screen came on after being off long enough for a stopped car, not a driver blanking it for a moment. */
    fun screenOnIsStart(now: Long): Boolean {
        val off = screenOffAt
        screenOffAt = Long.MIN_VALUE
        return off != Long.MIN_VALUE && now - off >= SCREEN_OFF_MILLIS
    }

    companion object {
        const val BURST_MILLIS = 30_000L
        const val SCREEN_OFF_MILLIS = 60_000L
    }
}

/**
 * "Start when the car turns on": what happens at a wake, whichever way it was noticed.
 *
 * A stereo that sleeps at ignition off announces the wake with its own broadcast. Those are implicit, and Android 8
 * and newer hand an implicit broadcast to no manifest receiver of an app targeting 26 or higher (BOOT_COMPLETED is
 * an exception), so on Autochips units [CarStartService] listens at runtime.
 */
object CarStart {
    private val policy = CarStartPolicy()

    /** A boot or wake [signal]: open Home and connect the last phone, unless the driver switched that off. */
    fun onWake(context: Context, signal: String?) {
        val app = context.applicationContext
        val on = CarLinkPreferences(app).startOnBoot
        // A wake can arrive while a picture is on screen (a stereo that only dimmed): Home must not cover it.
        val running = on && runCatching { Connection.get(app).state.value.isActive }.getOrDefault(false)
        val first = policy.starts(SystemClock.elapsedRealtime())
        // #23: a report must show whether this stereo sends any wake broadcast at all.
        EventLog.add("CarLink", "wake broadcast $signal; start with the car " + when {
            !on -> "off"
            running -> "on: a session is running, Home stays behind"
            !first -> "on: already started for this ignition"
            else -> "on: opening Home"
        })
        if (on && !running && first) {
            CarLinkCore.config.host.openHome(app, CarLinkHost.OpenReason.BOOT)
            // The session that ended at ignition off looks recent (uptime stops in sleep) and would hold the
            // automatic start back for a minute; this also waits for Bluetooth to come back.
            Connection.onCarStarted(app)
        }
        // A phone left on the cable across ignition can be listed only seconds after the wake.
        UsbWatcher.get(app).start()
        sync(app)
    }

    /** Whether the listener should run: the driver wants it, and this stereo's wake reaches no manifest receiver. */
    fun listens(context: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        HeadUnitDetector.isAutochips && CarLinkPreferences(context).startOnBoot

    /** Starts or stops the listener to match the setting. Call it at app start, a boot, and a change of the setting. */
    fun sync(context: Context) {
        val app = context.applicationContext
        val intent = Intent(app, CarStartService::class.java)
        if (listens(app)) {
            // Android 12+ refuses this from the background; the next time CarLink is opened starts it.
            runCatching { ContextCompat.startForegroundService(app, intent) }
                .onFailure { EventLog.add("CarLink", "car start listener could not start: ${it.javaClass.simpleName}") }
        } else runCatching { app.stopService(intent) }
    }

    internal fun screenOff() = policy.screenOff(SystemClock.elapsedRealtime())
    internal fun screenOn(context: Context) {
        if (policy.screenOnIsStart(SystemClock.elapsedRealtime())) onWake(context, "screen on after a long off")
    }
}

/** Keeps [CarStart]'s runtime receiver alive while no phone is connected. No timers, wake locks or polling. */
class CarStartService : Service() {
    private var receiver: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!foreground()) return stopSelf()
        listen()
    }

    /** Again at every start command: each startForegroundService asks for it anew. False when Android refuses. */
    private fun foreground(): Boolean = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0)
        }.onFailure {
            EventLog.add("CarLink", "car start listener refused by Android: ${it.javaClass.simpleName}")
        }.isSuccess

    private fun listen() {
        val listener = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> { asleep(true); CarStart.screenOff() }
                    Intent.ACTION_SCREEN_ON -> { asleep(false); CarStart.screenOn(context) }
                    else -> { asleep(false); CarStart.onWake(context, intent.action) }
                }
            }
        }
        val filter = IntentFilter().apply {
            // BOOT_COMPLETED reaches SystemEventReceiver anyway.
            (SystemEventReceiver.BOOT_ACTIONS - Intent.ACTION_BOOT_COMPLETED).forEach(::addAction)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        // Exported: the stereo's own services send these. A spoofed one only causes what opening the app causes.
        ContextCompat.registerReceiver(this, listener, filter, ContextCompat.RECEIVER_EXPORTED)
        receiver = listener
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!foreground() || !CarStart.listens(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Android restarted the listener (no intent) after the stereo closed the app in its sleep: the wake
        // broadcast went by unheard. Closed for another reason, the screen had not gone off first.
        if (intent == null && prefs().getBoolean(KEY_ASLEEP, false) &&
            getSystemService(PowerManager::class.java)?.isInteractive == true) {
            asleep(false)
            CarStart.onWake(this, "listener restarted after sleep")
        }
        return START_STICKY
    }

    override fun onDestroy() {
        receiver?.let { runCatching { unregisterReceiver(it) } }
        receiver = null
        super.onDestroy()
    }

    /** commit(): the stereo may close the app right after the screen goes off. */
    private fun asleep(on: Boolean) { prefs().edit().putBoolean(KEY_ASLEEP, on).commit() }
    private fun prefs() = getSharedPreferences("carlink_car_start", Context.MODE_PRIVATE)

    private fun notification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.carlink_car_start_channel), NotificationManager.IMPORTANCE_MIN)
                    .apply { setShowBadge(false) })
        }
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(getString(R.string.carlink_car_start_title))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true).setShowWhen(false)
            .setContentIntent(open)
            .build()
    }

    private companion object {
        const val CHANNEL = "carlink_car_start"
        const val NOTIFICATION_ID = 7010
        const val KEY_ASLEEP = "asleep"
    }
}
