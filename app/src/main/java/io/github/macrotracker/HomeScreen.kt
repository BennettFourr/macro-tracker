@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.macrotracker

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val tabs = listOf(
    "Diary" to Icons.Default.Book,
    "History" to Icons.Default.BarChart,
    "Foods" to Icons.Default.Restaurant,
    "Settings" to Icons.Default.Settings,
)

@Composable
fun HomeScreen(nav: Nav, tab: Int, onTab: (Int) -> Unit, date: String, onDate: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var newFoodMenu by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (tab == 0) "Macro Tracker" else tabs[tab].first) },
                actions = {
                    if (tab == 0) Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Diary options") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Copy all of the previous day") }, onClick = {
                                menu = false
                                val n = Store.copyMeal(shiftDate(date, -1), date, null)
                                Toast.makeText(ctx, if (n == 0) "Nothing logged the day before" else "Copied $n items", Toast.LENGTH_SHORT).show()
                            })
                            if (date != today()) DropdownMenuItem(text = { Text("Go to today") }, onClick = { menu = false; onDate(today()) })
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(selected = tab == i, onClick = { onTab(i) }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        },
        floatingActionButton = {
            when (tab) {
                0 -> FloatingActionButton(onClick = { nav.go(Screen.AddFood(date, mealForNow())) }) { Icon(Icons.Default.Add, "Add food") }
                2 -> Box {
                    FloatingActionButton(onClick = { newFoodMenu = true }) { Icon(Icons.Default.Add, "New food or recipe") }
                    DropdownMenu(expanded = newFoodMenu, onDismissRequest = { newFoodMenu = false }) {
                        DropdownMenuItem(text = { Text("New food") }, onClick = { newFoodMenu = false; nav.go(Screen.EditFood(null)) })
                        DropdownMenuItem(text = { Text("New recipe") }, onClick = { newFoodMenu = false; nav.go(Screen.EditRecipe(null)) })
                    }
                }
                else -> {}
            }
        },
    ) { pad ->
        val padding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 88.dp)
        when (tab) {
            0 -> DiaryTab(nav, padding, date, onDate)
            1 -> HistoryTab(padding)
            2 -> FoodsTab(nav, padding)
            else -> SettingsTab(nav, padding)
        }
    }
}

fun mealForNow(): Int = when (LocalTime.now().hour) {
    in 4..10 -> 0
    in 11..15 -> 1
    in 16..21 -> 2
    else -> 3
}

fun fmtDay(date: String): String {
    if (date == today()) return "Today"
    if (date == shiftDate(today(), -1)) return "Yesterday"
    if (date == shiftDate(today(), 1)) return "Tomorrow"
    return LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault()))
}

// ---------- Diary ----------

@Composable
private fun DiaryTab(nav: Nav, padding: PaddingValues, date: String, onDate: (String) -> Unit) {
    val s = Store.data.settings
    val entries = Store.entries(date)
    val total = entries.map { it.macros }.sum()
    var quickAdd by remember { mutableStateOf<Pair<Int, LogEntry?>?>(null) }

    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onDate(shiftDate(date, -1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous day") }
                Text(
                    fmtDay(date), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clickable { onDate(today()) },
                )
                IconButton(onClick = { onDate(shiftDate(date, 1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day") }
            }
        }
        item { SummaryCard(total, s) }
        MEALS.forEachIndexed { meal, mealName ->
            item(key = "meal_$meal") {
                MealCard(
                    nav, date, meal, mealName, entries.filter { it.meal == meal }, s.useKj,
                    onQuickAdd = { quickAdd = meal to null },
                    onEditQuick = { quickAdd = meal to it },
                )
            }
        }
    }
    quickAdd?.let { (meal, entry) -> QuickAddDialog(date, meal, entry, onDismiss = { quickAdd = null }) }
}

@Composable
private fun SummaryCard(total: Macros, s: Settings) {
    val t = s.targets
    val colors = macroColors()
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CalorieRing(total.kcal, t.kcal, s.useKj)
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MacroBar("Protein", total.protein, t.protein, colors[0])
                MacroBar("Carbs", total.carbs, t.carbs, colors[1])
                MacroBar("Fat", total.fat, t.fat, colors[2])
                Hint("Fibre ${fmtNum(total.fibre)} g")
            }
        }
    }
}

