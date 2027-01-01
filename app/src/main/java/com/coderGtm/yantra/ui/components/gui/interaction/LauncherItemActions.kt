package com.coderGtm.yantra.ui.components.gui.interaction

import android.content.Context
import com.coderGtm.yantra.SYSTEM_PKG_CLI
import com.coderGtm.yantra.SYSTEM_PKG_SETTINGS
import com.coderGtm.yantra.core.runtime.LauncherRuntime
import com.coderGtm.yantra.gui.desktop.model.AppInfo
import com.coderGtm.yantra.gui.web.YantraAppResolver
import com.coderGtm.yantra.ui.screens.gui.NativeGuiState

fun isSystemLauncherPackage(packageName: String): Boolean {
    return packageName == SYSTEM_PKG_CLI || packageName == SYSTEM_PKG_SETTINGS
}

fun launchLauncherPackage(
    packageName: String,
    state: NativeGuiState,
    appResolver: YantraAppResolver
) {
    when (packageName) {
        SYSTEM_PKG_CLI -> LauncherRuntime.switchShell("cli")
        SYSTEM_PKG_SETTINGS -> state.isSettingsOpen = true
        else -> appResolver.launch(packageName)
    }
}

fun resolveAppInfoForMenu(context: Context, packageName: String): AppInfo? {
    if (isSystemLauncherPackage(packageName)) {
        return AppInfo(
            packageName = packageName,
            label = if (packageName == SYSTEM_PKG_CLI) "CLI" else "Settings",
            icon = null
        )
    }
    return runCatching {
        val pm = context.packageManager
        val info = pm.getApplicationInfo(packageName, 0)
        AppInfo(
            packageName = packageName,
            label = pm.getApplicationLabel(info).toString(),
            icon = pm.getApplicationIcon(info)
        )
    }.getOrNull()
}
