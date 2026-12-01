package dev.emsi.glances.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.LocalSize
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.emsi.glances.R
import dev.emsi.glances.model.Format
import dev.emsi.glances.fleet.Metric
import dev.emsi.glances.fleet.ServerSummary
import dev.emsi.glances.fleet.Tone

private val green = ColorProvider(day = Color(0xFF2E7D32), night = Color(0xFF81C784))
private val yellow = ColorProvider(day = Color(0xFFB26A00), night = Color(0xFFFFD54F))
private val red = ColorProvider(day = Color(0xFFC62828), night = Color(0xFFEF9A9A))
private val grey = ColorProvider(day = Color(0xFF757575), night = Color(0xFFBDBDBD))

private fun toneColor(tone: Tone): ColorProvider = when (tone) {
    Tone.OK -> green
    Tone.WARNING -> yellow
    Tone.CRITICAL -> red
    Tone.MUTED, Tone.NONE -> grey
}

private fun statusColor(row: ServerSummary?): ColorProvider = when (row?.isUp) {
    true -> green
    false -> red
    null -> grey
}

/** Sizes follow the widget's real size (SizeMode.Exact), so content fills whatever space the launcher gives. */
private data class Scale(val body: TextUnit, val label: TextUnit, val title: TextUnit, val big: TextUnit, val metricColumn: Dp, val dot: Dp)

private fun scaleFor(size: DpSize, rows: Int): Scale {
    // Fleet table: header ~ 2 lines + one line per server.
    val perLine = ((size.height.value - 24f) / (rows + 2).coerceAtLeast(3)).coerceAtLeast(1f)
    val body = (perLine * 0.42f).coerceIn(13f, 22f)
    // Single card: big numbers take about a fifth of the height, bounded by the width of three columns.
    val big = minOf(size.height.value * 0.17f, size.width.value * 0.11f).coerceIn(20f, 40f)
    return Scale(
        body = body.sp,
        label = (body * 0.8f).coerceIn(11f, 16f).sp,
        title = (body * 1.12f).coerceIn(15f, 22f).sp,
        big = big.sp,
        metricColumn = (body * 3.4f).coerceAtLeast(46f).dp,
        dot = (body * 0.6f).coerceIn(8f, 12f).dp,
    )
}

/** Fixed column widths keep the table aligned whatever the names, numbers or emoji. */
@Composable
fun FleetTable(rows: List<ServerSummary>, nowMillis: Long, onRefresh: Action? = null, onOpen: Action? = null) {
    val sc = scaleFor(LocalSize.current, rows.size)
    WidgetSurface(onOpen) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Servers", style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = sc.title), modifier = GlanceModifier.defaultWeight())
            Text(Format.age(rows.mapNotNull { it.checkedAtMillis }.minOrNull(), nowMillis), style = small(sc))
            if (onRefresh != null) {
                Spacer(GlanceModifier.width(8.dp))
                Image(ImageProvider(R.drawable.ic_refresh), contentDescription = "Refresh", modifier = GlanceModifier.size(22.dp).clickable(onRefresh))
            }
        }
        if (rows.isEmpty()) {
            Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) {
                Text("Add a server in the app", style = small(sc))
            }
            return@WidgetSurface
        }
        Spacer(GlanceModifier.height(4.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Spacer(GlanceModifier.width(sc.dot + 6.dp))
            Text("Box", style = header(sc), modifier = GlanceModifier.defaultWeight())
            HeaderCell("CPU", sc); HeaderCell("Mem", sc); HeaderCell("Disk", sc)
        }
        rows.forEach { row ->
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                StatusDot(row, sc.dot)
                Spacer(GlanceModifier.width(6.dp))
                Text(row.name, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = sc.body), modifier = GlanceModifier.defaultWeight())
                if (row.isUp == true) {
                    MetricCell(row.cpu, sc); MetricCell(row.memory, sc); MetricCell(row.disk, sc)
                } else {
                    Text(
                        row.reason,
                        maxLines = 1,
                        style = TextStyle(color = statusColor(row), fontSize = sc.body, textAlign = TextAlign.End),
                        modifier = GlanceModifier.width(sc.metricColumn * 3),
                    )
                }
            }
        }
    }
}

@Composable
fun ServerCard(row: ServerSummary?, nowMillis: Long, onRefresh: Action? = null, onOpen: Action? = null) {
    val sc = scaleFor(LocalSize.current, 1)
    WidgetSurface(onOpen) {
        if (row == null) {
            Text("Server not found", style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = sc.title))
            Text("Remove this widget and add it again to choose a server", style = small(sc))
            return@WidgetSurface
        }
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StatusDot(row, sc.dot)
            Spacer(GlanceModifier.width(6.dp))
            Text(row.name, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = sc.title), modifier = GlanceModifier.defaultWeight())
            if (onRefresh != null) {
                Image(ImageProvider(R.drawable.ic_refresh), contentDescription = "Refresh", modifier = GlanceModifier.size(22.dp).clickable(onRefresh))
            }
        }
        Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) {
            if (row.isUp == true) {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BigMetric("CPU", row.cpu, sc, GlanceModifier.defaultWeight())
                    BigMetric("Mem", row.memory, sc, GlanceModifier.defaultWeight())
                    BigMetric("Disk", row.disk, sc, GlanceModifier.defaultWeight())
                }
            } else {
                Text(row.reason, style = TextStyle(color = statusColor(row), fontSize = sc.title, fontWeight = FontWeight.Medium))
            }
        }
        if (row.isUp == true && row.containersTotal != null) {
            Text("${row.containersRunning}/${row.containersTotal} containers", maxLines = 1, style = small(sc))
        }
        if (row.isUp == true) {
            Text("Updated ${Format.age(row.lastSeenUpMillis, nowMillis)}", style = small(sc))
        } else if (row.lastSeenUpMillis != null) {
            Text("Last seen up ${Format.age(row.lastSeenUpMillis, nowMillis)}", style = small(sc))
        }
    }
}

@Composable
private fun WidgetSurface(onOpen: Action?, content: @Composable ColumnScope.() -> Unit) {
    var modifier = GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp).padding(14.dp)
    if (onOpen != null) modifier = modifier.clickable(onOpen)
    Column(modifier = modifier) { content() }
}

@Composable
private fun StatusDot(row: ServerSummary?, size: Dp) {
    Box(modifier = GlanceModifier.size(size).cornerRadius(size / 2).background(statusColor(row))) {}
}

@Composable
private fun HeaderCell(text: String, sc: Scale) {
    Text(text, style = header(sc).copy(textAlign = TextAlign.End), modifier = GlanceModifier.width(sc.metricColumn))
}

@Composable
private fun MetricCell(metric: Metric, sc: Scale) {
    Text(
        Format.percent(metric.percent),
        style = TextStyle(color = toneColor(metric.tone), fontSize = sc.body, fontWeight = FontWeight.Medium, textAlign = TextAlign.End),
        modifier = GlanceModifier.width(sc.metricColumn),
    )
}

@Composable
private fun BigMetric(label: String, metric: Metric, sc: Scale, modifier: GlanceModifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(Format.percent(metric.percent), style = TextStyle(color = toneColor(metric.tone), fontSize = sc.big, fontWeight = FontWeight.Bold))
        Text(label, style = small(sc))
    }
}

@Composable
private fun small(sc: Scale) = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = sc.label)

@Composable
private fun header(sc: Scale) = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = sc.label, fontWeight = FontWeight.Medium)
