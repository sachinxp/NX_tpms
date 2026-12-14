package com.example.treel_tpms.update

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.delay

/** Put once on the dashboard: checks for updates when the app opens (then every 6 h) and offers to install. */
@Composable
fun UpdatePrompt(vm: UpdateViewModel = hiltViewModel()) {
    val state by vm.state.collectAsState()
    var dismissedCode by remember { mutableStateOf(-1) }

    LaunchedEffect(Unit) {
        while (true) {
            vm.check(force = false)
            delay(6 * 60 * 60 * 1000L)
        }
    }

    val ready = state as? UpdateManager.State.Ready
    if (ready != null && dismissedCode != ready.info.versionCode) {
        AlertDialog(
            onDismissRequest = { dismissedCode = ready.info.versionCode },
            title = { Text("Update ready") },
            text = {
                Text(
                    "Version ${ready.info.versionName} has been downloaded (you have ${vm.currentVersionName})." +
                        if (ready.info.notes.isNotBlank()) "\n\n${ready.info.notes}" else ""
                )
            },
            confirmButton = { TextButton(onClick = { vm.install() }) { Text("Install") } },
            dismissButton = { TextButton(onClick = { dismissedCode = ready.info.versionCode }) { Text("Later") } }
        )
    }
}
