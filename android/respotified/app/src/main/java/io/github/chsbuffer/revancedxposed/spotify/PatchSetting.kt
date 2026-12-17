package io.github.chsbuffer.revancedxposed.spotify

import android.content.Context
import android.content.SharedPreferences

/**
 * Every patch and module option that can be toggled from the module menu.
 * Settings are stored in Spotify's own shared preferences and read once on app start.
 */
enum class PatchSetting(
    val key: String,
    val title: String,
    val summary: String,
    val category: Category,
) {
    UNLOCK_PREMIUM(
        "enable_premium",
        "Unlock Spotify Premium",
        "Listen in any order, remove premium upsells and ad sections",
        Category.PATCHES
    ),
    SANITIZE_SHARING_LINKS(
        "enable_sanitize_links",
        "Sanitize sharing links",
        "Remove tracking parameters from shared and copied links",
        Category.PATCHES
    ),
    FIX_WIDGETS(
        "enable_fix_widgets",
        "Fix third-party launcher widgets",
        "Allow Spotify widgets in non-system launchers",
        Category.PATCHES
    ),
    PREVENT_LOGOUT(
        "enable_prevent_logout",
        "Prevent logout",
        "Block session checks and keep auth tokens",
        Category.PATCHES
    ),
    AD_BLOCK(
        "enable_adblock",
        "Block ads",
        "Block ads and other unwanted content",
        Category.PATCHES
    ),
    MONET_THEME(
        "enable_monet",
        "Monet theme",
        "Dynamic colors based on the wallpaper",
        Category.APPEARANCE
    ),
    ROUNDY_UI(
        "enable_round_ui",
        "RoundyUI",
        "Rounded corners on cards and images",
        Category.APPEARANCE
    ),
    SHOW_TOASTS(
        "enable_toasts",
        "Show toasts",
        "Startup and error messages from the module",
        Category.MODULE
    );

    enum class Category(val title: String) {
        PATCHES("Patches"),
        APPEARANCE("Appearance"),
        MODULE("Module"),
    }

    fun isEnabled(prefs: SharedPreferences) = prefs.getBoolean(key, true)

    companion object {
        const val PREFS_NAME = "spotify_prefs"

        fun prefs(context: Context): SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}
