package com.flowactions.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

/**
 * Servizio di accessibilità: esegue le azioni globali (Back/Home/Recenti/notifiche…),
 * swipe/scroll sintetici e cattura gli appunti per la cronologia locale.
 * Nessun dato viene inviato fuori dal dispositivo.
 */
class FlowAccessibilityService : AccessibilityService() {

    companion object {
        var instance: FlowAccessibilityService? = null
            private set
        private val lastClipboard = StringBuilder()

        fun isRunning() = instance != null
    }

    private val ui = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        readClipboard(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Cattura appunti con leggero ritardo (stabilità su alcuni OEM)
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            ui.postDelayed({ readClipboard(false) }, 350)
        }
    }

    private fun readClipboard(initial: Boolean) {
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val text = clip.getItemAt(0).coerceToText(this)?.toString() ?: return
                if (!initial && text.isNotEmpty() && text != lastClipboard.toString()) {
                    Store.pushClipboard(applicationContext, text)
                }
                lastClipboard.replace(0, lastClipboard.length, text)
            }
        } catch (_: Exception) {
        }
    }

    /** Esegue un'azione Flow. Ritorna true se gestita qui. */
    fun perform(action: FlowAction): Boolean {
        when (action.type) {
            ActionType.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            ActionType.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            ActionType.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            ActionType.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            ActionType.QUICK_SETTINGS -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            ActionType.POWER_DIALOG -> performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
            ActionType.LOCK_SCREEN -> performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            ActionType.SCREENSHOT -> performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
            ActionType.SCROLL_UP -> syntheticScroll(up = true)
            ActionType.SCROLL_DOWN -> syntheticScroll(up = false)
            ActionType.SWIPE_LEFT -> syntheticSwipe(leftToRight = false)
            ActionType.SWIPE_RIGHT -> syntheticSwipe(leftToRight = true)
            ActionType.TOGGLE_ROTATION -> toggleAutoRotate()
            ActionType.LAUNCH_APP, ActionType.OPEN_URL, ActionType.SPLIT_SCREEN ->
                return false // gestite dal chiamante (intent)
        }
        return true
    }

    private fun metrics(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    private fun syntheticScroll(up: Boolean) {
        val (w, h) = metrics()
        val cx = w / 2f
        val path = Path()
        if (up) {
            path.moveTo(cx, h * 0.65f); path.lineTo(cx, h * 0.30f)
        } else {
            path.moveTo(cx, h * 0.30f); path.lineTo(cx, h * 0.65f)
        }
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 280)).build(), null, null)
    }

    private fun syntheticSwipe(leftToRight: Boolean) {
        val (w, h) = metrics()
        val cy = h / 2f
        val path = Path()
        if (leftToRight) {
            path.moveTo(w * 0.15f, cy); path.lineTo(w * 0.85f, cy)
        } else {
            path.moveTo(w * 0.85f, cy); path.lineTo(w * 0.15f, cy)
        }
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 240)).build(), null, null)
    }

    @Suppress("DEPRECATION")
    private fun toggleAutoRotate() {
        try {
            val pm = contentResolver
            val cur = android.provider.Settings.System.getInt(pm, android.provider.Settings.System.ACCELEROMETER_ROTATION, 0)
            android.provider.Settings.System.putInt(pm, android.provider.Settings.System.ACCELEROMETER_ROTATION, if (cur == 0) 1 else 0)
        } catch (_: SecurityException) {
            // richieder WRITE_SETTINGS: opzionale
        }
    }

    /** Esegue un tracciato normalizzato (0..1) registrato come gesto personalizzato */
    fun replayPath(points: List<Pair<Float, Float>>) {
        if (points.size < 2) return
        val (w, h) = metrics()
        val path = Path()
        path.moveTo(points.first().first * w, points.first().second * h)
        points.drop(1).forEach { path.lineTo(it.first * w, it.second * h) }
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 350)).build(), null, null)
    }

    override fun onInterrupt() {}
    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }
}
