package io.github.macrotracker

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.LocalDate

@Composable
fun SettingsTab(nav: Nav, padding: PaddingValues) {
    val ctx = LocalContext.current
    val s = Store.data.settings
    var pendingImport by remember { mutableStateOf<AppData?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Store.data.toJson().toString(2).toByteArray()) }
            Toast.makeText(ctx, "Exported", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            pendingImport = parseAppData(JSONObject(text))
        } catch (e: Exception) {
            Toast.makeText(ctx, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    LazyColumn(contentPadding = padding) {
        item { TargetsEditor(s) }
        item {
            HorizontalDivider(Modifier.padding(top = 16.dp))
            SectionLabel("Units")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !s.useKj, onClick = { Store.update { it.copy(settings = s.copy(useKj = false)) } }, label = { Text("kcal") })
                FilterChip(selected = s.useKj, onClick = { Store.update { it.copy(settings = s.copy(useKj = true)) } }, label = { Text("kJ") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !s.useLb, onClick = { Store.update { it.copy(settings = s.copy(useLb = false)) } }, label = { Text("Kilograms") })
                FilterChip(selected = s.useLb, onClick = { Store.update { it.copy(settings = s.copy(useLb = true)) } }, label = { Text("Pounds") })
            }
            Hint("Everything is stored in kcal and kg, and shown in the units you pick. Food amounts are always in grams.")
            HorizontalDivider(Modifier.padding(top = 16.dp))
            SectionLabel("Your data")
            Text(
                "This app has no internet permission, no accounts, no analytics and is excluded from Google backup. " +
                    "Your data lives only in this app on this phone. Export a backup file to keep a copy or move it to another phone.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.padding(6.dp))
            WideOutlinedButton("Export backup (JSON)") { exportLauncher.launch("macros-${LocalDate.now()}.json") }
            WideOutlinedButton("Import backup") { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
            val d = Store.data
            Hint("${d.log.map { it.date }.distinct().size} days logged · ${d.foods.count { !it.isRecipe }} foods · ${d.foods.count { it.isRecipe }} recipes · ${d.weights.size} weigh-ins")
            HorizontalDivider(Modifier.padding(top = 16.dp))
            WideOutlinedButton("About and food data source") { nav.go(Screen.About) }
        }
    }

    pendingImport?.let { imported ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Replace all data?") },
            text = { Text("The backup has ${imported.log.size} diary entries and ${imported.foods.size} foods and recipes. Everything currently in the app will be replaced.") },
            confirmButton = {
                TextButton(onClick = { Store.replaceAll(imported); pendingImport = null; Toast.makeText(ctx, "Imported", Toast.LENGTH_SHORT).show() }) {
                    Text("Replace", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TargetsEditor(s: Settings) {
    val t = s.targets
    val kj = s.useKj
    var energy by remember(t, kj) { mutableStateOf(fmtEnergy(t.kcal, kj)) }
    var p by remember(t) { mutableStateOf(fmtNum(t.protein, 0)) }
    var c by remember(t) { mutableStateOf(fmtNum(t.carbs, 0)) }
    var f by remember(t) { mutableStateOf(fmtNum(t.fat, 0)) }
    val new = Targets(
        parseNum(energy)?.let { displayToKcal(it, kj) } ?: t.kcal,
        parseNum(p) ?: t.protein, parseNum(c) ?: t.carbs, parseNum(f) ?: t.fat,
    )
    val fromMacros = new.protein * 4 + new.carbs * 4 + new.fat * 9
    Column {
        SectionLabel("Daily targets")
        NumberField(energy, { energy = it }, "Energy", Modifier.fillMaxWidth(), energyUnit(kj))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NumberField(p, { p = it }, "Protein", Modifier.weight(1f), "g")
            NumberField(c, { c = it }, "Carbs", Modifier.weight(1f), "g")
            NumberField(f, { f = it }, "Fat", Modifier.weight(1f), "g")
        }
        Hint("Your macros add up to ${fmtEnergy(fromMacros, kj)} ${energyUnit(kj)} (4 kcal per g of protein and carbs, 9 per g of fat).")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Button(enabled = new != t, onClick = { Store.update { it.copy(settings = s.copy(targets = new)) } }) { Text("Save targets") }
            TextButton(onClick = { energy = fmtEnergy(fromMacros, kj) }) { Text("Use macro total") }
        }
    }
}

@Composable
fun AboutScreen(nav: Nav) {
    Scaffold(topBar = { BackTopBar("About", nav) }) { pad ->
        Column(Modifier.padding(screenPadding(pad)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Macro Tracker 0.1.0", style = MaterialTheme.typography.titleLarge)
            Text("A private, offline calorie and macro tracker. Free software under the MIT License.")
            SectionLabel("Privacy")
            Text(
                "No internet permission, so nothing can leave the phone. No accounts, ads, analytics or crash reporting. " +
                    "Data is excluded from Google backup and device transfer. The camera is used only while you scan a barcode, " +
                    "and barcodes are decoded on the phone and looked up only in your own saved foods."
            )
            SectionLabel("Food data")
            Text(
                "The built-in food list comes from USDA FoodData Central (SR Legacy, April 2018, and Foundation Foods, October 2026), " +
                    "trimmed to energy, protein, carbohydrate, fat, fibre and common serving sizes per 100 g."
            )
            Text(
                "Source: U.S. Department of Agriculture, Agricultural Research Service. FoodData Central. fdc.nal.usda.gov. " +
                    "FoodData Central data are in the public domain and published under CC0 1.0 Universal.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Hint("Values are averages and can differ from the label on a product. For packaged foods, scan the barcode and enter the label once.")
            SectionLabel("Open source parts")
            Text("AndroidX, Jetpack Compose and CameraX (Apache 2.0), ZXing barcode decoder (Apache 2.0), Kotlin (Apache 2.0).")
        }
    }
}
