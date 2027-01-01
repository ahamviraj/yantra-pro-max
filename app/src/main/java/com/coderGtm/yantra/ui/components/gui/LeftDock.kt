package com.coderGtm.yantra.ui.components.gui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.coderGtm.yantra.gui.web.YantraAppResolver
import com.coderGtm.yantra.ui.components.gui.interaction.launchLauncherPackage
import com.coderGtm.yantra.ui.components.gui.interaction.resolveAppInfoForMenu
import com.coderGtm.yantra.ui.screens.gui.NativeGuiState

@Composable
fun LeftDock(
    state: NativeGuiState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appResolver = remember { YantraAppResolver(context) }
    
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(72.dp),
        color = Color.Black.copy(alpha = 0.4f),
        shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            for (pkg in state.layout.dockPackages) {
                HomeItemView(
                    packageName = pkg,
                    onClick = {
                        launchLauncherPackage(pkg, state, appResolver)
                    },
                    onLongClick = {
                        resolveAppInfoForMenu(context, pkg)?.let {
                            state.selectedAppForMenu = it
                        }
                    },
                    modifier = Modifier.size(48.dp)
                )
            }
            
            Spacer(modifier = Modifier.weight(1f))
            
            // Drawer Button
            IconButton(
                onClick = { state.isDrawerOpen = true },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = "Apps",
                    tint = Color.White
                )
            }
        }
    }
}
