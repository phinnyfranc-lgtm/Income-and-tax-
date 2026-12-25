package com.aurum.wealth.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aurum.wealth.LockGuard
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.Backup
import com.aurum.wealth.data.PlanSettings
import com.aurum.wealth.data.RatesFeed
import com.aurum.wealth.engine.BackupCrypto
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun csvCell(s: String) = "\"" + s.replace("\"", "\"\"").let { if (it.startsWith("=") || it.startsWith("+") || it.startsWith("-") || it.startsWith("@")) "'$it" else it } + "\""

@Composable
fun VaultScreen() {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    var passphrase by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    var showAssumptions by remember { mutableStateOf(false) }
    var ratesStatus by remember { mutableStateOf(RatesFeed.status(context)) }
    val strong = passphrase.length >= 8

    fun run(done: String, work: suspend () -> Unit) {
        scope.launch {
            status = "Working"
            status = try {
                withContext(Dispatchers.IO) { work() }
                done
            } catch (e: javax.crypto.AEADBadTagException) {
                "Wrong passphrase, or the file was altered."
            } catch (e: Exception) {
                "Failed: ${e.message}"
            }
        }
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) run("Backup saved. Keep the passphrase: without it the file cannot be opened.") {
            val bytes = BackupCrypto.encrypt(Backup.export(context, db).toByteArray(), passphrase.toCharArray())
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        confirmRestore = false
        if (uri != null) run("Restored. Close and reopen the app.") {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            Backup.restore(context, db, String(BackupCrypto.decrypt(bytes, passphrase.toCharArray())))
        }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) run("Ledger exported. This file is not encrypted.") {
            val rows = db.ledger().observeAll().first().filter { it.source != "sample" }
            context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { out ->
                out.appendLine("date,counterparty,category,amount,reference")
                rows.forEach { e ->
                    val date = Instant.ofEpochMilli(e.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
                    out.appendLine("$date,${csvCell(e.counterparty)},${csvCell(e.category)},${BigDecimal.valueOf(e.amountMinor, 2)},${e.reference.orEmpty()}")
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(40.dp))
        Label("SECURITY")
        Body("Opens with your fingerprint or screen lock, and locks again after 30 seconds away. The database is encrypted with a key held by this phone. Screenshots are blocked.")
        Spacer(Modifier.height(24.dp))
        Rule()
        Spacer(Modifier.height(16.dp))
        Label("BACKUP")
        Body("Android backup is off, so this file is the only way to move your records to another phone.")
        BasicTextField(
            value = passphrase, onValueChange = { passphrase = it }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ivory.Primary),
            cursorBrush = SolidColor(Gold.Main),
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            decorationBox = { field -> Box { if (passphrase.isEmpty()) Body("Passphrase, at least 8 characters"); field() } }
        )
        Rule()
        Link("SAVE ENCRYPTED BACKUP", strong) {
            if (strong) { LockGuard.allowPicker(); export.launch("aurum-${LocalDate.now()}.aurum") }
        }
        Link(if (confirmRestore) "TAP AGAIN TO REPLACE EVERYTHING" else "RESTORE FROM BACKUP", strong) {
            if (!strong) return@Link
            if (!confirmRestore) confirmRestore = true else { LockGuard.allowPicker(); restore.launch(arrayOf("*/*")) }
        }
        Link("EXPORT LEDGER AS CSV (NOT ENCRYPTED)") { LockGuard.allowPicker(); csv.launch("aurum-ledger-${LocalDate.now()}.csv") }
        status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Signal.Watch) }
        Spacer(Modifier.height(24.dp))
        Rule()
        Spacer(Modifier.height(16.dp))
        Label("RATES AND PRIVACY")
        Body(ratesStatus)
        Body("The only thing this app fetches is the Central Bank rates page. Nothing about you is sent.")
        Link("CHECK RATES NOW") {
            scope.launch { ratesStatus = "Checking"; RatesFeed.refresh(context, force = true); ratesStatus = RatesFeed.status(context) }
        }
        Link("ASSUMPTIONS") { showAssumptions = true }
        Spacer(Modifier.height(24.dp))
    }
    if (showAssumptions) AssumptionsDialog(PlanSettings.load(context)) { showAssumptions = false }
}
