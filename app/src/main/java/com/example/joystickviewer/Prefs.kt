package com.example.joystickviewer

import android.content.Context

/**
 * Calibration values, persisted across launches. These only affect how the
 * overlay is drawn — nothing here touches game input.
 */
object Prefs {
    private const val FILE = "joystick_viewer_prefs"

    private const val KEY_CENTER_X = "center_x"
    private const val KEY_CENTER_Y = "center_y"
    private const val KEY_RADIUS = "radius"
    private const val KEY_HIGHLIGHT_PCT = "highlight_pct"
    private const val KEY_DEVICE_MAX_X = "device_max_x"
    private const val KEY_DEVICE_MAX_Y = "device_max_y"
    private const val KEY_DEVICE_PATH = "device_path"
    private const val KEY_SWAP_AXES = "swap_axes"
    private const val KEY_INVERT_X = "invert_x"
    private const val KEY_INVERT_Y = "invert_y"

    fun get(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)!!

    // Overlay ring position on screen (screen pixels). -1 means "not yet
    // calibrated"; OverlayService falls back to a default bottom-left spot.
    fun getCenterX(ctx: Context): Int = get(ctx).getInt(KEY_CENTER_X, -1)
    fun getCenterY(ctx: Context): Int = get(ctx).getInt(KEY_CENTER_Y, -1)

    fun setCenter(ctx: Context, x: Int, y: Int) {
        get(ctx).edit().putInt(KEY_CENTER_X, x).putInt(KEY_CENTER_Y, y).apply()
    }

    // Matches the 143px radius noted for the existing Joystick Boost project;
    // adjust in MainActivity to match where eFootball actually draws its stick.
    fun getRadius(ctx: Context): Int = get(ctx).getInt(KEY_RADIUS, 143)
    fun setRadius(ctx: Context, px: Int) { get(ctx).edit().putInt(KEY_RADIUS, px).apply() }

    // Percent of radius (0-100) at which the ring highlights as "full tilt".
    fun getHighlightPct(ctx: Context): Int = get(ctx).getInt(KEY_HIGHLIGHT_PCT, 95)
    fun setHighlightPct(ctx: Context, pct: Int) { get(ctx).edit().putInt(KEY_HIGHLIGHT_PCT, pct).apply() }

    fun setDeviceInfo(ctx: Context, path: String, maxX: Int, maxY: Int) {
        get(ctx).edit()
            .putString(KEY_DEVICE_PATH, path)
            .putInt(KEY_DEVICE_MAX_X, maxX)
            .putInt(KEY_DEVICE_MAX_Y, maxY)
            .apply()
    }

    fun getDevicePath(ctx: Context): String? = get(ctx).getString(KEY_DEVICE_PATH, null)
    fun getDeviceMaxX(ctx: Context): Int = get(ctx).getInt(KEY_DEVICE_MAX_X, 0)
    fun getDeviceMaxY(ctx: Context): Int = get(ctx).getInt(KEY_DEVICE_MAX_Y, 0)

    // Raw digitizer axes don't always line up with on-screen axes (varies by
    // device/orientation). These three let you fix that from MainActivity by
    // just watching which way the dot moves, without touching code.
    fun getSwapAxes(ctx: Context): Boolean = get(ctx).getBoolean(KEY_SWAP_AXES, false)
    fun setSwapAxes(ctx: Context, v: Boolean) { get(ctx).edit().putBoolean(KEY_SWAP_AXES, v).apply() }
    fun getInvertX(ctx: Context): Boolean = get(ctx).getBoolean(KEY_INVERT_X, false)
    fun setInvertX(ctx: Context, v: Boolean) { get(ctx).edit().putBoolean(KEY_INVERT_X, v).apply() }
    fun getInvertY(ctx: Context): Boolean = get(ctx).getBoolean(KEY_INVERT_Y, false)
    fun setInvertY(ctx: Context, v: Boolean) { get(ctx).edit().putBoolean(KEY_INVERT_Y, v).apply() }
}
