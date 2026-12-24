package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BorderNeutral
import com.example.ui.theme.DangerLight
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.InfoLight
import com.example.ui.theme.PrimaryLime
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSecondary
import com.example.ui.theme.SwitchUncheckedBorder
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningLight
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import kotlin.math.abs

@Composable
fun messSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    checkedBorderColor = MaterialTheme.colorScheme.primary,
    uncheckedThumbColor = TextSecondary,
    uncheckedTrackColor = SurfaceElevated,
    uncheckedBorderColor = SwitchUncheckedBorder,
    disabledCheckedThumbColor = BgPrimary,
    disabledCheckedTrackColor = PrimaryLime.copy(alpha = 0.5f),
    disabledCheckedBorderColor = PrimaryLime.copy(alpha = 0.5f),
    disabledUncheckedThumbColor = TextDisabled,
    disabledUncheckedTrackColor = SurfaceSecondary,
    disabledUncheckedBorderColor = MaterialTheme.colorScheme.outline
)

@Composable
fun messDangerButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = SemanticDanger,
    contentColor = MaterialTheme.colorScheme.onError,
    disabledContainerColor = DangerLight,
    disabledContentColor = SemanticDanger.copy(alpha = 0.6f)
)

@Composable
fun messDangerOutlinedButtonColors(): ButtonColors = ButtonDefaults.outlinedButtonColors(
    contentColor = SemanticDanger,
    disabledContentColor = SemanticDanger.copy(alpha = 0.55f)
)

@Composable
fun messDangerOutlinedBorder(enabled: Boolean = true): BorderStroke = BorderStroke(
    width = 1.dp,
    color = if (enabled) SemanticDanger.copy(alpha = 0.72f) else MaterialTheme.colorScheme.outline
)

@Composable
fun messFilterChipColors(
    selectedContainerColor: Color = EmeraldLight,
    selectedContentColor: Color = MaterialTheme.colorScheme.primary
): SelectableChipColors = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceVariant,
    labelColor = MaterialTheme.colorScheme.onSurface,
    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContainerColor = selectedContainerColor,
    selectedLabelColor = selectedContentColor,
    selectedLeadingIconColor = selectedContentColor,
    disabledContainerColor = MaterialTheme.colorScheme.surface,
    disabledLabelColor = TextDisabled,
    disabledLeadingIconColor = TextDisabled,
    disabledSelectedContainerColor = selectedContainerColor.copy(alpha = 0.6f)
)

@Composable
fun messFilterChipBorder(
    enabled: Boolean,
    selected: Boolean,
    selectedBorderColor: Color = MaterialTheme.colorScheme.primary
): BorderStroke = FilterChipDefaults.filterChipBorder(
    enabled = enabled,
    selected = selected,
    borderColor = MaterialTheme.colorScheme.outline,
    selectedBorderColor = selectedBorderColor.copy(alpha = 0.75f),
    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
    disabledSelectedBorderColor = selectedBorderColor.copy(alpha = 0.4f),
    borderWidth = 1.dp,
    selectedBorderWidth = 1.25.dp
)

@Composable
fun messOutlinedTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    disabledTextColor = TextSecondary,
    errorTextColor = MaterialTheme.colorScheme.onSurface,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
    errorBorderColor = MaterialTheme.colorScheme.error,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledLabelColor = TextDisabled,
    focusedPlaceholderColor = TextDisabled,
    unfocusedPlaceholderColor = TextDisabled,
    disabledPlaceholderColor = TextDisabled,
    focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
    unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledLeadingIconColor = TextDisabled,
    focusedTrailingIconColor = MaterialTheme.colorScheme.primary,
    unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledTrailingIconColor = TextDisabled,
    cursorColor = MaterialTheme.colorScheme.primary
)

