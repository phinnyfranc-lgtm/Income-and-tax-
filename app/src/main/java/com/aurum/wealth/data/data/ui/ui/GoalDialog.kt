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
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.Goal
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private fun minorOrNull(text: String, allowBlank: Boolean): Long? {
    if (text.isBlank()) return if (allowBlank) 0L else null
    return try {
        val v = BigDecimal(text.trim().replace(",", ""))
        if (v.signum() >= 0 && v.scale() <= 2) v.movePointRight(2).longValueExact() else null
    } catch (e: Exception) {
        null
    }
}

private val monthInput = DateTimeFormatter.ofPattern("M/yyyy")

@Composable
fun GoalDialog(existing: Goal?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var date by remember {
        mutableStateOf(existing?.let { LocalDate.ofEpochDay(it.targetEpochDay).let { d -> "${d.monthValue}/${d.year}" } } ?: "")
    }
    var cost by remember { mutableStateOf(existing?.let { String.format(Locale.US, "%d.%02d", it.costTodayMinor / 100, it.costTodayMinor % 100) } ?: "") }
    var saved by remember { mutableStateOf(existing?.let { String.format(Locale.US, "%d.%02d", it.savedMinor / 100, it.savedMinor % 100) } ?: "") }
    var monthly by remember { mutableStateOf(existing?.let { String.format(Locale.US, "%d.%02d", it.monthlyMinor / 100, it.monthlyMinor % 100) } ?: "") }
    var inflation by remember { mutableStateOf(existing?.goalInflation?.let { String.format(Locale.US, "%.1f", it * 100) } ?: "") }

    val target = runCatching { YearMonth.parse(date.trim(), monthInput) }.getOrNull()
    val costMinor = minorOrNull(cost, allowBlank = false)
    val savedMinor = minorOrNull(saved, allowBlank = true)
    val monthlyMinor = minorOrNull(monthly, allowBlank = true)
    val inflationValue = if (inflation.isBlank()) null else inflation.trim().toDoubleOrNull()?.div(100)
    val inflationOk = inflation.isBlank() || inflationValue != null
    val canSave = name.isNotBlank() && target != null && costMinor != null && costMinor > 0 &&
            savedMinor != null && monthlyMinor != null && inflationOk

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp).background(Ink.Raised).padding(24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(if (existing == null) "NEW GOAL" else "EDIT GOAL", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Spacer(Modifier.height(20.dp))
            AurumField("Name, for example School fees", name, KeyboardType.Text) { name = it }
            Spacer(Modifier.height(16.dp))
            AurumField("Needed by (month/year, for example 9/2028)", date, KeyboardType.Text) { date = it }
            Spacer(Modifier.height(16.dp))
            AurumField("Cost in today's money (KES)", cost, KeyboardType.Decimal) { cost = it }
            Spacer(Modifier.height(16.dp))
            AurumField("Already set aside (KES)", saved, KeyboardType.Decimal) { saved = it }
            Spacer(Modifier.height(16.dp))
            AurumField("Putting in each month (KES)", monthly, KeyboardType.Decimal) { monthly = it }
            Spacer(Modifier.height(16.dp))
            AurumField("This cost's own yearly price rise % (blank uses national inflation)", inflation, KeyboardType.Decimal) { inflation = it }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (existing != null) {
                    Text(
                        "DELETE", style = MaterialTheme.typography.labelSmall, color = Signal.Negative,
                        modifier = Modifier.clickable { scope.launch { db.goals().delete(existing); onDismiss() } }.padding(16.dp)
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                Row {
                    Text(
                        "CANCEL", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary,
                        modifier = Modifier.clickable(onClick = onDismiss).padding(16.dp)
                    )
                    Text(
                        "SAVE", style = MaterialTheme.typography.labelSmall,
                        color = if (canSave) Gold.Main else Ivory.Tertiary,
                        modifier = Modifier.clickable(enabled = canSave) {
                            scope.launch {
                                val goal = Goal(
                                    id = existing?.id ?: 0, name = name.trim(),
                                    targetEpochDay = target!!.atDay(1).toEpochDay(),
                                    costTodayMinor = costMinor!!, goalInflation = inflationValue,
                                    savedMinor = savedMinor!!, monthlyMinor = monthlyMinor!!
                                )
                                if (existing == null) db.goals().insert(goal) else db.goals().update(goal)
                                onDismiss()
                            }
                        }.padding(16.dp)
                    )
                }
            }
        }
    }
}