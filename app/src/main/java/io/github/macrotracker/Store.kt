package io.github.macrotracker

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/** All of your data, kept in one JSON file in the app's private storage. */
object Store {
    var data by mutableStateOf(AppData())
        private set

    private var file: File? = null
    private val pending = Channel<AppData>(Channel.CONFLATED)

    fun init(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "macros.json")
        file = f
        if (f.exists()) {
            try {
                data = parseAppData(JSONObject(f.readText()))
            } catch (e: Exception) {
                Log.e("MacroTracker", "Could not read data file; keeping a copy", e)
                f.copyTo(File(context.filesDir, "macros-corrupt-${System.currentTimeMillis()}.json"))
            }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (snapshot in pending) {
                val tmp = File(f.parentFile, "macros.json.tmp")
                tmp.writeText(snapshot.toJson().toString())
                tmp.renameTo(f)
            }
        }
        FoodDb.load(context)
    }

    fun update(change: (AppData) -> AppData) {
        data = change(data)
        pending.trySend(data)
    }

    fun replaceAll(newData: AppData) = update { newData }

    // ---------- Foods ----------

    fun food(id: String): Food? = data.foods.firstOrNull { it.id == id } ?: FoodDb.byId(id)

    fun foodByBarcode(code: String): Food? = data.foods.firstOrNull { it.barcode == code }

    fun saveFood(food: Food) = update { d ->
        val others = d.foods.filter { it.id != food.id }
        // A barcode belongs to one food only.
        val cleaned = if (food.barcode == null) others else others.map { if (it.barcode == food.barcode) it.copy(barcode = null) else it }
        d.copy(foods = cleaned + food)
    }

    fun deleteFood(id: String) = update { d -> d.copy(foods = d.foods.filter { it.id != id }, favorites = d.favorites - id) }

    fun isFavorite(id: String) = id in data.favorites
    fun toggleFavorite(id: String) = update { d -> d.copy(favorites = if (id in d.favorites) d.favorites - id else d.favorites + id) }

    /** Foods logged most recently first, without duplicates. */
    fun recentFoods(limit: Int = 30): List<Food> =
        data.log.asSequence().sortedByDescending { it.time }.mapNotNull { it.foodId }.distinct()
            .mapNotNull { food(it) }.take(limit).toList()

    // ---------- Diary ----------

    fun entries(date: String) = data.log.filter { it.date == date }.sortedBy { it.time }

    fun dayTotal(date: String) = data.log.filter { it.date == date }.map { it.macros }.sum()

    fun logFood(food: Food, date: String, meal: Int, grams: Double, unit: String, qty: Double, replaceId: String? = null) {
        val old = replaceId?.let { id -> data.log.firstOrNull { it.id == id } }
        val entry = LogEntry(
            id = old?.id ?: newId(), date = date, meal = meal, name = food.name, macros = food.macrosFor(grams),
            foodId = food.id, grams = grams, unit = unit, qty = qty, time = old?.time ?: System.currentTimeMillis(),
        )
        update { d -> d.copy(log = d.log.filter { it.id != entry.id } + entry) }
    }

    fun quickAdd(date: String, meal: Int, name: String, m: Macros, replaceId: String? = null) {
        val old = replaceId?.let { id -> data.log.firstOrNull { it.id == id } }
        val entry = LogEntry(old?.id ?: newId(), date, meal, name.ifBlank { "Quick add" }, m, time = old?.time ?: System.currentTimeMillis())
        update { d -> d.copy(log = d.log.filter { it.id != entry.id } + entry) }
    }

    fun deleteEntry(id: String) = update { d -> d.copy(log = d.log.filter { it.id != id }) }

    /** Copies one meal (or every meal when [meal] is null) from [from] to [to]. Returns how many were copied. */
    fun copyMeal(from: String, to: String, meal: Int?): Int {
        val src = data.log.filter { it.date == from && (meal == null || it.meal == meal) }.sortedBy { it.time }
        val now = System.currentTimeMillis()
        val copies = src.mapIndexed { i, e -> e.copy(id = newId(), date = to, time = now + i) }
        if (copies.isNotEmpty()) update { d -> d.copy(log = d.log + copies) }
        return copies.size
    }

    // ---------- Body weight ----------

    fun setWeight(date: String, kg: Double) = update { d ->
        d.copy(weights = (d.weights.filter { it.date != date } + WeightEntry(date, kg)).sortedByDescending { it.date })
    }

    fun deleteWeight(date: String) = update { d -> d.copy(weights = d.weights.filter { it.date != date }) }
}
