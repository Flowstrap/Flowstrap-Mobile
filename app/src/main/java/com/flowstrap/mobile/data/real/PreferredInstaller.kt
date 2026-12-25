package com.flowstrap.mobile.data.real

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

internal data class InstallerCandidate(
    val packageName: String,
    val activityName: String,
    val label: String,
    val isSystemApp: Boolean = false
)

/**
 * Resolves preferred third-party package installers (InstallerX / InstallerX Revived / user-locked
 * non-OEM installers) so Chinese OEM ROMs (HyperOS/MIUI, ColorOS, OriginOS, HarmonyOS/EMUI,
 * MagicOS, Flyme) do not force the restrictive stock installer when a better installer is present.
 */
internal object PreferredInstaller {

    const val INSTALLER_X_ACTIVITY = "com.rosan.installer.ui.activity.InstallerActivity"
    const val INSTALLER_X_UNINSTALL_ACTIVITY = "com.rosan.installer.ui.activity.UninstallerActivity"

    private const val SELF_PACKAGE = "com.flowstrap.mobile"

    val STOCK_AND_OEM_INSTALLERS: Set<String> = setOf(
        "android",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.miui.packageinstaller",
        "com.xiaomi.market",
        "com.oplus.packageinstaller",
        "com.coloros.packageinstaller",
        "com.oppo.market",
        "com.heytap.market",
        "com.vivo.appstore",
        "com.bbk.appstore",
        "com.iqoo.secure",
        "com.huawei.appmarket",
        "com.hihonor.appmarket",
        "com.huawei.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.meizu.safe",
        "com.lenovo.leos.appstore",
        "com.zte.appstore",
        "com.nubia.neostore"
    )

    private val CHINESE_OEM_BRANDS = setOf(
        "xiaomi", "redmi", "poco", "blackshark",
        "oppo", "oneplus", "realme",
        "vivo", "iqoo",
        "huawei", "honor",
        "meizu", "zte", "nubia", "redmagic", "lenovo", "motorola"
    )

    private val CHINESE_OEM_PROPS = listOf(
        "ro.miui.ui.version.name",
        "ro.mi.os.version.name",
        "ro.build.version.oplusrom",
        "ro.build.version.opporom",
        "ro.vivo.os.version",
        "ro.build.version.emui",
        "ro.build.version.magic",
        "ro.flyme.version.id"
    )

    private fun readSystemProp(key: String): String = runCatching {
        val cls = Class.forName("android.os.SystemProperties")
        cls.getMethod("get", String::class.java, String::class.java)
            .invoke(null, key, "") as? String ?: ""
    }.getOrDefault("")

    fun isChineseOemBrand(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        brand: String = Build.BRAND.orEmpty(),
        propLookup: (String) -> String = ::readSystemProp
    ): Boolean {
        val m = manufacturer.lowercase()
        val b = brand.lowercase()
        if (CHINESE_OEM_BRANDS.any { m.contains(it) || b.contains(it) }) return true
        return CHINESE_OEM_PROPS.any { propLookup(it).isNotBlank() }
    }

    private fun scoreCandidate(
        candidate: InstallerCandidate,
        defaultPackage: String?,
        isChineseOem: Boolean,
        expectedActivity: String
    ): Int {
        val pkg = candidate.packageName.lowercase()
        val act = candidate.activityName
        val base = when {
            pkg == "com.rosan.installer.x.revived" || pkg.startsWith("com.rosan.installer.x.revived.") -> 100
            pkg == "com.rosan.installer.x" || pkg == "com.rosan.installer" || pkg.startsWith("com.rosan.installer.") -> 90
            act == expectedActivity -> 85
            !candidate.isSystemApp &&
                act.endsWith(".${expectedActivity.substringAfterLast('.')}") &&
                (pkg.contains("installerx") || pkg.contains("rosan")) -> 85
            isChineseOem && defaultPackage != null && candidate.packageName == defaultPackage -> 60
            isChineseOem && (pkg == "io.github.muntashirakon.appmanager" || pkg == "io.github.muntashirakon.appmanager.debug") -> 50
            else -> 0
        }
        if (base == 0) return 0
        val defaultBonus = if (defaultPackage != null && candidate.packageName == defaultPackage) 5 else 0
        val nonSystemBonus = if (!candidate.isSystemApp) 2 else 0
        return base + defaultBonus + nonSystemBonus
    }

