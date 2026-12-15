package com.flowactions.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

/**
 * UI principale (View classiche, senza Compose per compatibilità massima).
 * Layout adattivo: su tablet (Tab S11) usa due colonne; su telefono una.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createChannel()
        root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        setContentView(root)
        rebuild()
    }

    override fun onResume() {
        super.onResume()
        rebuild()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(OverlayService.CHANNEL_ID, "FlowActions", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun rebuild() {
        root.removeAllViews()
        val wide = resources.configuration.screenWidthDp >= 600 // tablet come Tab S11

        val left = column()
        left.addView(sectionStatus())
        left.addView(sectionActions())

        val right = column()
        right.addView(sectionEdge())
        right.addView(sectionClipboard())
        right.addView(sectionServices())

        if (wide) {
            root.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            root.addView(right, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        } else {
            val scroll = ScrollView(this)
            left.orientation = LinearLayout.VERTICAL
            left.addView(right)
            scroll.addView(left)
            root.addView(scroll, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

    private fun column(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
    }

    private fun title(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        setPadding(0, dp(16), 0, dp(8))
        setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    // ---------- Stato servizi ----------
    private fun sectionStatus(): LinearLayout {
        val accOn = FlowAccessibilityService.isRunning() || isAccessibilityEnabled()
        val overlayOn = Settings.canDrawOverlays(this)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title(getString(R.string.section_status)))
            addView(statusRow(getString(R.string.status_accessibility), accOn) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
            addView(statusRow(getString(R.string.status_overlay_perm), overlayOn) {
                if (!overlayOn) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
            })
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, FlowAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return enabled.contains(expected)
    }

    private fun statusRow(label: String, ok: Boolean, onClick: () -> Unit): Button =
        Button(this).apply {
            text = "$label: ${if (ok) getString(R.string.status_enabled) else getString(R.string.status_disabled)}"
            setBackgroundColor(if (ok) 0x224CAF50.toInt() else 0x22FF5555.toInt())
            setOnClickListener { onClick() }
        }

    // ---------- Azioni rapide ----------
    private fun sectionActions(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(title(getString(R.string.add_quick_action)))
        val actions = Store.getActions(this@MainActivity)
        actions.forEach { a ->
            addView(Button(context).apply {
                text = Store.displayTitle(this@MainActivity, a) + when (a.type) {
                    ActionType.LAUNCH_APP -> " 📱"
                    ActionType.OPEN_URL -> " 🌐"
                    else -> ""
                }
                setOnClickListener { runNow(a) }
                setOnLongClickListener { removeAction(a); true }
            })
        }
        addView(Button(context).apply {
            text = getString(R.string.btn_add_app)
            setOnClickListener { pickApp() }
        })
        addView(Button(context).apply {
            text = getString(R.string.btn_add_site)
            setOnClickListener { addUrl() }
        })
        addView(Button(context).apply {
            text = getString(R.string.btn_add_system)
            setOnClickListener { pickSystemAction() }
        })
    }

    private fun runNow(a: FlowAction) {
        val acc = FlowAccessibilityService.instance
        if (a.packageName != null || a.url != null || acc?.perform(a) != true) {
            startService(Intent(this, OverlayService::class.java))
            // riusa la logica del service via broadcast semplice: lancio intent diretti
            when (a.type) {
                ActionType.LAUNCH_APP -> a.packageName?.let {
                    packageManager.getLaunchIntentForPackage(it)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { i -> startActivity(i) }
                }
                ActionType.OPEN_URL -> a.url?.let {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                else -> Toast.makeText(this, getString(R.string.toast_need_accessibility), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun removeAction(a: FlowAction) {
        val list = Store.getActions(this).apply { removeAll { it.id == a.id } }
        Store.putActions(this, list)
        rebuild()
    }

    private fun pickApp() {
        val pm = packageManager
        val apps = pm.getInstalledApplications(0)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase() }
        val names = apps.map { pm.getApplicationLabel(it).toString() }.toTypedArray()
        AlertDialog.Builder(this).setTitle(getString(R.string.dialog_choose_app)).setItems(names) { _, i ->
            val list = Store.getActions(this)
            list.add(FlowAction("app_" + System.currentTimeMillis(), names[i], ActionType.LAUNCH_APP, packageName = apps[i].packageName))
            Store.putActions(this, list)
            rebuild()
        }.show()
    }

    private fun addUrl() {
        val input = EditText(this).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI; hint = getString(R.string.hint_url) }
        AlertDialog.Builder(this).setTitle(getString(R.string.dialog_new_site)).setView(input).setPositiveButton(getString(R.string.btn_ok)) { _, _ ->
            val url = input.text.toString().ifBlank { return@setPositiveButton }
            val list = Store.getActions(this)
            list.add(FlowAction("url_" + System.currentTimeMillis(), url.take(20), ActionType.OPEN_URL, url = url))
            Store.putActions(this, list)
            rebuild()
        }.show()
    }

    private fun pickSystemAction() {
        val opts = listOf(
            actionLabel(this, ActionType.BACK) to ActionType.BACK,
            actionLabel(this, ActionType.HOME) to ActionType.HOME,
            actionLabel(this, ActionType.RECENTS) to ActionType.RECENTS,
            actionLabel(this, ActionType.NOTIFICATIONS) to ActionType.NOTIFICATIONS,
            actionLabel(this, ActionType.QUICK_SETTINGS) to ActionType.QUICK_SETTINGS,
            actionLabel(this, ActionType.SCREENSHOT) to ActionType.SCREENSHOT,
            actionLabel(this, ActionType.LOCK_SCREEN) to ActionType.LOCK_SCREEN,
            actionLabel(this, ActionType.SCROLL_UP) to ActionType.SCROLL_UP,
            actionLabel(this, ActionType.SCROLL_DOWN) to ActionType.SCROLL_DOWN,
            actionLabel(this, ActionType.SWIPE_LEFT) to ActionType.SWIPE_LEFT,
            actionLabel(this, ActionType.SWIPE_RIGHT) to ActionType.SWIPE_RIGHT,
            actionLabel(this, ActionType.POWER_DIALOG) to ActionType.POWER_DIALOG
        )
        AlertDialog.Builder(this).setTitle(getString(R.string.dialog_system_action)).setItems(opts.map { it.first }.toTypedArray()) { _, i ->
            val list = Store.getActions(this)
            list.add(FlowAction("sys_" + System.currentTimeMillis(), opts[i].first, opts[i].second))
            Store.putActions(this, list)
            rebuild()
        }.show()
    }

    // ---------- Edge / drawer ----------
    private fun sectionEdge(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val cfg = Store.getEdgeConfig(this@MainActivity)
        addView(title(getString(R.string.section_edge)))

        val edgeNames = listOf(getString(R.string.edge_left), getString(R.string.edge_right), getString(R.string.edge_both))
        val edgeVals = listOf("left", "right", "both")
        addView(Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, edgeNames)
            setSelection(edgeVals.indexOf(cfg.edge).coerceAtLeast(0))
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                    Store.putEdgeConfig(this@MainActivity, cfg.copy(edge = edgeVals[pos])); refreshOverlay()
                }
                override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
            }
        })

        addView(labeledSeek(getString(R.string.seek_handle_pos), (cfg.handlePosition * 100).toInt()) {
            val c = Store.getEdgeConfig(this@MainActivity)
            Store.putEdgeConfig(this@MainActivity, c.copy(handlePosition = it / 100f)); refreshOverlay()
        })
        addView(labeledSeek(getString(R.string.seek_handle_size), cfg.handleSizeDp, 24, 96) {
            val c = Store.getEdgeConfig(this@MainActivity)
            Store.putEdgeConfig(this@MainActivity, c.copy(handleSizeDp = it)); refreshOverlay()
        })
        addView(labeledSeek(getString(R.string.seek_drawer_height), cfg.drawerHeightPercent, 30, 100) {
            val c = Store.getEdgeConfig(this@MainActivity)
            Store.putEdgeConfig(this@MainActivity, c.copy(drawerHeightPercent = it)); refreshOverlay()
        })
        addView(labeledSeek(getString(R.string.seek_drawer_opacity), cfg.drawerOpacity, 40, 100) {
            val c = Store.getEdgeConfig(this@MainActivity)
            Store.putEdgeConfig(this@MainActivity, c.copy(drawerOpacity = it)); refreshOverlay()
        })
    }

    private fun labeledSeek(label: String, value: Int, min: Int = 0, max: Int = 100, onChange: (Int) -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply { text = label })
            addView(SeekBar(context).apply {
                this.max = max - min
                progress = value - min
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { onChange(p + min) }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            })
        }

    private fun refreshOverlay() {
        if (OverlayService.running) startService(Intent(this, OverlayService::class.java).setAction("refresh"))
    }

    // ---------- Appunti ----------
    private fun sectionClipboard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(title(getString(R.string.section_clipboard)))
        val items = Store.getClipboard(this@MainActivity)
        if (items.isEmpty()) {
            addView(TextView(context).apply { text = getString(R.string.empty_clipboard) })
        } else {
            addView(ListView(context).apply {
                adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, items.map { it.take(60) })
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220))
                setOnItemClickListener { _, _, pos, _ ->
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("flow", items[pos]))
                    Toast.makeText(context, getString(R.string.toast_copied), Toast.LENGTH_SHORT).show()
                }
            })
        }
    }

    // ---------- Servizi ----------
    private fun sectionServices(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(title(getString(R.string.section_overlay_service)))
        addView(Button(context).apply {
            text = getString(if (OverlayService.running) R.string.btn_stop_overlay else R.string.btn_start_overlay)
            isEnabled = Settings.canDrawOverlays(context)
            setOnClickListener {
                if (OverlayService.running) stopService(Intent(context, OverlayService::class.java))
                else startService(Intent(context, OverlayService::class.java))
                postDelayed({ rebuild() }, 400)
            }
        })
    }
}
