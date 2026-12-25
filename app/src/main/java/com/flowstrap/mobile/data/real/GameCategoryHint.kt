package com.flowstrap.mobile.data.real

import android.os.IBinder
import androidx.annotation.Keep
import kotlin.system.exitProcess

/**
 * Sets Android's ApplicationInfo category hint (`CATEGORY_GAME = 0`) for Roblox packages so
 * Game Booster / OEM game spaces and high-refresh-rate whitelists recognize sideloaded or
 * repacked Roblox builds.
 *
 * Adapted from HomuHomu833/RbxFPS `CatHint.java` (MIT License, Copyright (c) 2026 Lily Ross).
 * Must be executed as UID 2000 (shell) via `app_process` after `pm set-installer <pkg> com.android.shell`.
 */
@Keep
object GameCategoryHint {
    private val ALLOWED_PACKAGES = setOf(
        "com.roblox.client",
        "com.roblox.client.vnggames"
    )

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.size < 2) {
            System.err.println("usage: GameCategoryHint <category: 0|-1> <package>...")
            exitProcess(2)
        }
        val category = args[0].toIntOrNull()
        if (category !in setOf(0, -1)) {
            System.err.println("invalid category: ${args[0]}")
            exitProcess(2)
        }
        val packages = args.drop(1)
        if (packages.any { it !in ALLOWED_PACKAGES }) {
            System.err.println("disallowed package")
            exitProcess(2)
        }

        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java)
            .invoke(null, "package") as? IBinder
            ?: run {
                System.err.println("package service unavailable")
                exitProcess(1)
            }
        val pm = Class.forName("android.content.pm.IPackageManager\$Stub")
            .getMethod("asInterface", IBinder::class.java)
            .invoke(null, binder)
        val setHint = pm.javaClass.getMethod(
            "setApplicationCategoryHint",
            String::class.java,
            Int::class.javaPrimitiveType,
            String::class.java
        )

        var failures = 0
        for (pkg in packages) {
            try {
                setHint.invoke(pm, pkg, category, "com.android.shell")
                println("$pkg: category hint set to $category")
            } catch (e: Exception) {
                val cause = e.cause ?: e
                System.err.println("$pkg: failed: $cause")
                failures++
            }
        }
        exitProcess(if (failures == 0) 0 else 1)
    }
}
