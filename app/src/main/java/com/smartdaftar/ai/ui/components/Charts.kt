package com.smartdaftar.ai.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smartdaftar.ai.data.repository.CategorySpending
import com.smartdaftar.ai.data.repository.DailyFlowPoint
import com.smartdaftar.ai.domain.MoneyMath
import com.smartdaftar.ai.ui.theme.LocalFinanceColors
import kotlin.math.max

fun parseHexColor(hex: String, fallback: Color = Color(0xFF647470)): Color =
    runCatching { Color(AndroidColor.parseColor(hex)) }.getOrDefault(fallback)

@Composable
fun IncomeExpenseBarChart(
    points: List<DailyFlowPoint>,
    currencySymbol: String,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier
) {
    val fin = LocalFinanceColors.current
    var selectedIdx by remember(points) { mutableIntStateOf(points.lastIndex.coerceAtLeast(0)) }
    val maxVal = max(
        points.maxOfOrNull { max(it.incomeBaseMinor, it.expenseBaseMinor) } ?: 1L,
        1L
    )

    Column(modifier = modifier.fillMaxWidth()) {
        val selected = points.getOrNull(selectedIdx)
        if (selected != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(selected.dayLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "دخل: ${if (hideAmounts) "•••" else MoneyMath.formatWithCurrency(selected.incomeBaseMinor, currencySymbol)}",
                        color = fin.income,
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        "مصروف: ${if (hideAmounts) "•••" else MoneyMath.formatWithCurrency(selected.expenseBaseMinor, currencySymbol)}",
                        color = fin.expense,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            points.forEachIndexed { idx, p ->
                val isSelected = idx == selectedIdx
                val incFrac = (p.incomeBaseMinor.toFloat() / maxVal.toFloat()).coerceIn(0.03f, 1f)
                val expFrac = (p.expenseBaseMinor.toFloat() / maxVal.toFloat()).coerceIn(0.03f, 1f)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
                        .clickable { selectedIdx = idx }
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                    ) {
                        val barW = (size.width * 0.28f).coerceAtMost(14.dp.toPx())
                        val gap = 4.dp.toPx()
                        val centerX = size.width / 2f
                        val incH = if (p.incomeBaseMinor == 0L) 3.dp.toPx() else size.height * incFrac
                        val expH = if (p.expenseBaseMinor == 0L) 3.dp.toPx() else size.height * expFrac

                        drawRoundRect(
                            color = fin.income,
                            topLeft = Offset(centerX - barW - gap / 2f, size.height - incH),
                            size = Size(barW, incH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                        drawRoundRect(
                            color = fin.expense,
                            topLeft = Offset(centerX + gap / 2f, size.height - expH),
                            size = Size(barW, expH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        p.dayLabel.substringBefore(" "),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun CategoryDonutChart(
    categories: List<CategorySpending>,
    currencySymbol: String,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier
) {
    if (categories.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(100.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "لا توجد مصاريف مسجلة في هذه الفترة",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    val top = categories.take(6)
    val total = top.sumOf { it.amountBaseMinor }.coerceAtLeast(1L)
    var selectedIdx by remember(top) { mutableIntStateOf(0) }
    val selected = top.getOrNull(selectedIdx) ?: top.first()

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(136.dp)) {
            Canvas(modifier = Modifier.size(136.dp)) {
                val strokeWidth = 22.dp.toPx()
                val pad = strokeWidth / 2f + 4.dp.toPx()
                val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                var startAngle = -90f
                top.forEachIndexed { idx, cat ->
                    val sweep = (cat.amountBaseMinor.toFloat() / total.toFloat()) * 360f
                    val isSel = idx == selectedIdx
                    drawArc(
                        color = parseHexColor(cat.colorHex),
                        startAngle = startAngle,
                        sweepAngle = (sweep - 2f).coerceAtLeast(1.5f),
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(
                            width = if (isSel) strokeWidth + 4.dp.toPx() else strokeWidth,
                            cap = StrokeCap.Butt
                        )
                    )
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${selected.percentage}%",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    selected.nameAr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(80.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            top.forEachIndexed { idx, cat ->
                val isSel = idx == selectedIdx
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { selectedIdx = idx }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(cat.colorHex))
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            cat.nameAr,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        if (hideAmounts) "•••" else MoneyMath.formatWithCurrency(cat.amountBaseMinor, currencySymbol),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun BalanceTrendLineChart(
    points: List<DailyFlowPoint>,
    currencySymbol: String,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillStart = lineColor.copy(alpha = 0.25f)
    val fillEnd = Color.Transparent

    if (points.size < 2) return
    val minVal = points.minOf { it.balanceBaseMinor }
    val maxVal = points.maxOf { it.balanceBaseMinor }
    val range = (maxVal - minVal).coerceAtLeast(1L)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val stepX = size.width / (points.size - 1).toFloat()
            val padY = 12.dp.toPx()
            val usableH = size.height - padY * 2
            val path = Path()
            val fillPath = Path()
            val offsets = points.mapIndexed { i, p ->
                val x = i * stepX
                val norm = (p.balanceBaseMinor - minVal).toFloat() / range.toFloat()
                val y = padY + usableH * (1f - norm)
                Offset(x, y)
            }
            offsets.forEachIndexed { i, pt ->
                if (i == 0) {
                    path.moveTo(pt.x, pt.y)
                    fillPath.moveTo(pt.x, size.height)
                    fillPath.lineTo(pt.x, pt.y)
                } else {
                    path.lineTo(pt.x, pt.y)
                    fillPath.lineTo(pt.x, pt.y)
                }
            }
            fillPath.lineTo(offsets.last().x, size.height)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(fillStart, fillEnd))
            )
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            offsets.forEach { pt ->
                drawCircle(color = lineColor, radius = 4.dp.toPx(), center = pt)
                drawCircle(color = Color.White, radius = 2.dp.toPx(), center = pt)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                points.first().dayLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                if (hideAmounts) "•••" else "الرصيد الحالي: ${MoneyMath.formatWithCurrency(points.last().balanceBaseMinor, currencySymbol)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = lineColor
            )
            Text(
                points.last().dayLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
