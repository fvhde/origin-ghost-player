package com.originghostplayer.android

/**
 * Tells global (export) OriginOS ROMs apart from Chinese ones. The two treat our mirrored session
 * differently: Chinese OriginPlayer takes the bare MediaSession, global OriginOS only keeps the
 * island up while a media notification backs it (see [NowPlayingNotification]).
 *
 * Global only on positive evidence, so a Chinese ROM can never be misread as global:
 *  - ro.vivo.product.overseas=yes ("no" on Chinese ROMs)
 *  - "_EX_" in the build id (PD2456EF_EX_A_16.1.17.5.W20 global vs PD2419_A_17.2.14.12.W10 China)
 *
 * Override for testing, no root needed: adb shell setprop debug.originghost.global 1 (or 0).
 * Read once per process, so restart the app after changing it.
 */
object RomRegion {

    private const val OVERRIDE_PROP = "debug.originghost.global"

    val isGlobal: Boolean by lazy {
        when (prop(OVERRIDE_PROP)) {
            "1" -> return@lazy true
            "0" -> return@lazy false
        }
        prop("ro.vivo.product.overseas").equals("yes", ignoreCase = true) ||
            "_EX_" in prop("ro.build.display.id") ||
            "_EX_" in prop("ro.build.version.bbk")
    }

    /** Through the getprop binary rather than the hidden SystemProperties API. */
    private fun prop(name: String): String = runCatching {
        val process = Runtime.getRuntime().exec(arrayOf("getprop", name))
        process.inputStream.bufferedReader().use { it.readText() }.trim()
            .also { process.waitFor() }
    }.getOrDefault("")
}
