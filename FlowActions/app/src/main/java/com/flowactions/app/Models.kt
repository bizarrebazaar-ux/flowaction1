package com.flowactions.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Tipo di azione eseguibile dal drawer / dai gesti */
enum class ActionType {
    BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, POWER_DIALOG,
    LOCK_SCREEN, SCREENSHOT, SCROLL_UP, SCROLL_DOWN, SWIPE_LEFT, SWIPE_RIGHT,
    LAUNCH_APP, OPEN_URL, TOGGLE_ROTATION, SPLIT_SCREEN
}

data class FlowAction(
    val id: String,
    val title: String,
    val type: ActionType,
    /** package name per LAUNCH_APP */
    val packageName: String? = null,
    /** url per OPEN_URL */
    val url: String? = null,
    val iconKey: String = type.name.lowercase()
)

/** Tracciato di un gesto personalizzato (punti normalizzati 0..1) */
data class CustomGesture(
    val id: String,
    val name: String,
    val points: List<Pair<Float, Float>>,
    val actionId: String
)

data class EdgeConfig(
    /** left | right | both */
    val edge: String = "right",
    /** posizione verticale del maniglione 0..1 */
    val handlePosition: Float = 0.5f,
    /** dimensione handle in dp */
    val handleSizeDp: Int = 48,
    /** altezza drawer in % dello schermo */
    val drawerHeightPercent: Int = 60,
    /** opacità drawer 0..100 */
    val drawerOpacity: Int = 92,
    /** tema: system | light | dark */
    val theme: String = "system"
)

object Store {
    private const val PREFS = "flow_prefs"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getActions(c: Context): MutableList<FlowAction> {
        val raw = prefs(c).getString("actions", null) ?: defaultActions().also {
            putActions(c, it)
        }
        val arr = JSONArray(raw)
        val list = mutableListOf<FlowAction>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                FlowAction(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    type = ActionType.valueOf(o.getString("type")),
                    packageName = o.optString("pkg").ifEmpty { null },
                    url = o.optString("url").ifEmpty { null }
                )
            )
        }
        return list
    }

    fun putActions(c: Context, actions: List<FlowAction>) {
        val arr = JSONArray()
        actions.forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id); put("title", a.title); put("type", a.type.name)
                put("pkg", a.packageName ?: ""); put("url", a.url ?: "")
            })
        }
        prefs(c).edit().putString("actions", arr.toString()).apply()
    }

    fun getGestures(c: Context): MutableList<CustomGesture> {
        val raw = prefs(c).getString("gestures", "[]")!!
        val arr = JSONArray(raw)
        val list = mutableListOf<CustomGesture>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val ptsArr = o.getJSONArray("points")
            val pts = ArrayList<Pair<Float, Float>>()
            for (j in 0 until ptsArr.length()) {
                val p = ptsArr.getJSONArray(j)
                pts.add(p.getDouble(0).toFloat() to p.getDouble(1).toFloat())
            }
            list.add(CustomGesture(o.getString("id"), o.getString("name"), pts, o.getString("actionId")))
        }
        return list
    }

    fun putGestures(c: Context, gestures: List<CustomGesture>) {
        val arr = JSONArray()
        gestures.forEach { g ->
            val pts = JSONArray()
            g.points.forEach { pts.addJSONArray(JSONArray().put(it.first.toDouble()).put(it.second.toDouble())) }
            arr.put(JSONObject().apply {
                put("id", g.id); put("name", g.name); put("actionId", g.actionId); put("points", pts)
            })
        }
        prefs(c).edit().putString("gestures", arr.toString()).apply()
    }

    fun getEdgeConfig(c: Context): EdgeConfig {
        val p = prefs(c)
        return EdgeConfig(
            edge = p.getString("edge", "right")!!,
            handlePosition = p.getFloat("handlePos", 0.5f),
            handleSizeDp = p.getInt("handleSize", 48),
            drawerHeightPercent = p.getInt("drawerH", 60),
            drawerOpacity = p.getInt("drawerOpacity", 92),
            theme = p.getString("theme", "system")!!
        )
    }

    fun putEdgeConfig(c: Context, cfg: EdgeConfig) {
        prefs(c).edit()
            .putString("edge", cfg.edge)
            .putFloat("handlePos", cfg.handlePosition)
            .putInt("handleSize", cfg.handleSizeDp)
            .putInt("drawerH", cfg.drawerHeightPercent)
            .putInt("drawerOpacity", cfg.drawerOpacity)
            .putString("theme", cfg.theme)
            .apply()
    }

    // Clipboard history (locale)
    fun pushClipboard(c: Context, text: String) {
        if (text.isBlank()) return
        val list = getClipboard(c)
        if (list.firstOrNull() == text) return
        val newList = (list.toMutableList().apply { add(0, text) }).take(50)
        prefs(c).edit().putString("clipboard", JSONArray(newList).toString()).apply()
    }

    fun getClipboard(c: Context): List<String> {
        val raw = prefs(c).getString("clipboard", "[]")!!
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { arr.getString(it) }
    }

    private fun defaultActions(): List<FlowAction> = listOf(
        FlowAction("a_back", "Indietro", ActionType.BACK),
        FlowAction("a_home", "Home", ActionType.HOME),
        FlowAction("a_recents", "Recenti", ActionType.RECENTS),
        FlowAction("a_notif", "Notifiche", ActionType.NOTIFICATIONS),
        FlowAction("a_qs", "Quick Settings", ActionType.QUICK_SETTINGS),
        FlowAction("a_shot", "Screenshot", ActionType.SCREENSHOT),
        FlowAction("a_lock", "Blocca schermo", ActionType.LOCK_SCREEN),
        FlowAction("a_scrollup", "Scorri su", ActionType.SCROLL_UP),
        FlowAction("a_scrolldown", "Scorri giù", ActionType.SCROLL_DOWN)
    )

    /** Etichetta visualizzata: localizza le azioni di sistema predefinite */
    fun displayTitle(c: Context, a: FlowAction): String = when (a.id) {
        "a_back" -> c.getString(R.string.act_back)
        "a_home" -> c.getString(R.string.act_home)
        "a_recents" -> c.getString(R.string.act_recents)
        "a_notif" -> c.getString(R.string.act_notifications)
        "a_qs" -> c.getString(R.string.act_quick_settings)
        "a_shot" -> c.getString(R.string.act_screenshot)
        "a_lock" -> c.getString(R.string.act_lock)
        "a_scrollup" -> c.getString(R.string.act_scroll_up)
        "a_scrolldown" -> c.getString(R.string.act_scroll_down)
        else -> a.title
    }
}
