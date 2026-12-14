package xyz.udesh.coffeemusic.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.MediaRouter2
import android.os.Build
import android.provider.Settings
import android.util.Log

/**
 * Opens the system's audio output switcher for this app (speaker, headphones, Bluetooth, cast
 * devices), as androidx.mediarouter's `SystemOutputSwitcherDialogController` does: `MediaRouter2`
 * on API 34+, the System UI media output dialog on 31–33, the Settings media output panel on 30,
 * and Bluetooth settings below (or when none of those is there).
 */
object AudioOutput {
    private const val TAG = "AudioOutput"

    fun showSwitcher(context: Context) {
        val shown = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                MediaRouter2.getInstance(context).showSystemOutputSwitcher()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val intent = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                        .setPackage("com.android.systemui")
                        .putExtra("package_name", context.packageName)
                // A broadcast can't report whether System UI handled it (and package visibility hides
                // System UI from queries), so this counts as shown, as in androidx.
                runCatching { context.sendBroadcast(intent) }.isSuccess
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.R ->
                start(context, Intent("com.android.settings.panel.action.MEDIA_OUTPUT")
                        .putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName))
            else -> false
        }
        if (!shown) start(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "Couldn't open ${intent.action}", e)
        false
    }
}