    fun selectBestInstaller(
        candidates: List<InstallerCandidate>,
        defaultPackage: String?,
        isChineseOem: Boolean
    ): InstallerCandidate? = candidates
        .filter { it.packageName != SELF_PACKAGE && it.packageName !in STOCK_AND_OEM_INSTALLERS }
        .map { it to scoreCandidate(it, defaultPackage, isChineseOem, INSTALLER_X_ACTIVITY) }
        .filter { it.second > 0 }
        .maxWithOrNull(compareBy<Pair<InstallerCandidate, Int>> { it.second }.thenByDescending { it.first.packageName })
        ?.first

    fun selectBestUninstaller(
        candidates: List<InstallerCandidate>,
        defaultPackage: String?,
        isChineseOem: Boolean
    ): InstallerCandidate? = candidates
        .filter { it.packageName != SELF_PACKAGE && it.packageName !in STOCK_AND_OEM_INSTALLERS }
        .map { it to scoreCandidate(it, defaultPackage, isChineseOem, INSTALLER_X_UNINSTALL_ACTIVITY) }
        .filter { it.second > 0 }
        .maxWithOrNull(compareBy<Pair<InstallerCandidate, Int>> { it.second }.thenByDescending { it.first.packageName })
        ?.first

    @Suppress("DEPRECATION")
    private fun queryCandidates(context: Context, intents: List<Intent>): List<InstallerCandidate> {
        val pm = context.packageManager
        val flags = PackageManager.MATCH_DEFAULT_ONLY
        val seen = linkedSetOf<Pair<String, String>>()
        val out = mutableListOf<InstallerCandidate>()
        for (intent in intents) {
            val resolved = runCatching {
                if (Build.VERSION.SDK_INT >= 33) {
                    pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
                } else {
                    pm.queryIntentActivities(intent, flags)
                }
            }.getOrDefault(emptyList())
            for (ri in resolved) {
                val info = ri.activityInfo ?: continue
                val key = info.packageName to info.name
                if (!seen.add(key)) continue
                val label = runCatching { ri.loadLabel(pm).toString() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: info.packageName
                val isSystem = (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                out.add(InstallerCandidate(info.packageName, info.name, label, isSystem))
            }
        }
        return out
    }

    @Suppress("DEPRECATION")
    private fun resolveDefaultPackage(context: Context, intent: Intent): String? = runCatching {
        val pm = context.packageManager
        val ri = if (Build.VERSION.SDK_INT >= 33) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        ri?.activityInfo?.packageName?.takeUnless { it == "android" }
    }.getOrNull()

    fun resolveInstaller(context: Context): InstallerCandidate? {
        val probeUri = Uri.parse("content://${context.packageName}.updates/apk/probe.apk")
        val viewIntent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(probeUri, "application/vnd.android.package-archive")
        val installIntent = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(probeUri, "application/vnd.android.package-archive")
        val candidates = queryCandidates(context, listOf(viewIntent, installIntent))
        val defaultPkg = resolveDefaultPackage(context, viewIntent)
        return selectBestInstaller(candidates, defaultPkg, isChineseOemBrand())
    }

    fun resolveUninstaller(context: Context): InstallerCandidate? {
        val deleteIntent = Intent(Intent.ACTION_DELETE, Uri.parse("package:com.roblox.client"))
        val candidates = queryCandidates(context, listOf(deleteIntent))
        val defaultPkg = resolveDefaultPackage(context, deleteIntent)
        return selectBestUninstaller(candidates, defaultPkg, isChineseOemBrand())
    }

    fun buildInstallIntent(
        context: Context,
        file: File,
        mimeType: String,
        target: InstallerCandidate
    ): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        runCatching {
            context.grantUriPermission(target.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType)
            .setComponent(ComponentName(target.packageName, target.activityName))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun buildUninstallIntent(packageName: String, target: InstallerCandidate?): Intent =
        Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            if (target != null) {
                setComponent(ComponentName(target.packageName, target.activityName))
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
