package com.salman.herbalencyclopedia.data.ai.local

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * Single source of truth for whether the downloadable local model feature
 * may be offered on this device. Reported totalMem is lower than the marketing
 * RAM size (a 3 GB phone reports roughly 2.7-2.9 GB), hence the 2600 MB floor.
 */
object LocalLlmGate {

    const val MIN_RAM_MB = 2600L

    @Volatile
    private var cachedRamMb = -1L

    @Volatile
    private var cachedLowRamFlag: Boolean? = null

    fun totalRamMb(context: Context): Long {
        val cached = cachedRamMb
        if (cached >= 0L) return cached
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val value = try {
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            info.totalMem / (1024L * 1024L)
        } catch (e: Exception) {
            0L
        }
        cachedRamMb = value
        return value
    }

    private fun lowRamFlag(context: Context): Boolean {
        cachedLowRamFlag?.let { return it }
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val value = try {
            am?.isLowRamDevice == true
        } catch (e: Exception) {
            false
        }
        cachedLowRamFlag = value
        return value
    }

    /** True when the device is too weak for any downloadable model. */
    fun isWeakDevice(context: Context): Boolean =
        lowRamFlag(context) || totalRamMb(context) < MIN_RAM_MB

    fun isSupportedAbi(): Boolean = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    /** Whether the downloadable local model option should be visible and usable at all. */
    fun isAvailable(context: Context, ecoMode: Boolean): Boolean =
        !ecoMode && !isWeakDevice(context) && isSupportedAbi()
}
