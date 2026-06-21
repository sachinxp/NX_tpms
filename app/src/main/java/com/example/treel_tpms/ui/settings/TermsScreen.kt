package com.example.treel_tpms.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.treel_tpms.ui.theme.*

@Composable
fun TermsScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(DarkSlate).windowInsetsPadding(WindowInsets.systemBars)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().background(DarkSlateLight)
                .padding(horizontal = Spacing.sm, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = AppColors.labelSecondary, modifier = Modifier.size(IconSize.md))
            }
            Spacer(Modifier.width(Spacing.sm))
            Icon(Icons.Default.Gavel, null, tint = AppColors.accent, modifier = Modifier.size(IconSize.md))
            Spacer(Modifier.width(Spacing.sm))
            Text("TERMS & LICENCE", color = AppColors.labelSecondary, fontSize = FontSize.subhead, fontWeight = FontWeight.SemiBold, fontFamily = AppFont.family)
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .padding(Spacing.lg)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            Text(
                "NX TPMS",
                color = AppColors.labelPrimary,
                fontSize = FontSize.title3,
                fontWeight = FontWeight.Bold,
                fontFamily = AppFont.family
            )

            Section(
                "Open source",
                "NX TPMS is free, open-source software released under the MIT License. " +
                    "You are free to use, modify, and distribute it under those terms."
            )
            Section(
                "No warranty / no liability",
                "The software is provided \"as is\", without warranty of any kind, express or implied. " +
                    "To the maximum extent permitted by law, the authors and contributors accept no " +
                    "liability for any loss or damage arising from the use of, or inability to use, this software."
            )
            Section(
                "Safety notice",
                "This app is a convenience and informational tool only. It must not be relied upon as the " +
                    "sole means of monitoring tyre pressure, temperature, or vehicle safety. Bluetooth signals " +
                    "can be delayed or missed and readings may be inaccurate. Always confirm tyre pressure with " +
                    "a calibrated gauge and follow your vehicle manufacturer's guidance."
            )
            Section(
                "Trademarks & brand names",
                "All product names, brand names, logos, and trademarks are the property of their respective " +
                    "owners. Any third-party brand, manufacturer, product, or device names referenced in this " +
                    "application are used for identification and compatibility reference only. Such references " +
                    "do not imply any affiliation with, endorsement by, or sponsorship from the respective owners. " +
                    "This project is an independent, non-commercial, community effort and is not affiliated with " +
                    "any referenced brand."
            )

            Text(
                "By using this application you acknowledge and accept these terms.",
                color = AppColors.labelTertiary,
                fontSize = FontSize.footnote,
                fontFamily = AppFont.family
            )
        }
    }
}

@Composable
private fun Section(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.field))
            .background(AppColors.surface)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text(
            title,
            color = AppColors.labelPrimary,
            fontSize = FontSize.subhead,
            fontWeight = FontWeight.SemiBold,
            fontFamily = AppFont.family
        )
        Text(
            body,
            color = AppColors.labelSecondary,
            fontSize = FontSize.footnote,
            fontFamily = AppFont.family
        )
    }
}
