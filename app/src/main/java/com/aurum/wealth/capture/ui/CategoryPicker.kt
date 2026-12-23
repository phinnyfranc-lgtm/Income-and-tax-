package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import com.aurum.wealth.Money
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.Categorise
import com.aurum.wealth.data.DEFAULT_CATEGORIES
import com.aurum.wealth.data.LedgerEntry
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import kotlinx.coroutines.launch

@Composable
fun rememberCategoryOptions(db: AurumDatabase): List<String> {
    val used by remember { db.ledger().observeCategories() }.collectAsState(initial = emptyList())
    return remember(used) { (DEFAULT_CATEGORIES + used).filter { it != "Uncategorised" }.distinct() }
}

@Composable
fun CategoryPicker(selected: String, options: List<String>, onSelect: (String) -> Unit) {
    var custom by remember { mutableStateOf("") }
    Column {
        Text("CATEGORY", style = MaterialTheme.typography.labelSmall, color = Ivory.Tertiary)
        Spacer(Modifier.height(8.dp))
        options.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { name ->
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected == name) Gold.Main else Ivory.Secondary,
                        modifier = Modifier.weight(1f).clickable { custom = ""; onSelect(name) }.padding(vertical = 8.dp)
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        AurumField("Or type a new category", custom, KeyboardType.Text) { custom = it; onSelect(it) }
    }
}

@Composable
internal fun AurumField(label: String, value: String, keyboard: KeyboardType, onChange: (String) -> Unit) {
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

@Composable
fun EditCategoryDialog(entry: LedgerEntry, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val options = rememberCategoryOptions(db)
    var category by remember { mutableStateOf(if (entry.category == "Uncategorised") "" else entry.category) }
    var similar by remember { mutableStateOf(true) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp).background(Ink.Raised).padding(24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("CATEGORISE", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Spacer(Modifier.height(16.dp))
            Text(entry.counterparty, style = MaterialTheme.typography.headlineSmall, color = Ivory.Primary)
            Text(Money(entry.amountMinor).format(), style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
            Spacer(Modifier.height(24.dp))
            CategoryPicker(category, options) { category = it }
            Spacer(Modifier.height(20.dp))
            Text(
                if (similar) "APPLY TO SIMILAR: YES" else "APPLY TO SIMILAR: NO",
                style = MaterialTheme.typography.labelSmall,
                color = Gold.Main,
                modifier = Modifier.clickable { similar = !similar }.padding(vertical = 8.dp)
            )
            Text(
                "Similar means the same name and direction. Past uncategorised entries and future messages follow this choice.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ivory.Tertiary
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    "CANCEL", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(16.dp)
                )
                Text(
                    "SAVE", style = MaterialTheme.typography.labelSmall,
                    color = if (category.isNotBlank()) Gold.Main else Ivory.Tertiary,
                    modifier = Modifier.clickable(enabled = category.isNotBlank()) {
                        scope.launch { Categorise.assign(db, entry, category, similar); onDismiss() }
                    }.padding(16.dp)
                )
            }
        }
    }
}