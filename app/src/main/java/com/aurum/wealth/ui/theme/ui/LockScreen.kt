package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory

@Composable
fun LockScreen(message: String?, onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Ink.Base), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Text("AURUM", style = MaterialTheme.typography.displayMedium, color = Ivory.Primary)
            Spacer(Modifier.height(16.dp))
            Text(
                message ?: "Verify to continue",
                style = MaterialTheme.typography.bodyMedium,
                color = Ivory.Secondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(32.dp))
            Text(
                "UNLOCK",
                style = MaterialTheme.typography.labelSmall,
                color = Gold.Main,
                modifier = Modifier.clickable(onClick = onUnlock).padding(16.dp)
            )
        }
    }
}