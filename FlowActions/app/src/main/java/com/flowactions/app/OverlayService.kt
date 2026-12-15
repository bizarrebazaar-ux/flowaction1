package com.flowactions.app

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.net.Uri
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.GridView
import androidx.core.app.NotificationCompat


/**
 * Overlay persistente: maniglione sul bordo + drawer ad azione rapida.
 * Progettato per schermi grandi (Tab S11): il drawer è un pannello verticale
 * ancorato al bordo, con griglia 3 colonne e supporto touch + mouse/S-Pen.
 */
class OverlayService : Service() {

    companion object {
        const val CHANNEL_ID = "flow_overlay"
        var running = false
            private set
    }

    private lateinit var wm: WindowManager
    private var handleView: EdgeHandleView? = null
    private var drawerView: DrawerView? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(1, buildNotification())
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        showHandle()
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "refresh") refreshOverlay()
        return START_STICKY
    }

    override fun onDestroy() {
        hideDrawer()
        handleView?.let { runCatching { wm.removeView(it) } }
        running = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------- Notifica foreground ----------
    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    private fun dm() = resources.displayMetrics

    // ---------- Maniglione edge ----------
    private fun showHandle() {
        removeHandleInternal()
        val cfg = Store.getEdgeConfig(this)
        val edges = when (cfg.edge) {
            "left" -> listOf(Gravity.START)
            "both" -> listOf(Gravity.START, Gravity.END)
            else -> listOf(Gravity.END)
        }
        val sizePx = (cfg.handleSizeDp * resources.displayMetrics.density).toInt()
        for (g in edges) {
            val v = EdgeHandleView(this, cfg) { openDrawer(g) }
            val lp = WindowManager.LayoutParams(
                sizePx, sizePx * 2,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                // posizione verticale regolabile: 0 = centro, -/+ sposta su/giù
                gravity = Gravity.TOP or g
                y = ((dm().heightPixels - sizePx * 2) * cfg.handlePosition).toInt().coerceAtLeast(0)
                windowAnimations = android.R.style.Animation_Translucent
            }
            v.setOnTouchListener(DragToOpen(lp, g, onTrigger = { openDrawer(g) }))
            wm.addView(v, lp)
            if (handleView == null) handleView = v
        }
    }

    private fun removeHandleInternal() {
        handleView?.let { runCatching { wm.removeView(it) } }
        handleView = null
    }

    fun refreshOverlay() {
        removeHandleInternal()
        hideDrawer()
        showHandle()
    }

    // ---------- Drawer ----------
    private fun openDrawer(edgeGravity: Int) {
        if (drawerView != null) return
        val cfg = Store.getEdgeConfig(this)
        val actions = Store.getActions(this)
        val dv = DrawerView(this, cfg, actions, edgeGravity, onClose = { hideDrawer() })
        val dm = resources.displayMetrics
        val width = (dm.widthPixels * 0.42f).coerceAtMost(560f * dm.density)
        val height = (dm.heightPixels * cfg.drawerHeightPercent / 100f).toInt()
        val lp = WindowManager.LayoutParams(
            width.toInt(), height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER_VERTICAL or edgeGravity
            windowAnimations = android.R.style.Animation_InputMethod
            if (edgeGravity and Gravity.END != 0) x = 0 else x = 0
        }
        dv.onOutsideClose = { /* handled by scrim below */ }
        wm.addView(dv, lp)
        drawerView = dv
    }

    private fun hideDrawer() {
        drawerView?.let { runCatching { wm.removeView(it) } }
        drawerView = null
    }

    // ---------- Esecuzione azioni ----------
    fun runAction(action: FlowAction) {
        val acc = FlowAccessibilityService.instance
        val handledByAcc = action.packageName == null && action.url == null &&
            acc?.perform(action) == true
        if (handledByAcc) { hideDrawer(); return }
        when (action.type) {
            ActionType.LAUNCH_APP -> action.packageName?.let { pkg ->
                packageManager.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(this)
                }
            }
            ActionType.OPEN_URL -> action.url?.let {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            ActionType.SPLIT_SCREEN -> {
                // apertura app recenti in split via intent standard
                startActivity(Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            else -> acc?.perform(action)
        }
        hideDrawer()
    }

    /** Ritorna true se l'app ha il permesso overlay */
    fun canDraw(): Boolean = Settings.canDrawOverlays(this)
}

// ---------- Vista maniglione ----------
private class EdgeHandleView(ctx: Context, cfg: EdgeConfig, private val onTap: () -> Unit) : View(ctx) {
    init {
        setBackgroundColor(Color.argb(90, 120, 120, 255))
        alpha = 0.85f
    }
}

/**
 * Touch listener che apre il drawer su swipe verso l'interno o su tap.
 */
private class DragToOpen(
    private val lp: WindowManager.LayoutParams,
    private val edgeGravity: Int,
    private val onTrigger: () -> Unit
) : View.OnTouchListener {
    private var startX = 0f
    private var moved = false

    override fun onTouch(v: View, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { startX = e.rawX; moved = false; return true }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - startX
                val inward = if (edgeGravity and Gravity.END != 0) dx < -60f else dx > 60f
                if (inward && !moved) { moved = true; onTrigger() }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved && Math.abs(e.rawX - startX) < 20f) onTrigger()
                return true
            }
        }
        return false
    }
}

