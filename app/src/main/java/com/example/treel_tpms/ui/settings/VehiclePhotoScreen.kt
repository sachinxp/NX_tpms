package com.example.treel_tpms.ui.settings

import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.treel_tpms.R
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.SettingsViewModel
import java.io.File

@Composable
fun VehiclePhotoScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val settings by viewModel.settingsState.collectAsState()
    val currentPath = settings?.carPhotoPath

    val pickMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val file = File(context.filesDir, "car_photo_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
                currentPath?.let { old -> runCatching { File(old).delete() } }
                viewModel.setCarPhotoPath(file.absolutePath)
            }
        }
    }

    val onPick = { pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val onRemove = {
        currentPath?.let { runCatching { File(it).delete() } }
        viewModel.setCarPhotoPath(null)
    }

    val isPortrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT

    Column(
        modifier = Modifier.fillMaxSize().background(DarkSlate).windowInsetsPadding(WindowInsets.systemBars)
    ) {
        TopBar(onBack = onBack)

        if (isPortrait) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(Spacing.lg).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                PhotoPreview(path = currentPath, modifier = Modifier.fillMaxWidth().height(200.dp))
                PhotoControls(currentPath = currentPath, onPick = onPick, onRemove = onRemove)
            }
        } else {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(Spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                PhotoPreview(path = currentPath, modifier = Modifier.weight(0.45f).fillMaxHeight())
                Column(
                    modifier = Modifier.weight(0.55f).fillMaxHeight().verticalScroll(rememberScrollState())
                ) {
                    PhotoControls(currentPath = currentPath, onPick = onPick, onRemove = onRemove)
                }
            }
        }
    }
}

@Composable
private fun PhotoPreview(path: String?, modifier: Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Radii.card))
            .background(AppColors.surface)
            .border(0.5.dp, AppColors.separator, RoundedCornerShape(Radii.card))
            .padding(Spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        val bmp = remember(path) {
            path?.let { File(it) }?.takeIf { it.exists() }
                ?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
        }
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Current vehicle photo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.ic_car_topdown),
                contentDescription = "Default vehicle",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun PhotoControls(currentPath: String?, onPick: () -> Unit, onRemove: () -> Unit) {
    Text(
        "Vehicle Photo",
        color = AppColors.labelPrimary,
        fontSize = FontSize.title3,
        fontWeight = FontWeight.Bold,
        fontFamily = AppFont.family
    )
    Spacer(Modifier.height(Spacing.sm))
    Text(
        "Use a clear top-down (bird's-eye) image of your vehicle so the tyre positions line up with the cards.",
        color = AppColors.labelSecondary,
        fontSize = FontSize.footnote,
        fontFamily = AppFont.family
    )

    Spacer(Modifier.height(Spacing.lg))
    GuidanceCard(
        title = "For the best result",
        lines = listOf(
            "Top-down angle, car centered and upright",
            "Plain or transparent background (no clutter)",
            "PNG with transparency looks best on the dark dashboard"
        )
    )

    Spacer(Modifier.height(Spacing.md))
    GuidanceCard(
        title = "How to remove the background",
        lines = listOf(
            "Android 14+: open the photo in Google Photos, long-press the car to lift it from the background, then save/share the cut-out.",
            "Or in Google Photos: Edit → Tools → Eraser/Cut-out.",
            "Or use a free web tool such as remove.bg, then pick the saved PNG here."
        )
    )

    Spacer(Modifier.height(Spacing.lg))
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        ActionButton(
            icon = Icons.Default.AddPhotoAlternate,
            label = if (currentPath == null) "Choose Photo" else "Replace Photo",
            tint = AppColors.accent,
            modifier = Modifier.weight(1f),
            onClick = onPick
        )
        if (currentPath != null) {
            ActionButton(
                icon = Icons.Default.Delete,
                label = "Remove",
                tint = AppColors.danger,
                modifier = Modifier.weight(1f),
                onClick = onRemove
            )
        }
    }
}

@Composable
private fun GuidanceCard(title: String, lines: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.field))
            .background(AppColors.surface)
            .padding(Spacing.md)
    ) {
        Text(
            title,
            color = AppColors.labelPrimary,
            fontSize = FontSize.subhead,
            fontWeight = FontWeight.SemiBold,
            fontFamily = AppFont.family
        )
        Spacer(Modifier.height(Spacing.sm))
        lines.forEach { line ->
            Row(modifier = Modifier.padding(vertical = 3.dp)) {
                Text("•  ", color = AppColors.accent, fontSize = FontSize.footnote, fontFamily = AppFont.family)
                Text(
                    line,
                    color = AppColors.labelSecondary,
                    fontSize = FontSize.footnote,
                    fontFamily = AppFont.family
                )
            }
        }
    }
}

@Composable
private fun ActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(Radii.field))
            .background(tint.copy(alpha = 0.14f))
            .border(0.5.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(Radii.field))
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(IconSize.md))
        Spacer(Modifier.width(Spacing.sm))
        Text(label, color = tint, fontSize = FontSize.subhead, fontWeight = FontWeight.SemiBold, fontFamily = AppFont.family)
    }
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(DarkSlateLight).padding(horizontal = Spacing.sm, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = AppColors.labelSecondary, modifier = Modifier.size(IconSize.md))
        }
        Spacer(Modifier.width(Spacing.sm))
        Icon(Icons.Default.DirectionsCar, null, tint = AppColors.accent, modifier = Modifier.size(IconSize.md))
        Spacer(Modifier.width(Spacing.sm))
        Text("VEHICLE PHOTO", color = AppColors.labelSecondary, fontSize = FontSize.subhead, fontWeight = FontWeight.SemiBold, fontFamily = AppFont.family)
    }
}
