package dev.emsi.glances.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.LinearProgressIndicator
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
import dev.emsi.glances.fleet.IssueLevel
import dev.emsi.glances.fleet.Metric
import dev.emsi.glances.fleet.ServerSummary
import dev.emsi.glances.fleet.Tone
import dev.emsi.glances.fleet.verdictOf
import dev.emsi.glances.model.Format
import dev.emsi.glances.ui.StatusPalette
import kotlin.math.roundToInt

private val ok = ColorProvider(day = StatusPalette.okLight, night = StatusPalette.okDark)
private val warning = ColorProvider(day = StatusPalette.warningLight, night = StatusPalette.warningDark)

@Composable
private fun valueColor(tone: Tone): ColorProvider = when (tone) {
    Tone.WARNING -> warning
    Tone.CRITICAL -> GlanceTheme.colors.error
    Tone.MUTED, Tone.NONE -> GlanceTheme.colors.onSurfaceVariant
    Tone.OK -> GlanceTheme.colors.onSurface
}

@Composable
private fun barColor(tone: Tone): ColorProvider = when (tone) {
    Tone.OK -> ok
    Tone.WARNING -> warning
    Tone.CRITICAL -> GlanceTheme.colors.error
    Tone.MUTED, Tone.NONE -> GlanceTheme.colors.outline
}

@Composable
private fun statusColor(row: ServerSummary?): ColorProvider = when {
    row?.isUp == false -> GlanceTheme.colors.error
    row?.isUp == null -> GlanceTheme.colors.outline
    row != null && row.isStale -> warning
    else -> ok
}

@Composable
private fun levelColor(level: IssueLevel?): ColorProvider = when (level) {
    IssueLevel.CRITICAL -> GlanceTheme.colors.error
    IssueLevel.WARNING -> warning
    IssueLevel.INFO -> GlanceTheme.colors.outline
    null -> ok
}

private data class Scale(val body: TextUnit, val label: TextUnit, val title: TextUnit, val big: TextUnit, val metricColumn: Dp, val dot: Dp)

private fun scaleFor(size: DpSize, lines: Int): Scale {
    val perLine = ((size.height.value - 28f) / lines.coerceAtLeast(3)).coerceAtLeast(1f)
    val body = (perLine * 0.42f).coerceIn(13f, 20f)
    val big = minOf(size.height.value * 0.15f, size.width.value * 0.1f).coerceIn(18f, 34f)
    return Scale(
        body = body.sp,
        label = (body * 0.82f).coerceIn(11f, 15f).sp,
        title = (body * 1.15f).coerceIn(15f, 22f).sp,
        big = big.sp,
        metricColumn = (body * 3.6f).coerceAtLeast(48f).dp,
        dot = (body * 0.55f).coerceIn(8f, 11f).dp,
    )
}

