@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.macrotracker

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun BackTopBar(title: String, nav: Nav, onBack: () -> Unit = { nav.back() }, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        actions = { actions() },
    )
}

fun screenPadding(pad: PaddingValues) =
    PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 24.dp)

// ---------- Add food: search, recent, favourites ----------

@Composable
fun AddFoodScreen(nav: Nav, date: String, meal: Int) {
    var quickAdd by remember { mutableStateOf(false) }
    Scaffold(topBar = {
        BackTopBar("Add to ${MEALS[meal]}", nav) {
            IconButton(onClick = { nav.go(Screen.Scan(date, meal)) }) { Icon(Icons.Default.QrCodeScanner, "Scan barcode") }
        }
    }) { pad ->
        FoodPicker(
            padding = screenPadding(pad),
            header = {
                Hint(fmtDay(date))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                    AssistChip(onClick = { nav.go(Screen.Scan(date, meal)) }, label = { Text("Scan") },
                        leadingIcon = { Icon(Icons.Default.QrCodeScanner, null) })
                    AssistChip(onClick = { quickAdd = true }, label = { Text("Quick add") },
                        leadingIcon = { Icon(Icons.Default.Bolt, null) })
                    AssistChip(onClick = { nav.go(Screen.EditFood(null, logDate = date, logMeal = meal)) }, label = { Text("New food") },
                        leadingIcon = { Icon(Icons.Default.Edit, null) })
                }
            },
        ) { food -> nav.go(Screen.Amount(food.id, date, meal)) }
    }
    if (quickAdd) QuickAddDialog(date, meal, null, onDismiss = { quickAdd = false }, onSaved = { quickAdd = false; nav.back() })
}

/** Search box plus results. With an empty query it shows recent foods, favourites and your own foods. */
@Composable
fun FoodPicker(padding: PaddingValues, exclude: String? = null, header: @Composable () -> Unit = {}, onPick: (Food) -> Unit) {
    var query by remember { mutableStateOf("") }
    var list by remember { mutableStateOf(0) } // 0 recent, 1 favourites, 2 mine
    val kj = Store.data.settings.useKj
    val q = query.trim()
    val dbFoods = FoodDb.foods
    val results = remember(q, dbFoods, Store.data.foods) {
        if (q.isEmpty()) emptyList()
        else {
            val words = q.lowercase().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
            val mine = Store.data.foods.filter { f -> words.all { f.name.lowercase().contains(it) } }
            mine + FoodDb.search(q)
        }
    }
    val shown = (if (q.isNotEmpty()) results else when (list) {
        0 -> Store.recentFoods()
        1 -> Store.data.favorites.mapNotNull { Store.food(it) }.sortedBy { it.name.lowercase() }
        else -> Store.data.foods.sortedBy { it.name.lowercase() }
    }).filter { it.id != exclude }

    LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
        item {
            header()
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Clear") } },
                placeholder = { Text("Search foods") },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
            if (q.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Recent", "Favourites", "My foods").forEachIndexed { i, label ->
                    FilterChip(selected = list == i, onClick = { list = i }, label = { Text(label) })
                }
            }
            if (q.isNotEmpty() && !FoodDb.loaded) Row(Modifier.padding(16.dp)) { CircularProgressIndicator() }
        }
        if (shown.isEmpty()) item {
            EmptyHint(
                when {
                    q.isNotEmpty() -> "No foods match “$q”. Try fewer or different words, or make a new food."
                    list == 0 -> "Foods you log show up here."
                    list == 1 -> "Tap the star on a food to keep it here."
                    else -> "Foods you create or scan show up here."
                }
            )
        }
        items(shown, key = { it.id }) { f ->
            ListItem(
                headlineContent = { Text(f.name, maxLines = 2) },
                supportingContent = {
                    val tag = when {
                        f.isRecipe -> "Recipe · "
                        !f.isBundled -> "My food · "
                        else -> ""
                    }
                    Text(tag + foodSubtitle(f, kj) + " · " + macroLine(f.portions.firstOrNull()?.let { f.macrosFor(it.grams) } ?: f.per100))
                },
                trailingContent = { if (Store.isFavorite(f.id)) Icon(Icons.Default.Star, "Favourite") },
                modifier = Modifier.clickable { onPick(f) },
            )
            HorizontalDivider()
        }
    }
}