@Composable
fun MessCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = Color.Unspecified,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    content: @Composable ColumnScope.() -> Unit
) {
    val resolvedContentColor = contentColor.takeOrElse {
        contentColorFor(containerColor).takeOrElse { MaterialTheme.colorScheme.onSurface }
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = resolvedContentColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    accentBg: Color = EmeraldLight,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    MessCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accentBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusBadge(
    status: String,
    isBangla: Boolean,
    modifier: Modifier = Modifier
) {
    val normalized = status.trim().lowercase()
    val (bg, fg) = when (normalized) {
        "paid", "verified", "approved", "active", "recorded", "refunded" -> EmeraldLight to SemanticSuccess
        "pending", "partial", "corrected", "open", "partially_refunded" -> WarningLight to SemanticWarning
        "inactive", "paused", "disabled" -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        "unpaid", "rejected", "declined", "closed", "deleted" -> DangerLight to SemanticDanger
        "finalized", "held" -> InfoLight to SemanticInfo
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        modifier = modifier
    ) {
        Text(
            text = MessLabels.status(normalized, isBangla),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun CustomerAvatar(
    name: String,
    imageUrl: String?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val initials = remember(name) {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        when {
            parts.size >= 2 -> "${parts.first().first().uppercaseChar()}${parts.last().first().uppercaseChar()}"
            parts.size == 1 -> parts.first().take(2).uppercase()
            else -> "?"
        }
    }
    val (bgColor, fgColor) = remember(name) {
        val palettes = listOf(
            EmeraldLight to EmeraldPrimary,
            InfoLight to SemanticInfo,
            WarningLight to SemanticWarning
        )
        palettes[abs(name.hashCode()) % palettes.size]
    }
    val cleanUrl = remember(imageUrl) {
        imageUrl?.trim()?.takeIf {
            it.isNotEmpty() && (
                it.startsWith("https://") ||
                    it.startsWith("content://") ||
                    it.startsWith("file://")
                )
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (cleanUrl == null) {
            Text(
                text = initials,
                style = if (size >= 64.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = fgColor,
                maxLines = 1
            )
        } else {
            val context = LocalContext.current
            val sizePx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
            var showInitials by remember(cleanUrl) { mutableStateOf(true) }
            val request = remember(context, cleanUrl, sizePx) {
                ImageRequest.Builder(context)
                    .data(cleanUrl)
                    .size(sizePx, sizePx)
                    .precision(Precision.INEXACT)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(false)
                    .build()
            }
            if (showInitials) {
                Text(
                    text = initials,
                    style = if (size >= 64.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = fgColor,
                    maxLines = 1
                )
            }
            AsyncImage(
                model = request,
                contentDescription = "$name profile photo",
                contentScale = ContentScale.Crop,
                onLoading = { showInitials = true },
                onSuccess = { showInitials = false },
                onError = { showInitials = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (actionLabel != null && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Outlined.Inbox,
    modifier: Modifier = Modifier
) {
    MessCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(EmeraldLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

data class BarChartDatum(
    val label: String,
    val primaryValue: Long,
    val secondaryValue: Long = 0L
)

@Composable
fun FinancialBarChart(
    data: List<BarChartDatum>,
    primaryLegend: String,
    secondaryLegend: String,
    modifier: Modifier = Modifier
) {
    val maxVal = data.maxOfOrNull { maxOf(it.primaryValue, it.secondaryValue) }?.coerceAtLeast(100L) ?: 100L
    val primaryColor = EmeraldPrimary
    val secondaryColor = SemanticInfo
    val gridColor = BorderNeutral

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = primaryColor, label = primaryLegend)
            LegendDot(color = secondaryColor, label = secondaryLegend)
        }
        Spacer(modifier = Modifier.height(14.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
        ) {
            val w = size.width
            val h = size.height
            val gridSteps = 3
            for (i in 0..gridSteps) {
                val y = h * (i.toFloat() / gridSteps)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            if (data.isEmpty()) return@Canvas
            val groupWidth = w / data.size
            val barWidth = (groupWidth * 0.28f).coerceAtMost(24.dp.toPx())
            val gap = 4.dp.toPx()

            data.forEachIndexed { idx, item ->
                val centerX = groupWidth * idx + groupWidth / 2f
                val h1 = (item.primaryValue.toFloat() / maxVal.toFloat()) * (h - 8.dp.toPx())
                val h2 = (item.secondaryValue.toFloat() / maxVal.toFloat()) * (h - 8.dp.toPx())

                if (h1 > 0f) {
                    drawRoundRect(
                        color = primaryColor,
                        topLeft = Offset(centerX - barWidth - gap / 2f, h - h1),
                        size = Size(barWidth, h1),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                if (h2 > 0f) {
                    drawRoundRect(
                        color = secondaryColor,
                        topLeft = Offset(centerX + gap / 2f, h - h2),
                        size = Size(barWidth, h2),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            data.forEach { datum ->
                Text(
                    text = datum.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsoDatePickerField(
    label: String,
    value: String,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isBangla: Boolean = false,
    testTagPrefix: String = "date_picker"
) {
    var showDialog by remember { mutableStateOf(false) }
    val displayValue = remember(value) {
        if (value.isNotBlank()) BillingCalculator.formatDisplayDate(value) else ""
    }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = displayValue,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            colors = messOutlinedTextFieldColors(),
            trailingIcon = {
                IconButton(
                    onClick = { if (enabled) showDialog = true },
                    enabled = enabled
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = label
                    )
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_field")
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(enabled = enabled) { showDialog = true }
        )
    }

    if (showDialog) {
        val initialMillis = remember(value) {
            BillingCalculator.isoDateToUtcMillis(value) ?: System.currentTimeMillis()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            onDateSelected(BillingCalculator.millisToIsoDate(millis))
                        }
                        showDialog = false
                    }
                ) {
                    Text(if (isBangla) "নির্বাচন" else "Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(if (isBangla) "বাতিল" else "Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
fun DailyBillingBreakdownCard(
    breakdown: BillingCalculator.DailyBillingBreakdown,
    isBangla: Boolean,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    MessCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isBangla) "দৈনিক প্রোরেটেড বিলিং" else "Daily Prorated Billing",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${if (isBangla) "খাবার শুরু" else "Meal Start"}: ${breakdown.mealStartingDate}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "${BillingCalculator.formatBdt(breakdown.currentDailyRatePoisha)} / ${if (isBangla) "দিন" else "day"}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = if (isBangla) "যোগ্য বিলিং দিন" else "Eligible Days",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${breakdown.eligibleDaysCount} / ${breakdown.divisor} ${if (isBangla) "দিন" else "days"}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (breakdown.approvedAbsenceDaysCount > 0) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isBangla) "অনুমোদিত ছুটি" else "Approved Absences",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "-${breakdown.approvedAbsenceDaysCount} ${if (isBangla) "দিন বাদ" else "days excluded"}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SemanticWarning
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (isBangla) "জমাকৃত প্যাকেজ বিল" else "Accumulated Package",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = BillingCalculator.formatBdt(breakdown.accumulatedPackageBillPoisha),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (breakdown.days.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (expanded) {
                        if (isBangla) "দৈনিক তালিকা লুকান ▲" else "Hide Daily History ▲"
                    } else {
                        if (isBangla) "প্রতিদিনের বিস্তারিত তালিকা দেখুন (${breakdown.days.size} দিন) ▼" else "View Daily Breakdown (${breakdown.days.size} days) ▼"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    breakdown.days.forEach { day ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${day.dayNumber}. ${day.displayDate}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (day.isAbsence) {
                                        val absLabel = if (day.dailyChargePoisha > 0L) {
                                            val reasonPart = day.absenceReason?.takeIf { it.isNotBlank() }
                                                ?: (if (isBangla) "অনুমোদিত ছুটি (নির্দিষ্ট কর্তন প্রযোজ্য)" else "Approved Absence (fixed deduction)")
                                            "+${BillingCalculator.formatBdt(day.dailyChargePoisha)} • $reasonPart"
                                        } else {
                                            day.absenceReason ?: (if (isBangla) "ছুটি (বিল বাদ)" else "Absence (No charge)")
                                        }
                                        Text(
                                            text = absLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SemanticWarning
                                        )
                                    } else if (day.isNonDeductibleAbsence) {
                                        Text(
                                            text = "+${BillingCalculator.formatBdt(day.dailyChargePoisha)} • ${if (isBangla) "মাসে ৫ দিনের সীমা অতিক্রম" else "Over 5-day monthly limit (billed)"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SemanticWarning
                                        )
                                    } else {
                                        Text(
                                            text = "+${BillingCalculator.formatBdt(day.dailyChargePoisha)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SemanticSuccess
                                        )
                                    }
                                }
                                Text(
                                    text = "${if (isBangla) "মোট" else "Total"}: ${BillingCalculator.formatBdt(day.cumulativePackagePoisha)}",
                                    style = MaterialTheme.typography.labelMedium,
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
fun PaymentSenderInputField(
    method: String,
    value: String,
    onValueChange: (String) -> Unit,
    isBangla: Boolean,
    showValidationError: Boolean,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "payment_sender"
) {
    val spec = MessLabels.paymentSenderSpec(method)
    if (!spec.requiresSender) return

    val isValid = MessLabels.isValidPaymentSender(method, value)
    val errorText = if (showValidationError && !isValid) {
        if (isBangla) spec.validationErrorBn else spec.validationErrorEn
    } else {
        null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "${spec.helperLabel} *",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("${testTagPrefix}_helper")
        )
        OutlinedTextField(
            value = value,
            onValueChange = { raw ->
                val sanitized = if (spec.isBankAccount) {
                    raw.filter { it.isLetterOrDigit() || it == '-' || it == ' ' }.take(60)
                } else {
                    raw.filter { it.isDigit() || it == '+' || it == '-' || it == ' ' }.take(20)
                }
                onValueChange(sanitized)
            },
            placeholder = { Text(spec.placeholder) },
            keyboardOptions = KeyboardOptions(
                keyboardType = if (spec.isBankAccount) KeyboardType.Text else KeyboardType.Phone
            ),
            isError = errorText != null,
            supportingText = errorText?.let { msg -> { Text(msg) } },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_input")
        )
    }
}
