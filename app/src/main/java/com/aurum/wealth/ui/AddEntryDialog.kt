package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aurum.wealth.capture.matchKey
import com.aurum.wealth.data.Account
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.Categorise
import com.aurum.wealth.data.LedgerEntry
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import java.math.BigDecimal
import kotlinx.coroutines.launch

data class EntryPrefill(
    val reference: String?, val amountText: String, val timestamp: Long,
    val balanceMinor: Long?, val feeMinor: Long, val message: String
)

private fun parseMinor(text: String): Long? = try {
    val v = BigDecimal(text.trim().replace(",", ""))
    if (v.signum() > 0 && v.scale() <= 2) v.movePointRight(2).longValueExact() else null
} catch (e: Exception) {
    null
}

@Composable
fun AddEntryDialog(prefill: EntryPrefill? = null, onSaved: () -> Unit = {}, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val options = rememberCategoryOptions(db)
    var outgoing by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf(prefill?.amountText ?: "") }
    var who by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    val minor = parseMinor(amount)
    val canSave = minor != null && who.isNotBlank()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp).background(Ink.Raised).padding(24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(if (prefill == null) "NEW ENTRY" else "ADD FROM MESSAGE", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            if (prefill != null) {
                Spacer(Modifier.height(12.dp))
                Text(prefill.message, style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary)
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Toggle("Out", outgoing) { outgoing = true }
                Toggle("In", !outgoing) { outgoing = false }
            }
            Spacer(Modifier.height(24.dp))
            AurumField("Amount (KES)", amount, KeyboardType.Decimal) { amount = it }
            Spacer(Modifier.height(20.dp))
            AurumField("Who or what", who, KeyboardType.Text) { who = it }
            Spacer(Modifier.height(24.dp))
            CategoryPicker(category, options) { category = it }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    "CANCEL", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(16.dp)
                )
                Text(
                    "SAVE", style = MaterialTheme.typography.labelSmall,
                    color = if (canSave) Gold.Main else Ivory.Tertiary,
                    modifier = Modifier.clickable(enabled = canSave) {
                        scope.launch {
                            val m = minor ?: return@launch
                            val signed = if (outgoing) -m else m
                            val name = who.trim()
                            val accountId = if (prefill != null) {
                                db.accounts().idByName("M-Pesa") ?: db.accounts().insert(Account(name = "M-Pesa", type = "mobile_money"))
                            } else {
                                db.accounts().firstId() ?: db.accounts().insert(Account(name = "Cash", type = "cash"))
                            }
                            val chosen = category.trim()
                            val auto = if (chosen.isBlank()) db.rules().find(matchKey(name, signed)) else null
                            val entry = LedgerEntry(
                                accountId = accountId,
                                timestamp = prefill?.timestamp ?: System.currentTimeMillis(),
                                amountMinor = signed,
                                counterparty = name,
                                category = chosen.ifBlank { auto ?: "Uncategorised" },
                                source = if (prefill != null) "mpesa-manual" else "manual",
                                reference = prefill?.reference,
                                balanceMinor = prefill?.balanceMinor
                            )
                            val rowId = db.ledger().insertIgnore(entry)
                            if (rowId > 0 && chosen.isNotBlank()) {
                                Categorise.assign(db, entry.copy(id = rowId), chosen, true)
                            }
                            if (prefill != null && prefill.feeMinor > 0 && prefill.reference != null) {
                                db.ledger().insertIgnore(
                                    LedgerEntry(
                                        accountId = accountId, timestamp = prefill.timestamp,
                                        amountMinor = -prefill.feeMinor, counterparty = "M-Pesa fee",
                                        category = "Fees", source = "mpesa-manual",
                                        reference = "${prefill.reference}-FEE"
                                    )
                                )
                            }
                            onSaved()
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