// ---------- Choosing an amount ----------

class AmountState(food: Food, unit: String, qty: String) {
    var unit by mutableStateOf(unit)
    var qty by mutableStateOf(qty)
    val units: List<Portion> = food.portions
    val grams: Double?
        get() {
            val n = parseNum(qty) ?: return null
            if (n <= 0) return null
            return if (unit == "g") n else units.firstOrNull { it.label == unit }?.grams?.times(n)
        }
}

@Composable
fun rememberAmountState(food: Food, entry: LogEntry?): AmountState = remember(food.id, entry?.id) {
    val last = entry ?: Store.data.log.filter { it.foodId == food.id }.maxByOrNull { it.time }
    when {
        last != null && (last.unit == "g" || food.portions.any { it.label == last.unit }) ->
            AmountState(food, last.unit, fmtNum(if (last.unit == "g") last.grams else last.qty, 2))
        food.portions.isNotEmpty() -> AmountState(food, food.portions[0].label, "1")
        else -> AmountState(food, "g", "100")
    }
}

@Composable
fun AmountInput(state: AmountState) {
    Column {
        NumberField(
            state.qty, { state.qty = it }, if (state.unit == "g") "Grams" else "Number of servings",
            Modifier.fillMaxWidth(), suffix = if (state.unit == "g") "g" else "×",
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = state.unit == "g", onClick = {
                if (state.unit != "g") { state.qty = state.grams?.let { fmtNum(it) } ?: "100"; state.unit = "g" }
            }, label = { Text("grams") })
            state.units.forEach { p ->
                FilterChip(selected = state.unit == p.label, onClick = {
                    if (state.unit != p.label) { state.unit = p.label; state.qty = "1" }
                }, label = { Text("${p.label} (${fmtNum(p.grams)} g)", maxLines = 1) })
            }
        }
    }
}

