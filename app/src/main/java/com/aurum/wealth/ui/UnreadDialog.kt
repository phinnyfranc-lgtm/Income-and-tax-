package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aurum.wealth.capture.MpesaParser
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.UnreadMessage
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun UnreadDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val open by remember { db.unread().observeOpen() }.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<UnreadMessage?>(null) }

    editing?.let { msg ->
        val hints = remember(msg.id) { runCatching { MpesaParser.hints(msg.body) }.getOrNull() }
        AddEntryDialog(
            prefill = EntryPrefill(
                reference = hints?.reference,
                amountText = hints?.amountMinor?.let { String.format(Locale.US, "%d.%02d", it / 100, it % 100) } ?: "",
                timestamp = hints?.timestamp ?: msg.receivedAt,
                balanceMinor = hints?.balanceMinor,
                feeMinor = hints?.feeMinor ?: 0L,
                message = msg.body
            ),
            onSaved = { scope.launch { db.unread().markHandled(msg.id) } },
            onDismiss = { editing = null }
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(16.dp).background(Ink.Raised).padding(24.dp)) {
            Text("UNREAD M-PESA MESSAGES", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Spacer(Modifier.height(12.dp))
            if (open.isEmpty()) {
                Text("Nothing waiting.", style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary)
            } else {
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(open, key = { it.id }) { msg ->
                        HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
                        Column(Modifier.padding(vertical = 14.dp)) {
                            Text(
                                msg.body, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary,
                                maxLines = 3, overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                Text(
                                    "ADD ENTRY", style = MaterialTheme.typography.labelSmall, color = Gold.Main,
                                    modifier = Modifier.clickable { editing = msg }.padding(top = 12.dp, bottom = 4.dp)
                                )
                                Text(
                                    "DISMISS", style = MaterialTheme.typography.labelSmall, color = Ivory.Tertiary,
                                    modifier = Modifier.clickable { scope.launch { db.unread().markHandled(msg.id) } }
                                        .padding(top = 12.dp, bottom = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
            Text(
                "CLOSE", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary,
                modifier = Modifier.align(Alignment.End).clickable(onClick = onDismiss).padding(top = 16.dp)
            )
        }
    }
}
