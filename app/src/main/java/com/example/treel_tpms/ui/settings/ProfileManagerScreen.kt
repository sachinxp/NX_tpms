package com.example.treel_tpms.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.treel_tpms.data.db.entities.VehicleProfileEntity
import com.example.treel_tpms.ui.theme.*
import com.example.treel_tpms.viewmodel.ProfileViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val glassShape = RoundedCornerShape(14.dp)

@Composable
fun ProfileManagerScreen(
    onBack: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val profiles by viewModel.allProfiles.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().background(DarkSlate).windowInsetsPadding(WindowInsets.systemBars)
    ) {
        ProfileStatusBar(onBack = onBack)

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(profiles) { profile ->
                ProfileCard(
                    profile = profile,
                    onSelect = { viewModel.selectProfile(profile.profileId) },
                    onDelete = { viewModel.deleteProfile(profile.profileId) }
                )
            }
            item {
                AddProfileCard(onClick = { showAddDialog = true })
            }
        }
    }

    if (showAddDialog) {
        AddProfileDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name ->
                if (name.isNotBlank()) { viewModel.addProfile(name); showAddDialog = false }
            }
        )
    }
}

@Composable
private fun ProfileStatusBar(onBack: () -> Unit) {
    val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    Row(
        modifier = Modifier.fillMaxWidth().background(DarkSlateLight).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.ArrowBack, "Back", tint = NeonGreen.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text("VEHICLE PROFILES", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
        Spacer(Modifier.weight(1f))
        Text(timeFormat.format(Date()), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun ProfileCard(profile: VehicleProfileEntity, onSelect: () -> Unit, onDelete: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().clip(glassShape).background(GlassWhite).border(0.5.dp, Color.White.copy(alpha = 0.06f), glassShape)
            .clickable(onClick = onSelect).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(profile.name, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Text("Profile #${profile.profileId}", color = Color.White.copy(alpha = 0.35f), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (profile.isActive) {
                    Icon(Icons.Default.CheckCircle, "Active", tint = StatusGreen, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Delete, "Delete", tint = StatusRed.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AddProfileCard(onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().clip(glassShape).background(GlassWhite).border(0.5.dp, NeonGreen.copy(alpha = 0.15f), glassShape)
            .clickable(onClick = onClick).padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Add, null, tint = NeonGreen.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("ADD VEHICLE", color = NeonGreen.copy(alpha = 0.6f), fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AddProfileDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSlateLight,
        titleContentColor = Color.White,
        textContentColor = Color.White.copy(alpha = 0.7f),
        title = { Text("New Profile", fontFamily = FontFamily.Monospace) },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Vehicle Name") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonGreen, cursorColor = NeonGreen,
                    focusedLabelColor = NeonGreen
                )
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text("ADD", color = NeonGreen) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL", color = Color.White.copy(alpha = 0.5f)) }
        }
    )
}