@Composable
fun AmountScreen(nav: Nav, s: Screen.Amount) {
    val food = Store.food(s.foodId)
    if (food == null) {
        Scaffold(topBar = { BackTopBar("Food", nav) }) { pad ->
            Column(Modifier.padding(screenPadding(pad))) {
                if (!FoodDb.loaded) CircularProgressIndicator() else EmptyHint("This food no longer exists.")
            }
        }
        return
    }
    val entry = s.entryId?.let { id -> Store.data.log.firstOrNull { it.id == id } }
    val state = rememberAmountState(food, entry)
    var meal by remember { mutableStateOf(s.meal) }
    val kj = Store.data.settings.useKj
    val grams = state.grams
    val m = food.macrosFor(grams ?: 0.0)
    val fav = Store.isFavorite(food.id)

    Scaffold(topBar = {
        BackTopBar(if (entry == null) "Add food" else "Edit entry", nav) {
            IconButton(onClick = { Store.toggleFavorite(food.id) }) {
                Icon(if (fav) Icons.Default.Star else Icons.Default.StarBorder, if (fav) "Remove from favourites" else "Add to favourites")
            }
            if (!food.isBundled) IconButton(onClick = {
                nav.go(if (food.isRecipe) Screen.EditRecipe(food.id) else Screen.EditFood(food.id))
            }) { Icon(Icons.Default.Edit, "Edit food") }
        }
    }) { pad ->
        Column(Modifier.padding(screenPadding(pad)).verticalScroll(rememberScrollState())) {
            Text(food.name, style = MaterialTheme.typography.titleLarge)
            Hint(
                when {
                    food.isRecipe -> "Recipe"
                    food.isBundled -> "USDA FoodData Central · ${food.category}"
                    else -> "My food" + (food.barcode?.let { " · barcode $it" } ?: "")
                }
            )
            Spacer(Modifier.height(16.dp))
            AmountInput(state)
            Spacer(Modifier.height(16.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(fmtEnergy(m.kcal, kj), style = MaterialTheme.typography.displaySmall)
                        Text(" ${energyUnit(kj)}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
                        Spacer(Modifier.weight(1f))
                        if (grams != null && state.unit != "g") Hint("${fmtNum(grams)} g")
                    }
                    MacroLegend(m, Modifier.padding(top = 8.dp))
                    Hint("Fibre ${fmtNum(m.fibre)} g", Modifier.padding(top = 4.dp))
                }
            }
            SectionLabel("Meal")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MEALS.forEachIndexed { i, name -> FilterChip(selected = meal == i, onClick = { meal = i }, label = { Text(name) }) }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                enabled = grams != null,
                onClick = {
                    Store.logFood(food, s.date, meal, grams!!, state.unit, parseNum(state.qty) ?: 0.0, entry?.id)
                    nav.home()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (entry == null) "Add to ${MEALS[meal]}" else "Save") }
            if (entry != null) TextButton(onClick = { Store.deleteEntry(entry.id); nav.back() }, modifier = Modifier.fillMaxWidth()) {
                Text("Remove from diary", color = MaterialTheme.colorScheme.error)
            }
            SectionLabel("Per 100 g")
            Hint("${fmtEnergy(food.per100.kcal, kj)} ${energyUnit(kj)} · protein ${fmtNum(food.per100.protein)} g · carbs ${fmtNum(food.per100.carbs)} g · fat ${fmtNum(food.per100.fat)} g · fibre ${fmtNum(food.per100.fibre)} g")
        }
    }
}

// ---------- Your own food (also used for a first-time barcode scan) ----------

