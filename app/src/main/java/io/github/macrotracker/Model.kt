package io.github.macrotracker

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

const val KG_TO_LB = 2.20462262185
const val KCAL_TO_KJ = 4.184

val MEALS = listOf("Breakfast", "Lunch", "Dinner", "Snacks")

/** Calories and macros. Used both per 100 g (foods) and as absolute totals (log entries). */
data class Macros(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val fibre: Double = 0.0,
) {
    operator fun plus(o: Macros) = Macros(kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat, fibre + o.fibre)
    operator fun times(f: Double) = Macros(kcal * f, protein * f, carbs * f, fat * f, fibre * f)
    operator fun div(f: Double) = times(1 / f)
}

fun List<Macros>.sum() = fold(Macros()) { a, b -> a + b }

data class Portion(val label: String, val grams: Double)

data class Ingredient(val foodId: String, val name: String, val grams: Double)

/**
 * A food. Nutrition is per 100 g. Bundled USDA foods have ids "usda:<fdc_id>";
 * your own foods and recipes have random ids and live in [AppData.foods].
 */
data class Food(
    val id: String,
    val name: String,
    val per100: Macros,
    val portions: List<Portion> = emptyList(),
    val barcode: String? = null,
    val category: String = "",
    /** Non-null for recipes. Nutrition above is computed from these when the recipe is saved. */
    val ingredients: List<Ingredient>? = null,
    val servings: Int = 1,
) {
    val isBundled get() = id.startsWith("usda:")
    val isRecipe get() = ingredients != null
    fun macrosFor(grams: Double) = per100 * (grams / 100.0)
}

/**
 * One line in the diary. Nutrition is a snapshot taken when logged, so editing or deleting
 * a food later never changes past days. Quick-add entries have no food.
 */
data class LogEntry(
    val id: String,
    val date: String, // yyyy-MM-dd
    val meal: Int,
    val name: String,
    val macros: Macros,
    val foodId: String? = null,
    val grams: Double = 0.0,
    /** "g" or a portion label. */
    val unit: String = "g",
    val qty: Double = 0.0,
    val time: Long = System.currentTimeMillis(),
)

data class WeightEntry(val date: String, val kg: Double)

data class Targets(val kcal: Double = 2000.0, val protein: Double = 150.0, val carbs: Double = 200.0, val fat: Double = 65.0)

data class Settings(val useLb: Boolean = false, val useKj: Boolean = false, val targets: Targets = Targets())

data class AppData(
    val foods: List<Food> = emptyList(),
    val log: List<LogEntry> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val settings: Settings = Settings(),
)

// ---------- Numbers and units ----------

fun fmtNum(v: Double, decimals: Int = 1): String {
    val s = String.format(Locale.US, "%.${decimals}f", v)
    return if (decimals == 0) s else s.trimEnd('0').trimEnd('.')
}

