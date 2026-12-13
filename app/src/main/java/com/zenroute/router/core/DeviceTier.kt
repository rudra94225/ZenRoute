package com.zenroute.router.core

import android.app.ActivityManager
import android.content.Context
import android.os.Build

enum class GraphicsTier {
    ULTRA,      // Android 13+ & >= 6GB RAM: AGSL specular sheen + subtle glow
    BALANCED,   // Android 12+ & >= 4GB RAM: crisp specular gradients + full springs
    LITE        // Low-RAM or older API: zero shader overhead, pure matte AMOLED + springs
}

object DeviceTier {
    @Volatile
    private var cached: GraphicsTier? = null

    fun resolve(context: Context): GraphicsTier {
        cached?.let { return it }
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024L * 1024L * 1024L)
        val isLowRam = am?.isLowRamDevice == true

        val tier = when {
            isLowRam || totalRamGb < 4L -> GraphicsTier.LITE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && totalRamGb >= 6L -> GraphicsTier.ULTRA
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> GraphicsTier.BALANCED
            else -> GraphicsTier.LITE
        }
        cached = tier
        return tier
    }
}