@Composable
fun FoodEditorScreen(nav: Nav, s: Screen.EditFood) {
    val existing = s.id?.let { id -> Store.data.foods.firstOrNull { it.id == id } }
    val kj = Store.data.settings.useKj
    val serving0 = existing?.portions?.firstOrNull()
    val start = if (existing != null && serving0 != null) existing.macrosFor(serving0.grams) else existing?.per100

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var barcode by remember { mutableStateOf(existing?.barcode ?: s.barcode ?: "") }
    var servingLabel by remember { mutableStateOf(serving0?.label ?: "1 serving") }
    var servingGrams by remember { mutableStateOf(serving0?.grams?.let { fmtNum(it) } ?: "") }
    var perServing by remember { mutableStateOf(existing == null || serving0 != null) }
    var energy by remember { mutableStateOf(start?.let { fmtEnergy(it.kcal, kj) } ?: "") }
    var p by remember { mutableStateOf(start?.let { fmtNum(it.protein) } ?: "") }
    var c by remember { mutableStateOf(start?.let { fmtNum(it.carbs) } ?: "") }
    var f by remember { mutableStateOf(start?.let { fmtNum(it.fat) } ?: "") }
    var fib by remember { mutableStateOf(start?.let { fmtNum(it.fibre) } ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }

    val sg = parseNum(servingGrams)?.takeIf { it > 0 }
    val entered = Macros(
        parseNum(energy)?.let { displayToKcal(it, kj) } ?: -1.0,
        parseNum(p) ?: 0.0, parseNum(c) ?: 0.0, parseNum(f) ?: 0.0, parseNum(fib) ?: 0.0,
    )
    val valid = name.isNotBlank() && entered.kcal >= 0 && (!perServing || sg != null)
    val barcodeTaken = barcode.isNotBlank() && Store.data.foods.any { it.barcode == barcode.trim() && it.id != existing?.id }

    Scaffold(topBar = { BackTopBar(if (existing == null) "New food" else "Edit food", nav) }) { pad ->
        Column(Modifier.padding(screenPadding(pad)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (s.barcode != null && existing == null) Card(Modifier.fillMaxWidth()) {
                Text(
                    "New barcode ${s.barcode}. Copy the nutrition from the label once and the app will remember it for the next scan.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp),
                )
            }
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                barcode, { barcode = it.filter(Char::isDigit) }, label = { Text("Barcode (optional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                supportingText = { if (barcodeTaken) Text("Another food has this barcode. Saving moves it here.") },
            )
            SectionLabel("Serving")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(servingLabel, { servingLabel = it }, label = { Text("Name, e.g. 1 bar") }, singleLine = true, modifier = Modifier.weight(1.4f))
                NumberField(servingGrams, { servingGrams = it }, "Size", Modifier.weight(1f), "g")
            }
            Hint("Use the weight printed on the label. For drinks, millilitres are close enough to grams.")
            SectionLabel("Nutrition")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = perServing, onClick = { perServing = true }, label = { Text("Per serving") })
                FilterChip(selected = !perServing, onClick = { perServing = false }, label = { Text("Per 100 g") })
            }
            NumberField(energy, { energy = it }, "Energy", Modifier.fillMaxWidth(), energyUnit(kj))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NumberField(p, { p = it }, "Protein", Modifier.weight(1f), "g")
                NumberField(c, { c = it }, "Carbs", Modifier.weight(1f), "g")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NumberField(f, { f = it }, "Fat", Modifier.weight(1f), "g")
                NumberField(fib, { fib = it }, "Fibre", Modifier.weight(1f), "g")
            }
            Spacer(Modifier.height(12.dp))
            Button(enabled = valid, modifier = Modifier.fillMaxWidth(), onClick = {
                val per100 = if (perServing) entered * (100.0 / sg!!) else entered
                val portions = buildList {
                    if (sg != null) add(Portion(servingLabel.trim().ifBlank { "1 serving" }, sg))
                    existing?.portions?.drop(1)?.let { addAll(it) }
                }
                val food = Food(
                    id = existing?.id ?: newId(), name = name.trim(), per100 = per100, portions = portions,
                    barcode = barcode.trim().ifEmpty { null },
                )
                Store.saveFood(food)
                if (s.logDate != null) nav.replace(Screen.Amount(food.id, s.logDate, s.logMeal)) else nav.back()
            }) { Text(if (s.logDate != null) "Save and continue" else "Save") }
            if (existing != null) TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Delete food", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmDelete && existing != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete “${existing.name}”?") },
        text = { Text("Days you already logged it on keep their numbers.") },
        confirmButton = { TextButton(onClick = { Store.deleteFood(existing.id); nav.home() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

// ---------- Recipes ----------

@Composable
fun RecipeEditorScreen(nav: Nav, id: String?) {
    val existing = id?.let { rid -> Store.data.foods.firstOrNull { it.id == rid } }
    val kj = Store.data.settings.useKj
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var servings by remember { mutableStateOf(existing?.servings?.toString() ?: "1") }
    val ingredients = remember { mutableStateListOf<Ingredient>().apply { existing?.ingredients?.let { addAll(it) } } }
    var picking by remember { mutableStateOf(false) }
    var amountFor by remember { mutableStateOf<Pair<Food, Int?>?>(null) } // food, index being edited
    var confirmDelete by remember { mutableStateOf(false) }
    val recipeId = remember { existing?.id ?: newId() }

    // Nutrition of each ingredient; foods deleted since keep the recipe's stored share.
    fun macrosOf(i: Ingredient) = Store.food(i.foodId)?.macrosFor(i.grams)
        ?: existing?.let { r -> r.per100 * (i.grams / 100.0) } ?: Macros()

    val total = ingredients.map(::macrosOf).sum()
    val totalGrams = ingredients.sumOf { it.grams }
    val n = servings.toIntOrNull()?.takeIf { it > 0 }

    if (picking) {
        BackHandler { picking = false }
        Scaffold(topBar = { BackTopBar("Add ingredient", nav, onBack = { picking = false }) }) { pad ->
            FoodPicker(screenPadding(pad), exclude = recipeId) { f -> picking = false; amountFor = f to null }
        }
    } else Scaffold(topBar = { BackTopBar(if (existing == null) "New recipe" else "Edit recipe", nav) }) { pad ->
        LazyColumn(contentPadding = screenPadding(pad)) {
            item {
                OutlinedTextField(name, { name = it }, label = { Text("Recipe name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                NumberField(servings, { servings = it.filter(Char::isDigit) }, "Servings it makes", Modifier.fillMaxWidth())
                SectionLabel("Ingredients")
            }
            if (ingredients.isEmpty()) item { Hint("Add the foods that go into it, with their raw weights.") }
            items(ingredients.size) { i ->
                val ing = ingredients[i]
                ListItem(
                    headlineContent = { Text(ing.name, maxLines = 2) },
                    supportingContent = { Text("${fmtNum(ing.grams)} g · ${fmtEnergy(macrosOf(ing).kcal, kj)} ${energyUnit(kj)}") },
                    trailingContent = { IconButton(onClick = { ingredients.removeAt(i) }) { Icon(Icons.Default.Close, "Remove") } },
                    modifier = Modifier.clickable { Store.food(ing.foodId)?.let { amountFor = it to i } },
                )
            }
            item {
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text("Add ingredient") }
                if (ingredients.isNotEmpty()) Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Whole recipe: ${fmtEnergy(total.kcal, kj)} ${energyUnit(kj)} · ${fmtNum(totalGrams)} g", style = MaterialTheme.typography.titleSmall)
                        MacroLegend(total)
                        if (n != null) {
                            Spacer(Modifier.height(8.dp))
                            Text("Per serving: ${fmtEnergy(total.kcal / n, kj)} ${energyUnit(kj)} · ${fmtNum(totalGrams / n)} g", style = MaterialTheme.typography.titleSmall)
                            MacroLegend(total / n.toDouble())
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    enabled = name.isNotBlank() && ingredients.isNotEmpty() && n != null && totalGrams > 0,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        Store.saveFood(
                            Food(
                                id = recipeId, name = name.trim(), per100 = total * (100.0 / totalGrams),
                                portions = listOf(Portion("1 serving", totalGrams / n!!)),
                                ingredients = ingredients.toList(), servings = n,
                            )
                        )
                        nav.back()
                    },
                ) { Text("Save recipe") }
                if (existing != null) TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Delete recipe", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    amountFor?.let { (food, index) ->
        val current = index?.let { ingredients.getOrNull(it) }
        val state = remember(food.id, index) {
            if (current != null) AmountState(food, "g", fmtNum(current.grams))
            else if (food.portions.isNotEmpty()) AmountState(food, food.portions[0].label, "1") else AmountState(food, "g", "100")
        }
        AlertDialog(
            onDismissRequest = { amountFor = null },
            title = { Text(food.name, maxLines = 2) },
            text = { AmountInput(state) },
            confirmButton = {
                TextButton(enabled = state.grams != null, onClick = {
                    val ing = Ingredient(food.id, food.name, state.grams!!)
                    if (index != null) ingredients[index] = ing else ingredients.add(ing)
                    amountFor = null
                }) { Text(if (index == null) "Add" else "Save") }
            },
            dismissButton = { TextButton(onClick = { amountFor = null }) { Text("Cancel") } },
        )
    }
    if (confirmDelete && existing != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete “${existing.name}”?") },
        text = { Text("Days you already logged it on keep their numbers.") },
        confirmButton = { TextButton(onClick = { Store.deleteFood(existing.id); nav.home() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}
