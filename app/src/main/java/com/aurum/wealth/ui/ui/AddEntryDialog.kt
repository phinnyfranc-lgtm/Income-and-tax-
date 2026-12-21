package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aurum.wealth.data.Account
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.LedgerEntry
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import java.math.BigDecimal
import kotlinx.coroutines.launch

private val categories = listOf(
    "Food", "Transport", "Housing", "Utilities", "Education",
    "Dining", "Insurance", "Income", "Other"
)

private fun parseMinor(text: String): Long? = try {
    val v = BigDecimal(text.trim().replace(",", ""))
    if (v.signum() > 0 && v.scale() <= 2) v.movePointRight(2).longValueExact() else null
} catch (e: Exception) {
    null
}

@Composable
fun AddEntryDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    var outgoing by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf("") }
    var who by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    val minor = parseMinor(amount)
    val canSave = minor != null && who.isNotBlank()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(16.dp).background(Ink.Raised).padding(24.dp)) {
            Text("NEW ENTRY", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Toggle("Out", outgoing) { outgoing = true }
                Toggle("In", !outgoing) { outgoing = false }
            }
            Spacer(Modifier.height(24.dp))
            Field("Amount (KES)", amount, KeyboardType.Decimal) { amount = it }
            Spacer(Modifier.height(20.dp))
            Field("Who or what", who, KeyboardType.Text) { who = it }
            Spacer(Modifier.height(24.dp))
            Text("CATEGORY", style = MaterialTheme.typography.labelSmall, color = Ivory.Tertiary)
            Spacer(Modifier.height(8.dp))
            categories.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { name ->
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (category == name) Gold.Main else Ivory.Secondary,
                            modifier = Modifier.weight(1f)
                                .clickable { category = if (category == name) "" else name }
                                .padding(vertical = 8.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    "CANCEL",
                    style = MaterialTheme.typography.labelSmall,
                    color = Ivory.Secondary,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(16.dp)
                )
                Text(
                    "SAVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (canSave) Gold.Main else Ivory.Tertiary,
                    modifier = Modifier.clickable(enabled = canSave) {
                        scope.launch {
                            val m = minor ?: return@launch
                            val accountId = db.accounts().firstId()
                                ?: db.accounts().insert(Account(name = "Cash", type = "cash"))
                            db.ledger().insert(
                                LedgerEntry(
                                    accountId = accountId,
                                    timestamp = System.currentTimeMillis(),
                                    amountMinor = if (outgoing) -m else m,
                                    counterparty = who.trim(),
                                    category = category.ifBlank { if (outgoing) "Uncategorised" else "Income" },
                                    source = "manual"
                                )
                            )
                            onDismiss()
                        }
                    }.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun Toggle(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = if (selected) Gold.Main else Ivory.Tertiary,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 8.dp)
    )
}

@Composable
private fun Field(label: String, value: String, keyboard: KeyboardType, onChange: (String) -> Unit) {
    Column {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Ivory.Tertiary)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ivory.Primary),
            cursorBrush = SolidColor(Gold.Main),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
        )
        HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
    }
}