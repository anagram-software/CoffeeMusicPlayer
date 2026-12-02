package xyz.udesh.coffeemusic.data.usage

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.os.Process
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bytes sent and received, by network. */
data class Traffic(val mobile: Long = 0, val wifi: Long = 0) {
    operator fun plus(other: Traffic) = Traffic(mobile + other.mobile, wifi + other.wifi)
    /** Never below zero: the system's totals only grow, but don't let a reset history make usage negative. */
    operator fun minus(other: Traffic) = Traffic((mobile - other.mobile).coerceAtLeast(0), (wifi - other.wifi).coerceAtLeast(0))
}

/** The app's data usage since [since] (ms). */
data class DataUsageSummary(val since: Long, val traffic: Traffic)

/**
 * Where counting stands. The system's per-app history ([NetworkStatsManager]) comes in buckets (about 2 hours) and
 * a query only returns buckets that start inside it, so usage is measured over a fixed window starting a day before
 * the reset: the window's [totals][usage] minus its [baseline] (the window's totals at the reset) plus [carried]
 * (counted before the window was last moved). The system keeps that history for a limited time (about 90 days), so the
 * window is moved forward once it's [MAX_WINDOW_MS] old ([reanchor]), carrying what was counted so far.
 */
data class UsageAnchor(val since: Long, val windowStart: Long, val baseline: Traffic, val carried: Traffic) {
    fun usage(totals: Traffic) = carried + (totals - baseline)

    fun needsReanchor(now: Long) = now - windowStart > MAX_WINDOW_MS

    /** The same count over a new window starting at [newWindowStart], whose totals so far are [newTotals]. */
    fun reanchor(currentTotals: Traffic, newWindowStart: Long, newTotals: Traffic) =
            UsageAnchor(since, newWindowStart, baseline = newTotals, carried = usage(currentTotals))

    companion object {
        /** How far before the reset a window starts: more than a bucket, so the bucket in progress is included. */
        const val WINDOW_LEAD_MS = 24L * 60 * 60 * 1000
        const val MAX_WINDOW_MS = 30L * 24 * 60 * 60 * 1000

        fun reset(now: Long, totals: (windowStart: Long) -> Traffic): UsageAnchor {
            val windowStart = now - WINDOW_LEAD_MS
            return UsageAnchor(now, windowStart, baseline = totals(windowStart), carried = Traffic())
        }
    }
}

/**
 * The app's own mobile and Wi-Fi data usage (everything: streaming, downloads, artwork, online services), from the
 * system's network statistics, which an app may read for its own UID without a permission. The user can reset it.
 * Android records these figures periodically, so the latest use can take a while to show.
 */
class DataUsage(private val context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val stats by lazy { context.getSystemService(NetworkStatsManager::class.java) }

    suspend fun load(): DataUsageSummary = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var anchor = savedAnchor() ?: firstAnchor().also(::save)
        var totals = totals(anchor.windowStart)
        if (anchor.needsReanchor(now)) {
            val windowStart = now - UsageAnchor.WINDOW_LEAD_MS
            val newTotals = totals(windowStart)
            anchor = anchor.reanchor(totals, windowStart, newTotals).also(::save)
            totals = newTotals
        }
        DataUsageSummary(anchor.since, anchor.usage(totals))
    }

    suspend fun reset() = withContext(Dispatchers.IO) {
        save(UsageAnchor.reset(System.currentTimeMillis(), ::totals))
    }

    /** Counting starts at install (every install is fresh), so the history covers the app's whole life. */
    private fun firstAnchor(): UsageAnchor {
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        return UsageAnchor(installed, installed, Traffic(), Traffic())
    }

    private fun totals(start: Long) = Traffic(
            mobile = query(ConnectivityManager.TYPE_MOBILE, start),
            wifi = query(ConnectivityManager.TYPE_WIFI, start))

    /** Bytes in and out on [networkType] in buckets from [start] on (the end is in the future, to include the bucket in progress). */
    @Suppress("DEPRECATION") // The TYPE_* constants are what NetworkStatsManager takes.
    private fun query(networkType: Int, start: Long): Long = runCatching {
        val end = System.currentTimeMillis() + UsageAnchor.WINDOW_LEAD_MS
        stats.queryDetailsForUid(networkType, null, start, end, Process.myUid()).use { result ->
            val bucket = NetworkStats.Bucket()
            var bytes = 0L
            while (result.hasNextBucket()) {
                result.getNextBucket(bucket)
                bytes += bucket.rxBytes + bucket.txBytes
            }
            bytes
        }
    }.getOrDefault(0L) // Below Android 10, mobile stats may need the SIM's subscriber ID, which the app can't read.

    private fun savedAnchor(): UsageAnchor? {
        if (!prefs.contains(KEY_SINCE)) return null
        return UsageAnchor(
                since = prefs.getLong(KEY_SINCE, 0),
                windowStart = prefs.getLong(KEY_WINDOW_START, 0),
                baseline = Traffic(prefs.getLong(KEY_BASELINE_MOBILE, 0), prefs.getLong(KEY_BASELINE_WIFI, 0)),
                carried = Traffic(prefs.getLong(KEY_CARRIED_MOBILE, 0), prefs.getLong(KEY_CARRIED_WIFI, 0)))
    }

    private fun save(anchor: UsageAnchor) = prefs.edit {
        putLong(KEY_SINCE, anchor.since)
        putLong(KEY_WINDOW_START, anchor.windowStart)
        putLong(KEY_BASELINE_MOBILE, anchor.baseline.mobile)
        putLong(KEY_BASELINE_WIFI, anchor.baseline.wifi)
        putLong(KEY_CARRIED_MOBILE, anchor.carried.mobile)
        putLong(KEY_CARRIED_WIFI, anchor.carried.wifi)
    }

    private companion object {
        /** Excluded from backup: the figures belong to this install's history. */
        const val PREFS = "data_usage"
        const val KEY_SINCE = "since"
        const val KEY_WINDOW_START = "window_start"
        const val KEY_BASELINE_MOBILE = "baseline_mobile"
        const val KEY_BASELINE_WIFI = "baseline_wifi"
        const val KEY_CARRIED_MOBILE = "carried_mobile"
        const val KEY_CARRIED_WIFI = "carried_wifi"
    }
}