fun parseNum(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

fun energyUnit(kj: Boolean) = if (kj) "kJ" else "kcal"
fun energyToDisplay(kcal: Double, kj: Boolean) = if (kj) kcal * KCAL_TO_KJ else kcal
fun displayToKcal(v: Double, kj: Boolean) = if (kj) v / KCAL_TO_KJ else v
fun fmtEnergy(kcal: Double, kj: Boolean) = fmtNum(energyToDisplay(kcal, kj), 0)

fun weightUnit(lb: Boolean) = if (lb) "lb" else "kg"
fun kgToDisplay(kg: Double, lb: Boolean) = if (lb) kg * KG_TO_LB else kg
fun displayToKg(v: Double, lb: Boolean) = if (lb) v / KG_TO_LB else v

fun today(): String = LocalDate.now().toString()
fun shiftDate(date: String, days: Long): String = LocalDate.parse(date).plusDays(days).toString()

// ---------- JSON ----------

private fun JSONArray.objs(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

private fun Macros.toJson() = JSONObject().put("kcal", kcal).put("protein", protein).put("carbs", carbs).put("fat", fat).put("fibre", fibre)
private fun JSONObject.macros() = Macros(optDouble("kcal", 0.0), optDouble("protein", 0.0), optDouble("carbs", 0.0), optDouble("fat", 0.0), optDouble("fibre", 0.0))

fun Food.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("name", name); put("per100", per100.toJson())
    put("portions", JSONArray(portions.map { JSONObject().put("label", it.label).put("grams", it.grams) }))
    barcode?.let { put("barcode", it) }
    if (category.isNotEmpty()) put("category", category)
    ingredients?.let { list ->
        put("ingredients", JSONArray(list.map { JSONObject().put("foodId", it.foodId).put("name", it.name).put("grams", it.grams) }))
        put("servings", servings)
    }
}

fun parseFood(o: JSONObject) = Food(
    id = o.getString("id"),
    name = o.getString("name"),
    per100 = o.getJSONObject("per100").macros(),
    portions = o.optJSONArray("portions")?.objs()?.map { Portion(it.getString("label"), it.getDouble("grams")) } ?: emptyList(),
    barcode = o.optString("barcode").ifEmpty { null },
    category = o.optString("category"),
    ingredients = o.optJSONArray("ingredients")?.objs()?.map { Ingredient(it.getString("foodId"), it.getString("name"), it.getDouble("grams")) },
    servings = o.optInt("servings", 1),
)

fun AppData.toJson(): JSONObject = JSONObject().apply {
    put("format", "macro-tracker")
    put("version", 1)
    put("foods", JSONArray(foods.map { it.toJson() }))
    put("log", JSONArray(log.map { e ->
        JSONObject().put("id", e.id).put("date", e.date).put("meal", e.meal).put("name", e.name)
            .put("macros", e.macros.toJson()).put("foodId", e.foodId ?: JSONObject.NULL)
            .put("grams", e.grams).put("unit", e.unit).put("qty", e.qty).put("time", e.time)
    }))
    put("weights", JSONArray(weights.map { JSONObject().put("date", it.date).put("kg", it.kg) }))
    put("favorites", JSONArray(favorites.toList()))
    val t = settings.targets
    put("settings", JSONObject().put("useLb", settings.useLb).put("useKj", settings.useKj)
        .put("targets", JSONObject().put("kcal", t.kcal).put("protein", t.protein).put("carbs", t.carbs).put("fat", t.fat)))
}

/** Throws if the JSON is not a Macro Tracker backup. */
fun parseAppData(o: JSONObject): AppData {
    require(o.optString("format") == "macro-tracker") { "Not a Macro Tracker backup file" }
    val foods = o.optJSONArray("foods")?.objs()?.map(::parseFood) ?: emptyList()
    val log = o.optJSONArray("log")?.objs()?.map { e ->
        LogEntry(
            e.getString("id"), e.getString("date"), e.optInt("meal").coerceIn(0, MEALS.lastIndex), e.getString("name"),
            e.getJSONObject("macros").macros(),
            if (e.isNull("foodId")) null else e.optString("foodId").ifEmpty { null },
            e.optDouble("grams", 0.0), e.optString("unit", "g"), e.optDouble("qty", 0.0), e.optLong("time"),
        )
    } ?: emptyList()
    val weights = o.optJSONArray("weights")?.objs()?.map { WeightEntry(it.getString("date"), it.getDouble("kg")) } ?: emptyList()
    val favs = o.optJSONArray("favorites")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
    val s = o.optJSONObject("settings")
    val t = s?.optJSONObject("targets")
    val d = Targets()
    val settings = Settings(
        s?.optBoolean("useLb") ?: false,
        s?.optBoolean("useKj") ?: false,
        Targets(
            t?.optDouble("kcal", d.kcal) ?: d.kcal, t?.optDouble("protein", d.protein) ?: d.protein,
            t?.optDouble("carbs", d.carbs) ?: d.carbs, t?.optDouble("fat", d.fat) ?: d.fat,
        ),
    )
    return AppData(foods, log, weights.sortedByDescending { it.date }, favs, settings)
}
