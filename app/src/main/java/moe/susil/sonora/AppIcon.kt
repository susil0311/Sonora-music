package moe.susil.sonora

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Sonora's three launcher designs. Sound Orbit keeps the historically stable
 * LauncherDefault component so a fresh installation or upgrade retains a launcher entry.
 */
enum class AppIcon(val alias: String, val iconRes: Int, val labelRes: Int, val previewRes: Int) {
    Default("LauncherDefault", R.mipmap.ic_launcher, R.string.app_icon_sound_orbit, R.drawable.ic_app_icon_orbit),
    SonoraPlay("LauncherSonoraPlay", R.mipmap.ic_sonora_play, R.string.app_icon_sonora_play, R.drawable.ic_app_icon_play),
    Freebird("LauncherFreebird", R.mipmap.ic_freebird, R.string.app_icon_freebird, R.drawable.ic_app_icon_freebird);

    private fun component(context: Context) = component(context, alias)

    companion object {
        // Old names remain disabled in the manifest so installations with an explicitly
        // enabled alias can still open Sonora and reach the migration after updating.
        private val legacyAliases = listOf(
            "LauncherMonochrome",
            "LauncherGlassLight",
            "LauncherGlassDark",
            "LauncherGlassClear",
            "LauncherGlassClearDark",
            "LauncherSamsungGlass",
            "LauncherSamsungGlassDark",
            "LauncherSamsungGlassClear",
            "LauncherSamsungGlassClearDark",
            "LauncherPixelGlass",
            "LauncherPixelGlassDark",
            "LauncherPixelGlassClear",
            "LauncherPixelGlassClearDark",
            "LauncherNeonSilver",
            "LauncherNeonCyan",
            "LauncherNeonViolet",
            "LauncherSamsungNeonSilver",
            "LauncherSamsungNeonCyan",
            "LauncherSamsungNeonViolet",
            "LauncherPixelNeonSilver",
            "LauncherPixelNeonCyan",
            "LauncherPixelNeonViolet",
        )

        private fun component(context: Context, alias: String) =
            ComponentName(context.packageName, "moe.susil.sonora.$alias")

        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            return entries.firstOrNull {
                pm.getComponentEnabledSetting(it.component(context)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } ?: Default
        }

        /** Run once per installation after the three-icon upgrade, before displaying settings. */
        fun migrateLegacySelection(context: Context) {
            val prefs = context.getSharedPreferences("launcher_icon_migration", Context.MODE_PRIVATE)
            if (prefs.getBoolean("three_designs_v1", false)) return
            val pm = context.packageManager
            val legacyEnabled = legacyAliases.any {
                pm.getComponentEnabledSetting(component(context, it)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            val defaultState = pm.getComponentEnabledSetting(Default.component(context))
            val active = current(context)
            if (legacyEnabled || (active == Default &&
                    defaultState != PackageManager.COMPONENT_ENABLED_STATE_DEFAULT &&
                    defaultState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            ) {
                apply(context, active)
            }
            prefs.edit().putBoolean("three_designs_v1", true).apply()
        }

        /** Enables the chosen icon before disabling other aliases so there is always a launcher entry. */
        fun apply(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                icon.component(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            entries.filter { it != icon }.forEach {
                pm.setComponentEnabledSetting(
                    it.component(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
            legacyAliases.forEach {
                val old = component(context, it)
                if (pm.getComponentEnabledSetting(old) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                    pm.setComponentEnabledSetting(
                        old,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
            moe.susil.sonora.widget.RecognitionEntrypoints.publishShortcut(context, icon)
        }
    }
}