@Composable
fun CalorieRing(kcal: Double, target: Double, kj: Boolean) {
    // A tint of the ring colour, so the track shows on any card background.
    val track = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    val over = kcal > target
    val arc = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val frac = if (target <= 0) 0f else (kcal / target).toFloat().coerceIn(0f, 1f)
    Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(120.dp).padding(6.dp)) {
            val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            drawArc(track, 0f, 360f, false, style = stroke)
            if (frac > 0) drawArc(arc, -90f, 360f * frac, false, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val left = target - kcal
            Text(fmtEnergy(kotlin.math.abs(left), kj), style = MaterialTheme.typography.titleLarge)
            Text(if (left >= 0) "${energyUnit(kj)} left" else "${energyUnit(kj)} over", style = MaterialTheme.typography.labelSmall,
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${fmtEnergy(kcal, kj)} eaten", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MealCard(
    nav: Nav, date: String, meal: Int, mealName: String, entries: List<LogEntry>, kj: Boolean,
    onQuickAdd: () -> Unit, onEditQuick: (LogEntry) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val total = entries.map { it.macros }.sum()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(mealName, style = MaterialTheme.typography.titleMedium)
                    if (entries.isNotEmpty()) Hint("${fmtEnergy(total.kcal, kj)} ${energyUnit(kj)} · ${macroLine(total)}")
                }
                IconButton(onClick = { nav.go(Screen.AddFood(date, meal)) }) { Icon(Icons.Default.Add, "Add to $mealName") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "$mealName options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Quick add calories") }, onClick = { menu = false; onQuickAdd() })
                        DropdownMenuItem(text = { Text("Copy from previous day") }, onClick = {
                            menu = false
                            val n = Store.copyMeal(shiftDate(date, -1), date, meal)
                            Toast.makeText(ctx, if (n == 0) "No ${mealName.lowercase()} logged the day before" else "Copied $n items", Toast.LENGTH_SHORT).show()
                        })
                        if (entries.isNotEmpty()) DropdownMenuItem(text = { Text("Clear $mealName") }, onClick = {
                            menu = false
                            val ids = entries.map { it.id }.toSet()
                            Store.update { d -> d.copy(log = d.log.filter { it.id !in ids }) }
                        })
                    }
                }
            }
            entries.forEach { e ->
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text(e.name, maxLines = 2) },
                    supportingContent = { Text(entryAmount(e) + macroLine(e.macros)) },
                    trailingContent = { Text(fmtEnergy(e.macros.kcal, kj), style = MaterialTheme.typography.titleSmall) },
                    modifier = Modifier.clickable {
                        if (e.foodId != null && Store.food(e.foodId) != null) nav.go(Screen.Amount(e.foodId, date, meal, e.id))
                        else onEditQuick(e)
                    },
                )
            }
        }
    }
}

fun entryAmount(e: LogEntry): String = when {
    e.foodId == null -> ""
    e.unit == "g" -> "${fmtNum(e.grams)} g · "
    else -> "${fmtNum(e.qty, 2)} × ${e.unit} · "
}

