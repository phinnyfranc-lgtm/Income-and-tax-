package com.aurum.wealth.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ivory

@Composable
fun LockScreen(message: String?, onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize().aurumBackdrop(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            LogoMark(Modifier.size(190.dp), bezel = true)
            Spacer(Modifier.height(36.dp))
            Text("AURUM", style = MaterialTheme.typography.displayMedium.copy(letterSpacing = 12.sp), color = Ivory.Primary)
            Text("PRIVATE WEALTH", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 4.sp), color = Ivory.Tertiary)
            Spacer(Modifier.height(48.dp))
            Text(message ?: "Verify to continue", style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Text(
                "UNLOCK", style = MaterialTheme.typography.labelSmall, color = Gold.Main,
                modifier = Modifier.clickable(onClick = onUnlock).padding(16.dp)
            )
        }
    }
}
