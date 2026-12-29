package com.ai1.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai1.viewmodel.CostsUiState
import java.util.Locale

@Composable
fun CostsScreen(
    uiState: CostsUiState,
    onInrRateChange: (String) -> Unit,
    onUsersChange: (String) -> Unit,
    onQuestionsPerDayChange: (String) -> Unit,
    onSetDailyLimit: (Double) -> Unit,
    onClearCacheClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inrRate = uiState.inrRate
    val spentInr = uiState.spentUsd * inrRate
    val limitInr = uiState.dailyLimitUsd * inrRate
    val budgetProgress = if (uiState.dailyLimitUsd > 0) {
        (uiState.spentUsd / uiState.dailyLimitUsd).toFloat().coerceIn(0f, 1f)
    } else 1f
    val isOver = uiState.spentUsd >= uiState.dailyLimitUsd

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Costs (Debug)",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        // Daily Budget Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Today's spend", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = String.format(
                            Locale.US,
                            "₹%.3f / ₹%.2f  ($%.5f / $%.4f)",
                            spentInr, limitInr, uiState.spentUsd, uiState.dailyLimitUsd
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }

                LinearProgressIndicator(
                    progress = { budgetProgress },
                    color = if (isOver) MaterialTheme.colorScheme.error else Color(0xFF157447),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                )

                // Quick limit chips (lets you test OverBudget easily!)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Limit:", style = MaterialTheme.typography.labelSmall)
                    listOf(0.02, 0.0005, 0.10).forEach { lim ->
                        FilterChip(
                            selected = uiState.dailyLimitUsd == lim,
                            onClick = { onSetDailyLimit(lim) },
                            label = { Text("$lim USD") }
                        )
                    }
                }
            }
        }

        // Three small cards: cache rate, cache hits, avg cost per answer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricMiniCard(
                title = "Cache rate",
                value = String.format(Locale.US, "%.0f%%", uiState.cacheRate * 100),
                subtitle = "of input cached",
                modifier = Modifier.weight(1f)
            )
            MetricMiniCard(
                title = "Free hits",
                value = "${uiState.cacheHits}",
                subtitle = "answers cached",
                modifier = Modifier.weight(1f)
            )
            MetricMiniCard(
                title = "Avg answer",
                value = String.format(Locale.US, "₹%.3f", uiState.avgAnswerCostUsd * inrRate),
                subtitle = String.format(Locale.US, "$%.5f", uiState.avgAnswerCostUsd),
                modifier = Modifier.weight(1f)
            )
        }

        // By-feature breakdown bars
        if (uiState.featureShares.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Spend by feature", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    uiState.featureShares.forEach { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(item.feature, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%.0f%% · ₹%.3f ($%.5f)",
                                        item.share * 100f,
                                        item.usd * inrRate,
                                        item.usd
                                    ),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(item.share.coerceAtLeast(0.03f))
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color(0xFF157447))
                                )
                            }
                        }
                    }
                }
            }
        }

        // "What if" monthly calculator
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("\"What if\" monthly calculator", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.whatIfUsersInput,
                        onValueChange = onUsersChange,
                        label = { Text("Users") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = uiState.whatIfQuestionsPerDayInput,
                        onValueChange = onQuestionsPerDayChange,
                        label = { Text("Q / user / day") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = uiState.inrPerUsdInput,
                        onValueChange = onInrRateChange,
                        label = { Text("1 USD = ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                val monthlyUsd = uiState.whatIfMonthlyUsd
                val monthlyInr = monthlyUsd * inrRate
                Text(
                    text = String.format(
                        Locale.US,
                        "Estimated 30-day bill: $%.2f  (₹%.0f)",
                        monthlyUsd, monthlyInr
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        OutlinedButton(
            onClick = onClearCacheClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Clear AnswerCache")
        }

        // Last 20 calls
        if (uiState.recentCalls.isNotEmpty()) {
            Text("Last 20 calls", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            uiState.recentCalls.forEach { c ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(c.feature, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                text = "in ${c.input} · cached ${c.cached} · out ${c.output}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "$%.5f", c.usd),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun MetricMiniCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}