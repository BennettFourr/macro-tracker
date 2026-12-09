package io.github.macrotracker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val ranges = listOf(7, 30, 90)

@Composable
fun HistoryTab(padding: PaddingValues) {
    val data = Store.data
    val s = data.settings
    var rangeIdx by rememberSaveable { mutableIntStateOf(0) }
    var weightDialog by remember { mutableStateOf<WeightEntry?>(null) }
    var addWeight by remember { mutableStateOf(false) }
    val days = ranges[rangeIdx]
    val end = LocalDate.now()
    val dates = (days - 1 downTo 0).map { end.minusDays(it.toLong()).toString() }
    val byDate = remember(data.log) { data.log.groupBy { it.date }.mapValues { (_, v) -> v.map { it.macros }.sum() } }
    val totals = dates.map { byDate[it] }

    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ranges.forEachIndexed { i, d -> FilterChip(selected = rangeIdx == i, onClick = { rangeIdx = i }, label = { Text("$d days") }) }
            }
        }
        item {
            val logged = totals.filterNotNull()
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Energy per day", style = MaterialTheme.typography.titleMedium)
                    if (logged.isEmpty()) Hint("Nothing logged in this period.")
                    else {
                        val avg = logged.map { it }.sum() / logged.size.toDouble()
                        Hint("Average ${fmtEnergy(avg.kcal, s.useKj)} ${energyUnit(s.useKj)} on ${logged.size} logged day${if (logged.size == 1) "" else "s"} · target ${fmtEnergy(s.targets.kcal, s.useKj)}")
                        BarChart(totals.map { it?.kcal ?: 0.0 }, s.targets.kcal, Modifier.fillMaxWidth().height(160.dp).padding(top = 12.dp))
                        Row {
                            Hint(shortDate(dates.first()), Modifier.weight(1f))
                            Hint(shortDate(dates.last()))
                        }
                        Hint("Average macros", Modifier.padding(top = 8.dp))
                        MacroLegend(avg)
                    }
                }
            }
        }
        item { SectionLabel("Weekly averages") }
        val weeks = weeklyAverages(byDate)
        if (weeks.isEmpty()) item { Hint("Log some food to see weekly averages.") }
        items(weeks.take(12), key = { it.first }) { (weekStart, avg, n) ->
            ListItem(
                headlineContent = { Text("Week of ${shortDate(weekStart)}") },
                supportingContent = { Text("${macroLine(avg)} · $n day${if (n == 1) "" else "s"} logged") },
                trailingContent = { Text("${fmtEnergy(avg.kcal, s.useKj)} ${energyUnit(s.useKj)}", style = MaterialTheme.typography.titleSmall) },
            )
            HorizontalDivider()
        }
        item {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { SectionLabel("Body weight (optional)") }
                TextButton(onClick = { addWeight = true }) { Text("Log weight") }
            }
            val pts = data.weights.filter { it.date >= dates.first() }.sortedBy { it.date }
            if (pts.size >= 2) Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    val first = kgToDisplay(pts.first().kg, s.useLb)
                    val last = kgToDisplay(pts.last().kg, s.useLb)
                    val diff = last - first
                    Hint("${if (diff >= 0) "+" else ""}${fmtNum(diff)} ${weightUnit(s.useLb)} over this period")
                    LineChart(
                        pts.map { LocalDate.parse(it.date).toEpochDay().toFloat() to kgToDisplay(it.kg, s.useLb).toFloat() },
                        Modifier.fillMaxWidth().height(120.dp).padding(top = 12.dp),
                    )
                }
            }
            if (data.weights.isEmpty()) Hint("Weigh in when you like. Entries are kept per day.")
        }
        items(data.weights.take(30), key = { "w" + it.date }) { w ->
            ListItem(
                headlineContent = { Text("${fmtNum(kgToDisplay(w.kg, s.useLb))} ${weightUnit(s.useLb)}") },
                supportingContent = { Text(fmtDay(w.date)) },
                modifier = Modifier.clickable { weightDialog = w },
            )
        }
    }
    if (addWeight || weightDialog != null) WeightDialog(weightDialog) { addWeight = false; weightDialog = null }
}

private fun shortDate(date: String) = LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))

/** (Monday of the week, average per logged day, number of logged days), newest week first. */
private fun weeklyAverages(byDate: Map<String, Macros>): List<Triple<String, Macros, Int>> =
    byDate.entries.filter { it.value.kcal > 0 || it.value.protein > 0 }
        .groupBy { LocalDate.parse(it.key).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString() }
        .map { (week, list) -> Triple(week, list.map { it.value }.sum() / list.size.toDouble(), list.size) }
        .sortedByDescending { it.first }

@Composable
private fun WeightDialog(entry: WeightEntry?, onDismiss: () -> Unit) {
    val lb = Store.data.settings.useLb
    var date by remember { mutableStateOf(entry?.date ?: today()) }
    var value by remember { mutableStateOf(entry?.let { fmtNum(kgToDisplay(it.kg, lb)) } ?: "") }
    val v = parseNum(value)?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (entry == null) "Log weight" else "Edit weight") },
        text = {
            Column {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    TextButton(onClick = { date = shiftDate(date, -1) }) { Text("‹") }
                    Text(fmtDay(date), Modifier.weight(1f))
                    TextButton(enabled = date < today(), onClick = { date = shiftDate(date, 1) }) { Text("›") }
                }
                NumberField(value, { value = it }, "Weight", Modifier.fillMaxWidth(), weightUnit(lb))
            }
        },
        confirmButton = {
            TextButton(enabled = v != null, onClick = {
                if (entry != null && entry.date != date) Store.deleteWeight(entry.date)
                Store.setWeight(date, displayToKg(v!!, lb)); onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (entry != null) TextButton(onClick = { Store.deleteWeight(entry.date); onDismiss() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun BarChart(values: List<Double>, target: Double, modifier: Modifier) {
    val bar = MaterialTheme.colorScheme.primary
    val over = MaterialTheme.colorScheme.error
    val line = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(target * 1.1).coerceAtLeast(1.0)
        val slot = size.width / values.size
        val w = (slot * 0.7f).coerceAtMost(28.dp.toPx())
        values.forEachIndexed { i, v ->
            if (v <= 0) return@forEachIndexed
            val h = (v / max * size.height).toFloat()
            drawRoundRect(
                if (v > target * 1.05) over else bar,
                topLeft = Offset(i * slot + (slot - w) / 2, size.height - h), size = Size(w, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 4),
            )
        }
        if (target > 0) {
            val y = (size.height - target / max * size.height).toFloat()
            drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        }
    }
}

@Composable
fun LineChart(points: List<Pair<Float, Float>>, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.tertiary
    Canvas(modifier) {
        val minX = points.minOf { it.first }; val maxX = points.maxOf { it.first }
        val minY = points.minOf { it.second }; val maxY = points.maxOf { it.second }
        val spanY = (maxY - minY).coerceAtLeast(1f)
        fun pos(p: Pair<Float, Float>) = Offset(
            if (maxX == minX) size.width / 2 else (p.first - minX) / (maxX - minX) * size.width,
            size.height - ((p.second - minY) / spanY * size.height * 0.9f + size.height * 0.05f),
        )
        val path = Path()
        points.forEachIndexed { i, p -> val o = pos(p); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
        drawPath(path, color, style = Stroke(width = 3.dp.toPx()))
        points.forEach { drawCircle(color, 4.dp.toPx(), pos(it)) }
    }
}
