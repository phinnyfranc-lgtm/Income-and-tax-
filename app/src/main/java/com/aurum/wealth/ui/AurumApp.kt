package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import androidx.compose.runtime.mutableStateOf
private val tabs = listOf("Home", "Flow", "Plan", "Portfolio", "Vault")

@Composable
fun AurumApp() {
    var selected by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().aurumBackdrop()) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = { TabBar(selected) { selected = it } }
        ) { inner ->
            Box(Modifier.padding(inner).fillMaxSize()) {
                when (selected) {
                    0 -> HomeScreen { selected = 2 }
                    1 -> FlowScreen()
                    2 -> PlanScreen()
                    3 -> PortfolioScreen()
                    else -> VaultScreen()
                }
                if (selected <= 1) {
                    Text(
                        "+ ADD",
                        style = MaterialTheme.typography.labelSmall,
                        color = Ivory.Primary,
                        modifier = Modifier.align(Alignment.TopEnd)
                            .clickable { adding = true }
                            .padding(24.dp)
                    )
                }
            }
        }
    }
    if (adding) AddEntryDialog { adding = false }
}

@Composable
private fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.background(Ink.Base.copy(alpha = 0.94f))) {
        HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            tabs.forEachIndexed { i, name ->
                val color = if (i == selected) Gold.Main else Ivory.Tertiary
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable(interactionSource = null, indication = null) { onSelect(i) }
                ) {
                    TabIcon(i, color)
                    Text(name.uppercase(), style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}