/** Fixed column widths keep the table aligned whatever the names, numbers or emoji. */
@Composable
fun FleetTable(
    rows: List<ServerSummary>,
    nowMillis: Long,
    refreshing: Boolean = false,
    onRefresh: Action? = null,
    onOpen: Action? = null,
    onOpenServer: (String) -> Action? = { null },
) {
    val size = LocalSize.current
    val sc = scaleFor(size, rows.size + 3)
    val showLoad = rows.any { it.load.percent != null } && size.width - 32.dp >= sc.metricColumn * 5
    val metricColumns = if (showLoad) 4 else 3
    WidgetSurface(onOpen) {
        val verdict = verdictOf(rows, nowMillis)
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (rows.isNotEmpty()) {
                Dot(levelColor(verdict.level), sc.dot)
                Spacer(GlanceModifier.width(8.dp))
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    if (rows.isEmpty()) "Servers" else verdict.headline,
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = sc.title),
                )
                if (rows.isNotEmpty()) Text(checkedText(rows.mapNotNull { it.checkedAtMillis }.minOrNull(), nowMillis, refreshing), maxLines = 1, style = small(sc))
            }
            RefreshButton(refreshing, onRefresh)
        }
        if (rows.isEmpty()) {
            Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) {
                Text("Add a server in the app", style = small(sc))
            }
            return@WidgetSurface
        }
        Spacer(GlanceModifier.height(6.dp))
        val memoryLabel = if (sc.metricColumn >= 60.dp) "Memory" else "Mem"
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Spacer(GlanceModifier.defaultWeight())
            HeaderCell("CPU", sc); HeaderCell(memoryLabel, sc); HeaderCell("Disk", sc)
            if (showLoad) HeaderCell("Load", sc)
        }
        rows.forEach { row ->
            var rowModifier = GlanceModifier.fillMaxWidth().defaultWeight()
            onOpenServer(row.serverId)?.let { rowModifier = rowModifier.clickable(it) }
            Row(modifier = rowModifier, verticalAlignment = Alignment.CenterVertically) {
                Dot(statusColor(row), sc.dot)
                Spacer(GlanceModifier.width(8.dp))
                Text(row.name, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = sc.body), modifier = GlanceModifier.defaultWeight())
                if (row.isUp == true) {
                    MetricCell(row.cpu, sc); MetricCell(row.memory, sc); MetricCell(row.disk, sc)
                    if (showLoad) MetricCell(row.load, sc)
                } else {
                    Text(
                        row.reason,
                        maxLines = 1,
                        style = TextStyle(
                            color = if (row.isUp == false) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant,
                            fontSize = sc.body,
                            fontWeight = if (row.isUp == false) FontWeight.Medium else FontWeight.Normal,
                            textAlign = TextAlign.End,
                        ),
                        modifier = GlanceModifier.width(sc.metricColumn * metricColumns),
                    )
                }
            }
        }
    }
}

@Composable
fun ServerCard(
    row: ServerSummary?,
    nowMillis: Long,
    refreshing: Boolean = false,
    onRefresh: Action? = null,
    onOpen: Action? = null,
) {
    val size = LocalSize.current
    val sc = scaleFor(size, 5)
    if (row == null) {
        WidgetSurface(onOpen) {
            Text("Server not found", style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = sc.title))
            Text("Remove this widget and add it again to choose a server", style = small(sc))
        }
        return
    }
    // One Pixel Launcher row is about 140 dp tall, too short for the full card.
    val oneCell = size.width < 110.dp
    if (oneCell || size.height < 160.dp) {
        SmallCard(row, oneCell = oneCell, onOpen = onOpen)
        return
    }
    if (row.isUp == false) {
        DownCard(row, nowMillis, refreshing, sc, onRefresh, onOpen)
        return
    }
    WidgetSurface(onOpen) {
        CardTitle(row, sc, statusColor(row), GlanceTheme.colors.onSurface, refreshing, onRefresh)
        val status = listOfNotNull(
            when {
                row.isUp == null -> "Not checked yet"
                row.isStale -> "Stale"
                else -> row.uptimeSeconds?.let { "Up ${Format.uptime(it)}" }
            },
            row.temperatureCelsius?.let { "${it.roundToInt()} °C" },
        ).joinToString(" · ")
        if (status.isNotEmpty()) {
            Text(status, maxLines = 1, style = small(sc).copy(color = if (row.isStale) warning else GlanceTheme.colors.onSurfaceVariant))
        }
        if (!row.hasMetrics) return@WidgetSurface

        val showBars = size.height >= 130.dp
        val showFacts = size.height >= 150.dp
        val memoryLabel = if (size.width >= 200.dp) "Memory" else "Mem"
        val showLoad = size.width >= 250.dp && row.load.percent != null
        // "150%" in bold is about 2.6 ems wide.
        val columns = if (showLoad) 4 else 3
        val column = (size.width.value - 32f - 10f * (columns - 1)) / columns
        val msc = sc.copy(big = minOf(sc.big.value, column / 2.6f).coerceAtLeast(16f).sp)
        Spacer(GlanceModifier.defaultWeight())
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            BigMetric("CPU", row.cpu, msc, showBars, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(10.dp))
            BigMetric(memoryLabel, row.memory, msc, showBars, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(10.dp))
            BigMetric("Disk", row.disk, msc, showBars, GlanceModifier.defaultWeight())
            if (showLoad) {
                Spacer(GlanceModifier.width(10.dp))
                BigMetric("Load", row.load, msc, showBars, GlanceModifier.defaultWeight())
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        if (showFacts) {
            val total = row.containersTotal
            val running = row.containersRunning
            if (total != null && running != null && total > 0) {
                val stoppedColor = if (running < total && !row.isMuted) warning else GlanceTheme.colors.onSurfaceVariant
                Text("$running/$total containers", maxLines = 1, style = small(sc).copy(color = stoppedColor))
                val stopped = row.stoppedContainers.orEmpty()
                if (stopped.isNotEmpty()) {
                    val fit = when {
                        size.width >= 250.dp -> 3
                        size.width >= 180.dp -> 2
                        else -> 1
                    }
                    Text("Stopped: ${Format.names(stopped, fit)}", maxLines = 1, style = small(sc).copy(color = stoppedColor))
                }
            }
        }
        Text(checkedText(row.checkedAtMillis, nowMillis, refreshing), maxLines = 1, style = small(sc))
    }
}