// ---------- Drawer (griglia azioni) ----------
private class DrawerView(
    ctx: Context,
    cfg: EdgeConfig,
    actions: List<FlowAction>,
    edgeGravity: Int,
    onClose: () -> Unit
) : GridView(ctx) {

    var onOutsideClose: (() -> Unit)? = null

    init {
        numColumns = 3
        stretchMode = STRETCH_COLUMN_WIDTH
        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()
        setPadding(pad, pad, pad, pad)
        val alphaVal = (cfg.drawerOpacity / 100f * 255).toInt()
        setBackgroundColor(Color.argb(alphaVal, 24, 24, 32))
        adapter = object : ArrayAdapter<FlowAction>(
            ctx, android.R.layout.simple_list_item_1, actions
        ) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val item = convertView ?: android.view.LayoutInflater.from(context)
                    .inflate(R.layout.item_action, parent, false)
                val a = getItem(position)!!
                item.findViewById<android.widget.TextView>(R.id.actionLabel).text = a.title
                val icon = item.findViewById<android.widget.ImageView>(R.id.actionIcon)
                icon.setImageResource(iconFor(a))
                item.setOnClickListener {
                    (context as? OverlayService)?.runAction(a) ?: run {
                        // fallback: avvia activity
                        context.startActivity(
                            Intent(context, MainActivity::class.java)
                                .putExtra("run_action_id", a.id)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                item.setOnLongClickListener { true }
                return item
            }
        }
        // chiusura con tap esterno simulata: back pulsante
        isFocusableInTouchMode = true
        setOnKeyListener { _, keyCode, ev ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && ev.action == android.view.KeyEvent.ACTION_UP) {
                onClose(); true
            } else false
        }
    }

    private fun iconFor(a: FlowAction): Int = when (a.type) {
        ActionType.BACK -> android.R.drawable.ic_media_previous
        ActionType.HOME -> android.R.drawable.ic_menu_myplaces
        ActionType.RECENTS -> android.R.drawable.ic_menu_recent_history
        ActionType.NOTIFICATIONS -> android.R.drawable.ic_popup_reminder
        ActionType.QUICK_SETTINGS -> android.R.drawable.ic_menu_preferences
        ActionType.SCREENSHOT -> android.R.drawable.ic_menu_camera
        ActionType.LOCK_SCREEN -> android.R.drawable.ic_lock_lock
        ActionType.SCROLL_UP -> android.R.drawable.arrow_up_float
        ActionType.SCROLL_DOWN -> android.R.drawable.arrow_down_float
        ActionType.LAUNCH_APP -> android.R.drawable.sym_def_app_icon
        ActionType.OPEN_URL -> android.R.drawable.ic_menu_gallery
        else -> android.R.drawable.ic_menu_send
    }
}
