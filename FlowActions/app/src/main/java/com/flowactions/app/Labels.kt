package com.flowactions.app

import android.content.Context

/** Risolve un ActionType nel suo nome localizzato */
fun actionLabel(ctx: Context, type: ActionType): String = when (type) {
    ActionType.BACK -> ctx.getString(R.string.act_back)
    ActionType.HOME -> ctx.getString(R.string.act_home)
    ActionType.RECENTS -> ctx.getString(R.string.act_recents)
    ActionType.NOTIFICATIONS -> ctx.getString(R.string.act_notifications)
    ActionType.QUICK_SETTINGS -> ctx.getString(R.string.act_quick_settings)
    ActionType.POWER_DIALOG -> ctx.getString(R.string.act_power)
    ActionType.LOCK_SCREEN -> ctx.getString(R.string.act_lock)
    ActionType.SCREENSHOT -> ctx.getString(R.string.act_screenshot)
    ActionType.SCROLL_UP -> ctx.getString(R.string.act_scroll_up)
    ActionType.SCROLL_DOWN -> ctx.getString(R.string.act_scroll_down)
    ActionType.SWIPE_LEFT -> ctx.getString(R.string.act_swipe_left)
    ActionType.SWIPE_RIGHT -> ctx.getString(R.string.act_swipe_right)
    ActionType.TOGGLE_ROTATION -> ctx.getString(R.string.act_rotate)
    ActionType.SPLIT_SCREEN -> ctx.getString(R.string.act_split)
    ActionType.LAUNCH_APP -> "App"
    ActionType.OPEN_URL -> "URL"
}
