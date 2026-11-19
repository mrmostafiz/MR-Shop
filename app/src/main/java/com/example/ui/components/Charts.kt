package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.models.ChartPoint
import com.example.ui.theme.BrandYellow
import com.example.ui.theme.DueAmber
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.StockCyan
import com.example.utils.CurrencyFormatter
import com.example.utils.LocalAppStrings

@Composable
fun SalesVsExpensesChartCard(
    title: String,
    points: List<ChartPoint>,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LegendDot(color = PrimaryBlue, label = strings.salesLabel)
                    Spacer(modifier = Modifier.width(10.dp))
                    LegendDot(color = ExpenseCoral, label = strings.expensesLabel)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            val hasValues = points.any { it.sales > 0.0 || it.expenses > 0.0 }
            if (points.isEmpty() || !hasValues) {
                ChartEmptyState(strings.noDataYet)
            } else {
                val displayPoints = points.takeLast(7)
                val maxVal = displayPoints.maxOf { maxOf(it.sales, it.expenses) }.coerceAtLeast(1.0)
                val gridColor = MaterialTheme.colorScheme.outline

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    val h = size.height
                    val w = size.width
                    for (i in 0..3) {
                        val y = h * i / 3f
                        drawLine(
                            color = gridColor.copy(alpha = 0.5f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val groupW = w / displayPoints.size.coerceAtLeast(1)
                    val barW = (groupW * 0.28f).coerceAtMost(20.dp.toPx())
                    displayPoints.forEachIndexed { idx, pt ->
                        val centerX = groupW * idx + groupW / 2f
                        val sHeight = ((pt.sales / maxVal).toFloat() * (h - 8f)).coerceAtLeast(2f)
                        val eHeight = ((pt.expenses / maxVal).toFloat() * (h - 8f)).coerceAtLeast(2f)

                        if (pt.sales > 0) {
                            drawRoundRect(
                                color = PrimaryBlue,
                                topLeft = Offset(centerX - barW - 2f, h - sHeight),
                                size = Size(barW, sHeight),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                        }
                        if (pt.expenses > 0) {
                            drawRoundRect(
                                color = ExpenseCoral,
                                topLeft = Offset(centerX + 2f, h - eHeight),
                                size = Size(barW, eHeight),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceAround,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    displayPoints.forEach { pt ->
                        Text(
                            text = pt.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProfitTrendChartCard(
    title: String,
    points: List<ChartPoint>,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                LegendDot(color = ProfitEmerald, label = strings.profitLabel)
            }
            Spacer(modifier = Modifier.height(14.dp))
            val hasData = points.any { it.profit != 0.0 }
            if (points.isEmpty() || !hasData) {
                ChartEmptyState(strings.noDataYet)
            } else {
                val displayPoints = points.takeLast(10)
                val minP = displayPoints.minOf { it.profit }.coerceAtMost(0.0)
                val maxP = displayPoints.maxOf { it.profit }.coerceAtLeast(1.0)
                val span = (maxP - minP).coerceAtLeast(1.0)
                val gridColor = MaterialTheme.colorScheme.outline

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    for (i in 0..2) {
                        val y = h * i / 2f
                        drawLine(gridColor.copy(alpha = 0.5f), Offset(0f, y), Offset(w, y), 1.dp.toPx())
                    }
                    val path = Path()
                    val stepX = if (displayPoints.size > 1) w / (displayPoints.size - 1) else w / 2f
                    displayPoints.forEachIndexed { idx, pt ->
                        val x = if (displayPoints.size > 1) idx * stepX else w / 2f
                        val y = h - (((pt.profit - minP) / span).toFloat() * (h - 16f) + 8f)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = ProfitEmerald,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                    displayPoints.forEachIndexed { idx, pt ->
                        val x = if (displayPoints.size > 1) idx * stepX else w / 2f
                        val y = h - (((pt.profit - minP) / span).toFloat() * (h - 16f) + 8f)
                        drawCircle(color = Color.White, radius = 5.dp.toPx(), center = Offset(x, y))
                        drawCircle(color = ProfitEmerald, radius = 3.5.dp.toPx(), center = Offset(x, y))
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    displayPoints.firstOrNull()?.let {
                        Text(it.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    displayPoints.lastOrNull()?.let {
                        Text(it.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryBreakdownCard(
    title: String,
    items: List<Pair<String, Double>>,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val palette = listOf(PrimaryBlue, ExpenseCoral, ProfitEmerald, DueAmber, StockCyan, BrandYellow)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            val total = items.sumOf { it.second }
            if (items.isEmpty() || total <= 0.0) {
                ChartEmptyState(strings.noDataYet)
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Canvas(modifier = Modifier.size(110.dp)) {
                        var startAngle = -90f
                        items.forEachIndexed { idx, (_, amount) ->
                            val sweep = ((amount / total) * 360f).toFloat()
                            drawArc(
                                color = palette[idx % palette.size],
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = Stroke(width = 22.dp.toPx())
                            )
                            startAngle += sweep
                        }
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items.take(6).forEachIndexed { idx, (label, amount) ->
                            val pct = ((amount / total) * 100).toInt()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(palette[idx % palette.size])
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "$label ($pct%)",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = CurrencyFormatter.formatBdt(amount),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ChartEmptyState(message: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.BarChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
