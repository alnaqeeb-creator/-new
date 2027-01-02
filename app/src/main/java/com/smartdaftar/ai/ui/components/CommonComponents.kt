package com.smartdaftar.ai.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.db.PersonEntity
import com.smartdaftar.ai.data.db.TransactionEntity
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.domain.MoneyMath
import com.smartdaftar.ai.ui.theme.LocalFinanceColors

fun categoryIcon(name: String?): ImageVector = when (name) {
    "restaurant" -> Icons.Default.Restaurant
    "directions_car" -> Icons.Default.DirectionsCar
    "medical_services" -> Icons.Default.MedicalServices
    "checkroom" -> Icons.Default.Checkroom
    "wifi" -> Icons.Default.Wifi
    "home" -> Icons.Default.Home
    "school" -> Icons.Default.School
    "movie" -> Icons.Default.Movie
    "family_restroom" -> Icons.Default.FamilyRestroom
    "payments" -> Icons.Default.Payments
    "add_card" -> Icons.Default.AddCard
    "work" -> Icons.Default.Work
    "card_giftcard" -> Icons.Default.CardGiftcard
    "replay" -> Icons.Default.Replay
    "savings" -> Icons.Default.Savings
    else -> Icons.Default.MoreHoriz
}

@Composable
fun maskedMoney(minor: Long, symbol: String, hide: Boolean): String =
    if (hide) "•••• $symbol" else MoneyMath.formatWithCurrency(minor, symbol)

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val fin = LocalFinanceColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, fin.cardBorder)
    ) {
        Box(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
fun KpiMiniCard(
    title: String,
    value: String,
    accent: Color,
    container: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null
) {
    val fin = LocalFinanceColors.current
    Card(
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, fin.cardBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(container),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun TransactionRowItem(
    tx: TransactionEntity,
    currency: CurrencyEntity?,
    category: CategoryEntity?,
    person: PersonEntity?,
    hideAmounts: Boolean,
    onClick: () -> Unit
) {
    val fin = LocalFinanceColors.current
    val type = runCatching { TransactionType.valueOf(tx.type) }.getOrDefault(TransactionType.EXPENSE)
    val (tint, bg, sign, icon) = when (type) {
        TransactionType.INCOME -> Quad(fin.income, fin.incomeContainer, "+", Icons.Default.ArrowDownward)
        TransactionType.EXPENSE -> Quad(fin.expense, fin.expenseContainer, "-", Icons.Default.ArrowUpward)
        TransactionType.DEBT_LENT -> Quad(fin.debtLent, fin.debtLentContainer, "", Icons.Default.SwapHoriz)
        TransactionType.DEBT_BORROWED -> Quad(fin.debtBorrowed, fin.debtBorrowedContainer, "", Icons.Default.AccountBalanceWallet)
        TransactionType.REPAYMENT_RECEIVED -> Quad(fin.repayment, fin.repaymentContainer, "+", Icons.Default.Replay)
        TransactionType.REPAYMENT_PAID -> Quad(fin.repayment, fin.repaymentContainer, "-", Icons.Default.Replay)
    }
    val currSym = currency?.symbol ?: tx.currencyCode
    val meta = buildString {
        append(type.labelAr)
        if (person != null) append(" • ${person.name}")
        else if (category != null) append(" • ${category.nameAr}")
        append(" • ${DateUtils.formatDate(tx.timestamp)}")
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, fin.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (category != null) parseHexColor(category.colorHex).copy(alpha = 0.16f) else bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (category != null) categoryIcon(category.iconName) else icon,
                    contentDescription = null,
                    tint = if (category != null) parseHexColor(category.colorHex) else tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    tx.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (hideAmounts) "•••" else "$sign${MoneyMath.formatWithCurrency(tx.amountMinor, currSym)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tint
                )
                if (tx.dueDate != null && type.isDebt && DateUtils.isOverdue(tx.dueDate)) {
                    Text(
                        "متأخر",
                        style = MaterialTheme.typography.labelSmall,
                        color = fin.expense,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyPlaceholder(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Default.AccountBalanceWallet
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
