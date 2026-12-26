package com.akinachan.ecard.mipaykit.runtime

import android.content.ComponentName
import android.content.Intent
import com.akinachan.ecard.mipaykit.ui.MiPayKitLaunchTestActivity
import com.akinachan.mipayhce.kit.MiPayHCEKitConstants
import com.akinachan.mipayhce.kit.MiPayHCEKitHost
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** Handles immediate and delayed privileged Activity launches via MiPayHCEKitHost. */
internal class MiPayKitLaunchScheduler {
    private val lock = Any()
    private val scheduler = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "MiPayKitLaunchScheduler").apply { isDaemon = true }
    }
    private var scheduledFuture: ScheduledFuture<*>? = null

    fun executeLaunchActivity(
        host: MiPayHCEKitHost?,
        targetPackage: String,
        targetClass: String,
        cardId: String?,
        source: String
    ): Int {
        if (host == null) return MiPayHCEKitConstants.RESULT_ERR_NOT_CONNECTED
        val intent = Intent().apply {
            component = ComponentName(targetPackage, targetClass)
            putExtra(MiPayKitLaunchTestActivity.EXTRA_LAUNCH_SOURCE, source)
            if (!cardId.isNullOrBlank()) {
                putExtra(MiPayKitLaunchTestActivity.EXTRA_CARD_ID, cardId)
            }
            putExtra(MiPayKitLaunchTestActivity.EXTRA_LAUNCH_TIMESTAMP, System.currentTimeMillis())
        }
        return host.startActivity(intent)
    }

    fun scheduleDelayedLaunch(
        delaySeconds: Int,
        onTick: (remainingSec: Int) -> Unit,
        onFire: () -> Unit
    ) {
        cancel()
        val remaining = AtomicLong(delaySeconds.toLong())
        val future = scheduler.scheduleAtFixedRate({
            val left = remaining.decrementAndGet()
            if (left > 0L) {
                onTick(left.toInt())
            } else {
                synchronized(lock) {
                    scheduledFuture?.cancel(false)
                    scheduledFuture = null
                }
                onFire()
            }
        }, 1L, 1L, TimeUnit.SECONDS)
        synchronized(lock) {
            scheduledFuture = future
        }
    }

    fun cancel(): Boolean = synchronized(lock) {
        val hadTask = scheduledFuture != null
        scheduledFuture?.cancel(false)
        scheduledFuture = null
        hadTask
    }
}