@Composable
fun QuickAddDialog(date: String, initialMeal: Int, entry: LogEntry?, onDismiss: () -> Unit, onSaved: () -> Unit = onDismiss) {
    val kj = Store.data.settings.useKj
    var meal by remember { mutableStateOf(initialMeal) }
    var name by remember { mutableStateOf(entry?.name ?: "") }
    var energy by remember { mutableStateOf(entry?.let { fmtEnergy(it.macros.kcal, kj) } ?: "") }
    var p by remember { mutableStateOf(entry?.let { fmtNum(it.macros.protein) } ?: "") }
    var c by remember { mutableStateOf(entry?.let { fmtNum(it.macros.carbs) } ?: "") }
    var f by remember { mutableStateOf(entry?.let { fmtNum(it.macros.fat) } ?: "") }
    val pv = parseNum(p) ?: 0.0
    val cv = parseNum(c) ?: 0.0
    val fv = parseNum(f) ?: 0.0
    // If energy is left empty, work it out from the macros (4/4/9 kcal per gram).
    val kcal = parseNum(energy)?.let { displayToKcal(it, kj) } ?: (pv * 4 + cv * 4 + fv * 9)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (entry == null) "Quick add" else "Edit quick add") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name (optional)") }, singleLine = true)
                NumberField(energy, { energy = it }, "Energy", suffix = energyUnit(kj))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumberField(p, { p = it }, "Protein", Modifier.weight(1f), "g")
                    NumberField(c, { c = it }, "Carbs", Modifier.weight(1f), "g")
                    NumberField(f, { f = it }, "Fat", Modifier.weight(1f), "g")
                }
                if (energy.isBlank()) Hint("Energy left empty: ${fmtEnergy(kcal, kj)} ${energyUnit(kj)} from the macros.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MEALS.forEachIndexed { i, m -> FilterChip(selected = meal == i, onClick = { meal = i }, label = { Text(m) }) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = kcal > 0 || pv + cv + fv > 0, onClick = {
                Store.quickAdd(date, meal, name.trim(), Macros(kcal, pv, cv, fv), entry?.id)
                onSaved()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (entry != null) TextButton(onClick = { Store.deleteEntry(entry.id); onDismiss() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

// ---------- Foods tab: your own foods and recipes ----------

@Composable
private fun FoodsTab(nav: Nav, padding: PaddingValues) {
    var query by remember { mutableStateOf("") }
    val kj = Store.data.settings.useKj
    val mine = Store.data.foods.filter { query.isBlank() || it.name.contains(query.trim(), true) }.sortedBy { it.name.lowercase() }
    val recipes = mine.filter { it.isRecipe }
    val foods = mine.filter { !it.isRecipe }
    LazyColumn(contentPadding = padding) {
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text("Search your foods") },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            Hint("Foods you create and recipes you build. Scanned barcodes are saved on the food they belong to.")
        }
        item { SectionLabel("Recipes") }
        if (recipes.isEmpty()) item { Hint("No recipes yet. Use + to combine several foods into one.") }
        items(recipes, key = { it.id }) { f ->
            ListItem(
                headlineContent = { Text(f.name) },
                supportingContent = { Text("${f.ingredients!!.size} ingredients · ${f.servings} serving${if (f.servings == 1) "" else "s"}") },
                modifier = Modifier.clickable { nav.go(Screen.EditRecipe(f.id)) },
            )
        }
        item { SectionLabel("Foods") }
        if (foods.isEmpty()) item { Hint("No foods of your own yet. Use + or scan a barcode from the diary.") }
        items(foods, key = { it.id }) { f ->
            ListItem(
                headlineContent = { Text(f.name) },
                supportingContent = { Text(foodSubtitle(f, kj) + if (f.barcode != null) " · barcode" else "") },
                modifier = Modifier.clickable { nav.go(Screen.EditFood(f.id)) },
            )
        }
    }
}

/** "250 kcal per 1 bar (50 g)" or "89 kcal per 100 g". */
fun foodSubtitle(f: Food, kj: Boolean): String {
    val p = f.portions.firstOrNull()
    return if (p != null) "${fmtEnergy(f.macrosFor(p.grams).kcal, kj)} ${energyUnit(kj)} per ${p.label} (${fmtNum(p.grams)} g)"
    else "${fmtEnergy(f.per100.kcal, kj)} ${energyUnit(kj)} per 100 g"
}
