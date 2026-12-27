package com.shilapi.xcertplay.network

import java.lang.reflect.Method

/**
 * CarPlay: DiPlay's hidden-API exemption (from [PlatformTetheringStart]), shared with the Bluetooth link drop.
 * The platform keeps only the last list it was given, so earlier prefixes are given again.
 */
internal object HiddenApis {
    private val exempted = linkedSetOf<String>()

    /** Meta-reflection reaches VMRuntime.setHiddenApiExemptions on Android 9 and 10 only; false elsewhere. */
    @Synchronized
    fun exempt(vararg prefixes: String): Boolean = runCatching {
        val all = exempted + prefixes
        val forName = Class::class.java.getDeclaredMethod("forName", String::class.java)
        val getDeclaredMethod = Class::class.java.getDeclaredMethod(
            "getDeclaredMethod", String::class.java, arrayOf<Class<*>>()::class.java)
        val vmRuntime = forName.invoke(null, "dalvik.system.VMRuntime") as Class<*>
        val getRuntime = getDeclaredMethod.invoke(vmRuntime, "getRuntime", null) as Method
        val setExemptions = getDeclaredMethod.invoke(
            vmRuntime, "setHiddenApiExemptions", arrayOf<Class<*>>(Array<String>::class.java)) as Method
        setExemptions.invoke(getRuntime.invoke(null), all.toTypedArray())
        exempted += prefixes
        true
    }.getOrDefault(false)
}
