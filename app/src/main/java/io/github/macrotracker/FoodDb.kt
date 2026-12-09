package io.github.macrotracker

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The bundled, read-only food database (assets/foods.tsv), built from USDA FoodData Central
 * by tools/build_food_db.py. Loaded once in the background.
 */
object FoodDb {
    var foods by mutableStateOf<List<Food>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    private var index: Map<String, Food> = emptyMap()
    private var lowerNames: List<String> = emptyList()

    fun load(context: Context) {
        if (loaded) return
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val list = context.assets.open("foods.tsv").bufferedReader().useLines { lines ->
                    lines.filter { it.isNotBlank() && !it.startsWith("#") }.map(::parseLine).toList()
                }
                index = list.associateBy { it.id }
                lowerNames = list.map { it.name.lowercase() }
                foods = list
            } catch (e: Exception) {
                Log.e("MacroTracker", "Could not load food database", e)
            }
            loaded = true
        }
    }

    private fun parseLine(line: String): Food {
        val c = line.split('\t')
        val portions = c.getOrNull(8).orEmpty().split('|').filter { it.isNotEmpty() }.mapNotNull { p ->
            val i = p.lastIndexOf('=')
            if (i < 0) null else Portion(p.substring(0, i), p.substring(i + 1).toDouble())
        }
        return Food(
            id = "usda:" + c[0], name = c[1], category = c[2],
            per100 = Macros(c[3].toDouble(), c[4].toDouble(), c[5].toDouble(), c[6].toDouble(), c[7].toDouble()),
            portions = portions,
        )
    }

    fun byId(id: String): Food? = index[id]

    /** Every word of the query must appear in the name. Best matches first. */
    fun search(query: String, limit: Int = 80): List<Food> {
        val words = query.lowercase().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val all = foods
        val names = lowerNames
        val hits = ArrayList<Pair<Int, Food>>()
        for (i in all.indices) {
            val n = names[i]
            if (words.all { n.contains(it) }) hits.add(score(n, words) to all[i])
        }
        return hits.sortedWith(compareBy({ it.first }, { it.second.name.length })).take(limit).map { it.second }
    }
}

/** Lower is better: names that start with the first word, and whose first segment matches, come first. */
fun score(name: String, words: List<String>): Int {
    var s = 0
    val first = name.substringBefore(',')
    if (!name.startsWith(words[0])) s += 4
    if (words.any { !first.contains(it) }) s += 2
    if (name.contains("raw")) s -= 1
    return s
}