@Composable
private fun SmallCard(row: ServerSummary, oneCell: Boolean, onOpen: Action?) {
    val down = row.isUp == false
    val on = if (down) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurface
    val sub = if (down) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurfaceVariant
    val worst = row.worstMetric.takeUnless { down }
    val background = if (down) GlanceTheme.colors.errorContainer else GlanceTheme.colors.widgetBackground
    val nameRow = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(statusColor(row), 8.dp)
            Spacer(GlanceModifier.width(6.dp))
            Text(row.name, maxLines = 1, style = TextStyle(color = on, fontWeight = FontWeight.Bold, fontSize = if (oneCell) 11.sp else 14.sp))
        }
    }
    if (oneCell) {
        WidgetSurface(onOpen, background, horizontal = 8.dp, vertical = 6.dp) {
            nameRow()
            Spacer(GlanceModifier.defaultWeight())
            if (worst != null) {
                Text(Format.percent(worst.metric.percent), maxLines = 1, style = TextStyle(color = valueColor(worst.metric.tone), fontSize = 20.sp, fontWeight = FontWeight.Bold))
                Text(worst.label, maxLines = 1, style = TextStyle(color = sub, fontSize = 11.sp))
            } else {
                Text(row.reason, maxLines = 2, style = TextStyle(color = on, fontSize = 12.sp, fontWeight = FontWeight.Medium))
            }
        }
        return
    }
    WidgetSurface(onOpen, background, horizontal = 12.dp, vertical = 8.dp) {
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                nameRow()
                Text(worst?.label ?: row.reason, maxLines = 1, style = TextStyle(color = sub, fontSize = 12.sp))
            }
            if (worst != null) {
                Text(Format.percent(worst.metric.percent), maxLines = 1, style = TextStyle(color = valueColor(worst.metric.tone), fontSize = 24.sp, fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun DownCard(row: ServerSummary, nowMillis: Long, refreshing: Boolean, sc: Scale, onRefresh: Action?, onOpen: Action?) {
    val on = GlanceTheme.colors.onErrorContainer
    WidgetSurface(onOpen, background = GlanceTheme.colors.errorContainer) {
        CardTitle(row, sc, GlanceTheme.colors.error, on, refreshing, onRefresh)
        Spacer(GlanceModifier.defaultWeight())
        Text(row.reason, maxLines = 1, style = TextStyle(color = on, fontSize = sc.big, fontWeight = FontWeight.Bold))
        row.error?.let { Text(it, maxLines = 2, style = TextStyle(color = on, fontSize = sc.label)) }
        Spacer(GlanceModifier.defaultWeight())
        Text(
            row.lastSeenUpMillis?.let { "Last seen up ${Format.age(it, nowMillis)}" } ?: checkedText(row.checkedAtMillis, nowMillis, refreshing),
            maxLines = 1,
            style = TextStyle(color = on, fontSize = sc.label),
        )
    }
}

@Composable
private fun CardTitle(row: ServerSummary, sc: Scale, dot: ColorProvider, text: ColorProvider, refreshing: Boolean, onRefresh: Action?) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Dot(dot, sc.dot)
        Spacer(GlanceModifier.width(8.dp))
        Text(row.name, maxLines = 1, style = TextStyle(color = text, fontWeight = FontWeight.Bold, fontSize = sc.title), modifier = GlanceModifier.defaultWeight())
        RefreshButton(refreshing, onRefresh)
    }
}

private fun checkedText(checkedAt: Long?, nowMillis: Long, refreshing: Boolean): String = when {
    refreshing -> "Checking…"
    checkedAt == null -> "Not checked yet"
    else -> "Checked ${Format.age(checkedAt, nowMillis)}"
}

@Composable
private fun RefreshButton(refreshing: Boolean, onRefresh: Action?) {
    if (onRefresh == null && !refreshing) return
    Box(modifier = GlanceModifier.size(36.dp).let { m -> if (onRefresh != null && !refreshing) m.clickable(onRefresh) else m }, contentAlignment = Alignment.Center) {
        if (refreshing) {
            CircularProgressIndicator(modifier = GlanceModifier.size(18.dp), color = GlanceTheme.colors.onSurfaceVariant)
        } else {
            Image(ImageProvider(R.drawable.ic_refresh), contentDescription = "Refresh", modifier = GlanceModifier.size(22.dp))
        }
    }
}

@Composable
private fun WidgetSurface(
    onOpen: Action?,
    background: ColorProvider = GlanceTheme.colors.widgetBackground,
    horizontal: Dp = 16.dp,
    vertical: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    var modifier = GlanceModifier.fillMaxSize().appWidgetBackground().background(background).cornerRadius(20.dp).padding(horizontal = horizontal, vertical = vertical)
    if (onOpen != null) modifier = modifier.clickable(onOpen)
    Column(modifier = modifier) { content() }
}

@Composable
private fun Dot(color: ColorProvider, size: Dp) {
    Box(modifier = GlanceModifier.size(size).cornerRadius(size / 2).background(color)) {}
}

@Composable
private fun HeaderCell(text: String, sc: Scale) {
    Text(text, style = small(sc).copy(textAlign = TextAlign.End), modifier = GlanceModifier.width(sc.metricColumn))
}

@Composable
private fun MetricCell(metric: Metric, sc: Scale) {
    val alert = metric.tone == Tone.WARNING || metric.tone == Tone.CRITICAL
    Text(
        Format.percent(metric.percent),
        style = TextStyle(color = valueColor(metric.tone), fontSize = sc.body, fontWeight = if (alert) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.End),
        modifier = GlanceModifier.width(sc.metricColumn),
    )
}

@Composable
private fun BigMetric(label: String, metric: Metric, sc: Scale, showBar: Boolean, modifier: GlanceModifier) {
    Column(modifier = modifier) {
        Text(label, maxLines = 1, style = small(sc))
        Text(Format.percent(metric.percent), maxLines = 1, style = TextStyle(color = valueColor(metric.tone), fontSize = sc.big, fontWeight = FontWeight.Bold))
        if (showBar) {
            Spacer(GlanceModifier.height(4.dp))
            LinearProgressIndicator(
                progress = ((metric.percent ?: 0.0) / 100).toFloat().coerceIn(0f, 1f),
                color = barColor(metric.tone),
                backgroundColor = GlanceTheme.colors.surfaceVariant,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(3.dp),
            )
        }
    }
}

@Composable
private fun small(sc: Scale) = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = sc.label)
