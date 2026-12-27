package com.bentech.parscall.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.components.AvatarWithGlow
import com.bentech.parscall.ui.components.GlassCard
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallSpacing
import com.bentech.parscall.ui.theme.ParsCallTheme
import com.bentech.parscall.ui.theme.ParsCallTypography

@Composable
fun SettingsScreen(
    displayName: String,
    username: String,
    email: String,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onOpenBlockedUsers: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
) {
    var highQuality by remember { mutableStateOf(true) }
    var noiseEnhancement by remember { mutableStateOf(true) }
    var dataSaver by remember { mutableStateOf(false) }
    var showOnlineStatus by remember { mutableStateOf(false) }
    var darkAppearance by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ParsCallColors.bgBase)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ParsCallSpacing.x5, vertical = ParsCallSpacing.x4),
        verticalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("تنظیمات", color = ParsCallColors.textPrimary, style = ParsCallTypography.headlineLarge)
            TextButton(onClick = onBack) { Text("بازگشت") }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3),
            ) {
                AvatarWithGlow(
                    initials = displayName.take(2),
                    size = 58.dp,
                    contentDescription = "تصویر حساب $displayName",
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(displayName, color = ParsCallColors.textPrimary, style = ParsCallTypography.titleLarge)
                    Text("@$username", color = ParsCallColors.textSecondary, style = ParsCallTypography.bodyMedium)
                    Text(email, color = ParsCallColors.textMuted, style = ParsCallTypography.labelSmall)
                }
            }
        }

        SettingsGroup(title = "حساب") {
            SettingsInfoRow("شناسهٔ کاربری", "@$username")
            SettingsInfoRow("ایمیل", email)
            SettingsActionRow("مدیریت حساب", "مشاهدهٔ اطلاعات حساب") {}
        }

        SettingsGroup(title = "تماس‌ها") {
            SettingsToggleRow(
                title = "کیفیت بالاتر تماس",
                subtitle = "استفاده از کیفیت رسانه متناسب با شبکه",
                checked = highQuality,
                onCheckedChange = { highQuality = it },
            )
            SettingsToggleRow(
                title = "بهبود صدای ورودی",
                subtitle = "تنظیمات پردازش صدا در صورت پشتیبانی دستگاه",
                checked = noiseEnhancement,
                onCheckedChange = { noiseEnhancement = it },
            )
            SettingsToggleRow(
                title = "صرفه‌جویی داده",
                subtitle = "کاهش مصرف شبکه در شرایط محدود",
                checked = dataSaver,
                onCheckedChange = { dataSaver = it },
            )
        }

        SettingsGroup(title = "حریم خصوصی") {
            SettingsToggleRow(
                title = "نمایش وضعیت آنلاین",
                subtitle = "وضعیت حضور برای سایر کاربران نمایش داده نشود",
                checked = showOnlineStatus,
                onCheckedChange = { showOnlineStatus = it },
            )
            SettingsActionRow("کاربران مسدودشده", "مدیریت فهرست مسدودی‌ها", onOpenBlockedUsers)
            SettingsActionRow("تنظیمات حریم خصوصی", "گزینه‌های کنترل تماس", onOpenPrivacy)
        }

        SettingsGroup(title = "ظاهر") {
            SettingsToggleRow(
                title = "تم تیره",
                subtitle = "ظاهر پیش‌فرض Pars Call",
                checked = darkAppearance,
                onCheckedChange = { darkAppearance = it },
            )
        }

        SettingsGroup(title = "درباره") {
            SettingsInfoRow("نسخه", "0.1.0")
            SettingsInfoRow("محصول", "Pars Call · تماس صوتی و تصویری")
        }
        Spacer(Modifier.height(ParsCallSpacing.x3))
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ParsCallSpacing.x2)) {
        Text(
            text = title,
            color = ParsCallColors.purple2,
            style = ParsCallTypography.titleLarge,
        )
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = ParsCallSpacing.x3,
            content = content,
        )
    }
}

@Composable
private fun SettingsInfoRow(
    title: String,
    value: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
    ) {
        Text(title, color = ParsCallColors.textSecondary, style = ParsCallTypography.labelSmall)
        Text(value, color = ParsCallColors.textPrimary, style = ParsCallTypography.bodyLarge)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = ParsCallColors.textPrimary, style = ParsCallTypography.bodyLarge)
            Text(subtitle, color = ParsCallColors.textSecondary, style = ParsCallTypography.labelSmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Text(title, color = ParsCallColors.textPrimary, style = ParsCallTypography.bodyLarge)
        Text(subtitle, color = ParsCallColors.textSecondary, style = ParsCallTypography.labelSmall)
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SettingsScreenPreview() {
    ParsCallTheme {
        SettingsScreen(
            displayName = "آرمان رضایی",
            username = "arman_01",
            email = "arman@example.com",
        )
    }
}
