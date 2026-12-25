package com.dotwave.music.theme
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import com.dotwave.music.R

/**
 * Switches the Android home-screen / app-drawer launcher icon independently of the selected
 * UI theme via <activity-alias> components in AndroidManifest.xml.
 */
object LauncherIconManager {

    private const val KEY_ICON = "app_icon_id"

    data class AppIconOption(
        val id: String,
        val name: String,
        val aliasClass: String,
        val previewRes: Int,
        val ringStart: Int,
        val ringEnd: Int,
        val defaultEnabled: Boolean = false,
        val bgRes: Int = R.drawable.ic_dotwave_launcher_bg,
        val fgRes: Int = R.drawable.ic_dotwave_launcher_fg
    )

    val options = listOf(
        AppIconOption(
            "aurora", "Nothing Dark", ".LauncherAurora", R.drawable.ic_dotwave_badge,
            Color.parseColor("#000000"), Color.parseColor("#D71921"),
            defaultEnabled = true,
            bgRes = R.drawable.ic_dotwave_launcher_bg,
            fgRes = R.drawable.ic_dotwave_launcher_fg
        ),
        AppIconOption(
            "noir", "Crimson Red", ".LauncherNoir", R.drawable.ic_dotwave_badge,
            Color.parseColor("#E11D48"), Color.parseColor("#991B1B"),
            bgRes = R.drawable.ic_orvi_crimson_bg,
            fgRes = R.drawable.ic_orvi_crimson_fg
        ),
        AppIconOption(
            "light", "Nothing Light", ".LauncherLight", R.drawable.ic_dotwave_badge,
            Color.parseColor("#F5F5F7"), Color.parseColor("#D71921"),
            bgRes = R.drawable.ic_dotwave_launcher_light_bg,
            fgRes = R.drawable.ic_dotwave_launcher_light_fg
        ),
        AppIconOption(
            "prime", "Sapphire Blue", ".LauncherPrime", R.drawable.ic_dotwave_badge,
            Color.parseColor("#0052FF"), Color.parseColor("#00C6FF"),
            bgRes = R.drawable.ic_orvi_sapphire_bg,
            fgRes = R.drawable.ic_orvi_sapphire_fg
        ),
        AppIconOption(
            "emerald", "Neon Emerald", ".LauncherEmerald", R.drawable.ic_dotwave_badge,
            Color.parseColor("#047857"), Color.parseColor("#10E88A"),
            bgRes = R.drawable.ic_orvi_emerald_bg,
            fgRes = R.drawable.ic_orvi_emerald_fg
        ),
        AppIconOption(
            "crown", "Royal Violet", ".LauncherCrown", R.drawable.ic_dotwave_badge,
            Color.parseColor("#6D28D9"), Color.parseColor("#EC4899"),
            bgRes = R.drawable.ic_orvi_crown_bg,
            fgRes = R.drawable.ic_orvi_crown_fg
        )
    )

    fun selectedId(context: Context): String {
        val saved = context.getSharedPreferences(ThemeManager.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ICON, null)
        return if (saved != null && options.any { it.id == saved }) saved else "aurora"
    }

    fun selectedOption(context: Context): AppIconOption {
        val id = selectedId(context)
        return options.firstOrNull { it.id == id } ?: options.first()
    }

    fun setSelectedIcon(context: Context, iconId: String) {
        if (options.none { it.id == iconId }) return
        context.getSharedPreferences(ThemeManager.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ICON, iconId)
            .apply()
    }

    fun syncSelected(context: Context, forcedId: String? = null) {
        try {
            val pm = context.packageManager
            val pkg = context.packageName
            val targetSpec = forcedId?.let { fid -> options.firstOrNull { it.id == fid } } ?: selectedOption(context)
            val targetComp = ComponentName(pkg, "$pkg${targetSpec.aliasClass}")
            val targetState = pm.getComponentEnabledSetting(targetComp)
            val isTargetAlreadyActive =
                targetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                    (targetState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && targetSpec.defaultEnabled)

            if (isTargetAlreadyActive) return

            // Enable new alias BEFORE disabling old ones so the launcher always has an active entry
            pm.setComponentEnabledSetting(
                targetComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            for (spec in options) {
                if (spec.aliasClass == targetSpec.aliasClass) continue
                val comp = ComponentName(pkg, "$pkg${spec.aliasClass}")
                val st = pm.getComponentEnabledSetting(comp)
                val currentlyActive =
                    st == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                        (st == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && spec.defaultEnabled)
                if (currentlyActive) {
                    pm.setComponentEnabledSetting(
                        comp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        } catch (_: Exception) {
        }
    }
}
