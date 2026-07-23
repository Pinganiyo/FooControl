package com.ruben.foocontrol.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.ScreenState

@Composable
fun BottomNav(
    currentScreen: ScreenState,
    onNavigate: (ScreenState) -> Unit,
    isLibrarySyncing: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(70.dp)
            .background(NavBg)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Explorer Tab
            NavItem(
                label = "EXPLORER",
                icon = Icons.Filled.GridView,
                isSelected = currentScreen is ScreenState.Explorer || currentScreen is ScreenState.AlbumDetail || currentScreen is ScreenState.ArtistDetail,
                hasSyncDot = isLibrarySyncing,
                onClick = { onNavigate(ScreenState.Explorer) }
            )

            // 2. Player Tab
            NavItem(
                label = "PLAYER",
                icon = Icons.Filled.MusicNote,
                isSelected = currentScreen is ScreenState.Player,
                onClick = { onNavigate(ScreenState.Player) }
            )

            // 3. Search Tab
            NavItem(
                label = "SEARCH",
                icon = Icons.Filled.Search,
                isSelected = currentScreen is ScreenState.Search,
                onClick = { onNavigate(ScreenState.Search) }
            )

            // 4. Settings / Menu Tab
            NavItem(
                label = "MENU",
                icon = Icons.Filled.Menu,
                isSelected = currentScreen is ScreenState.Settings,
                onClick = { onNavigate(ScreenState.Settings) }
            )
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    hasSyncDot: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val color = if (isSelected) MaterialTheme.colorScheme.primary else TextSecondary

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(24.dp)
            )

            if (hasSyncDot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .offset(x = 2.dp, y = (-2).dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            letterSpacing = 0.5.sp
        )
    }
}

@Preview(name = "Bottom Nav Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun BottomNavPreview() {
    FooControlTheme {
        BottomNav(
            currentScreen = ScreenState.Player,
            onNavigate = {}
        )
    }
}
