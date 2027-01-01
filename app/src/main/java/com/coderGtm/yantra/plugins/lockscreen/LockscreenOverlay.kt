package com.coderGtm.yantra.plugins.lockscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coderGtm.yantra.plugins.manager.PluginRegistry
import com.coderGtm.yantra.plugins.runtime.PluginPermissionGate
import com.coderGtm.yantra.plugins.widgets.WidgetHostView
import com.coderGtm.yantra.terminal.Terminal
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LockscreenOverlay(
    lockscreenHost: LockscreenHost,
    registry: PluginRegistry,
    permissionGate: PluginPermissionGate,
    terminalProvider: () -> Terminal?,
    modifier: Modifier = Modifier
) {
    if (!lockscreenHost.isLocked) return

    val activeExt = lockscreenHost.activeLockExtension()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D12))
            .pointerInput(Unit) {
                // Consume all background taps/swipes so underlying launcher UI cannot be touched.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            }
    ) {
        if (activeExt != null) {
            val (pkg, ext) = activeExt
            WidgetHostView(
                pluginId = pkg.id,
                extensionId = ext.id,
                registry = registry,
                permissionGate = permissionGate,
                terminalProvider = terminalProvider,
                onUnlockRequest = { lockscreenHost.unlock() },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            BuiltInFallbackLockscreen(
                onUnlock = { lockscreenHost.unlock() },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun BuiltInFallbackLockscreen(
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var timeText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEEE, MMM d", Locale.getDefault())
        while (true) {
            val now = Date()
            timeText = timeFmt.format(now)
            dateText = dateFmt.format(now)
            delay(1000L)
        }
    }

    Column(
        modifier = modifier.padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = timeText,
            color = Color.White,
            fontSize = 56.sp
        )
        Text(
            text = dateText,
            color = Color.White.copy(alpha = 0.75f),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(40.dp))
        Button(onClick = onUnlock) {
            Text("Unlock Yantra")
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Failsafe: hold Vol+ and Vol- to bypass any lock plugin",
            color = Color.White.copy(alpha = 0.45f),
            fontSize = 11.sp
        )
    }
}
