package com.aurum.wealth.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.aurum.wealth.capture.SmsImporter
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import kotlinx.coroutines.launch

private fun hasSmsAccess(context: Context) =
    listOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS).all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

@Composable
fun CaptureSection() {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val unread by remember { db.unread().observeOpen() }.collectAsState(initial = emptyList())
    var granted by remember { mutableStateOf(hasSmsAccess(context)) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showUnread by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = hasSmsAccess(context)
    }

    HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("M-Pesa capture", style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
        Text(if (granted) "On" else "Off", style = MaterialTheme.typography.bodyMedium, color = if (granted) Signal.Positive else Ivory.Primary)
    }
    if (!granted) {
        Action("ENABLE") { launcher.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)) }
    } else {
        Action(if (busy) "READING MESSAGES" else "IMPORT PAST M-PESA MESSAGES") {
            if (!busy) scope.launch {
                busy = true
                status = "Read ${SmsImporter.importHistory(context)} messages."
                busy = false
            }
        }
    }
    status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary) }
    if (unread.isNotEmpty()) {
        HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
        Row(
            Modifier.fillMaxWidth().clickable { showUnread = true }.padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Unread M-Pesa messages", style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
            Text("${unread.size}  REVIEW", style = MaterialTheme.typography.bodyMedium, color = Signal.Watch)
        }
    }
    if (showUnread) UnreadDialog { showUnread = false }
}

@Composable
private fun Action(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = Gold.Main,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 12.dp)
    )
}