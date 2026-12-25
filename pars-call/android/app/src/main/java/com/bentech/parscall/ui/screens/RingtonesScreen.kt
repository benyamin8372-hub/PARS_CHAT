package com.bentech.parscall.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.components.GlassCard
import com.bentech.parscall.ui.components.VoiceWaveform
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallSpacing
import com.bentech.parscall.ui.theme.ParsCallTheme
import com.bentech.parscall.ui.theme.ParsCallTypography

private data class RingtoneItem(
    val id: String,
    val name: String,
    val category: String,
    val duration: String,
)

private val ringtoneCatalog = listOf(
    RingtoneItem("aurora", "Aurora Ring", "الکترونیک", "00:18"),
    RingtoneItem("soft-piano", "Soft Piano", "مینیمال", "00:22"),
    RingtoneItem("forest", "Forest Morning", "طبیعت", "00:16"),
    RingtoneItem("crystal", "Crystal Tone", "مینیمال", "00:14"),
    RingtoneItem("starlight", "Starlight", "الکترونیک", "00:20"),
)

@Composable
fun RingtonesScreen(
    onBack: () -> Unit,
    onRingtoneSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val categories = listOf("همه", "مینیمال", "طبیعت", "الکترونیک")
    var selectedCategory by remember { mutableStateOf("همه") }
    var selectedTone by remember { mutableStateOf("aurora") }
    var playingTone by remember { mutableStateOf<String?>(null) }

    val visibleTones = ringtoneCatalog.filter {
        selectedCategory == "همه" || it.category == selectedCategory
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ParsCallColors.bgBase)
            .padding(horizontal = ParsCallSpacing.x5, vertical = ParsCallSpacing.x4),
        verticalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("آهنگ‌های زنگ", color = ParsCallColors.textPrimary, style = ParsCallTypography.headlineLarge)
                Text("انتخاب صدای تماس ورودی", color = ParsCallColors.textSecondary, style = ParsCallTypography.bodyMedium)
            }
            TextButton(onClick = onBack) { Text("بازگشت") }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            categories.forEach { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { selectedCategory = category },
                    label = { Text(category) },
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3),
        ) {
            items(visibleTones, key = { it.id }) { tone ->
                val isSelected = selectedTone == tone.id
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = ParsCallSpacing.x3,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tone.name,
                                color = ParsCallColors.textPrimary,
                                style = ParsCallTypography.titleLarge,
                            )
                            Text(
                                text = "${tone.category} · ${tone.duration}",
                                color = ParsCallColors.textSecondary,
                                style = ParsCallTypography.labelSmall,
                            )
                        }
                        VoiceWaveform(
                            modifier = Modifier.width(64.dp).height(22.dp),
                            bars = 10,
                            color = ParsCallColors.gold,
                            maximumHeight = 18.dp,
                        )
                        TextButton(
                            onClick = { playingTone = if (playingTone == tone.id) null else tone.id },
                        ) {
                            Text(if (playingTone == tone.id) "توقف" else "پخش")
                        }
                        TextButton(
                            onClick = {
                                selectedTone = tone.id
                                onRingtoneSelected(tone.id)
                            },
                        ) {
                            Text(if (isSelected) "انتخاب‌شده" else "انتخاب")
                        }
                    }
                }
            }
        }

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = ParsCallSpacing.x3,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3),
            ) {
                Text("♫", color = ParsCallColors.gold, style = ParsCallTypography.headlineMed)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ringtoneCatalog.firstOrNull { it.id == selectedTone }?.name ?: "بدون انتخاب",
                        color = ParsCallColors.textPrimary,
                        style = ParsCallTypography.titleLarge,
                    )
                    Text("آهنگ زنگ فعلی", color = ParsCallColors.textSecondary, style = ParsCallTypography.labelSmall)
                }
                VoiceWaveform(
                    modifier = Modifier.width(80.dp).height(24.dp),
                    bars = 12,
                    maximumHeight = 20.dp,
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun RingtonesScreenPreview() {
    ParsCallTheme {
        RingtonesScreen(onBack = {}, onRingtoneSelected = {})
    }
}
