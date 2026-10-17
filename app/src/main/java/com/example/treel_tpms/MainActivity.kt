package com.example.treel_tpms

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.treel_tpms.service.BleMonitorService
import com.example.treel_tpms.ui.dashboard.DashboardScreen
import com.example.treel_tpms.ui.history.HistoryScreen
import com.example.treel_tpms.ui.sensorconfig.ExchangeTyresScreen
import com.example.treel_tpms.ui.sensorconfig.SensorConfigScreen
import com.example.treel_tpms.ui.settings.AlarmConfigScreen
import com.example.treel_tpms.ui.settings.PacketFormatScreen
import com.example.treel_tpms.ui.settings.ProfileManagerScreen
import com.example.treel_tpms.ui.settings.SensorManagementScreen
import com.example.treel_tpms.ui.settings.SensorTimeoutConfigScreen
import com.example.treel_tpms.ui.settings.SettingsScreen
import com.example.treel_tpms.ui.settings.TermsScreen
import com.example.treel_tpms.ui.settings.VehiclePhotoScreen
import com.example.treel_tpms.ui.theme.NxTpmsTheme
import com.example.treel_tpms.viewmodel.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Head units without Bluetooth use the ESP32 USB adapter: nothing to ask for, just start monitoring.
        val hasNativeBle = packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        if (hasBlePermissions() || !hasNativeBle) {
            startTpmsService()
        } else {
            requestBlePermissions()
        }

        promptEnableBluetoothIfOff()

        enableEdgeToEdge()
        applyImmersiveForOrientation()
        setContent {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val settingsState by settingsViewModel.settingsState.collectAsState()

            LaunchedEffect(settingsState?.orientationMode) {
                requestedOrientation = when (settingsState?.orientationMode) {
                    "portrait" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    "both" -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    else -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
            }

            LaunchedEffect(settingsState?.keepScreenOn) {
                if (settingsState?.keepScreenOn == true) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            NxTpmsTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TpmsNavHost()
                }
            }
        }
    }

    private val blePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        if (hasBlePermissions()) {
            startTpmsService()
        }
        promptEnableBluetoothIfOff()
    }

    private val enableBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* user handled the system enable dialog */ }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveForOrientation()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyImmersiveForOrientation()
    }

    private fun applyImmersiveForOrientation() {
        // Hide the status/notification bar only in landscape; show it in portrait.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        val isLandscape =
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (isLandscape) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    private fun promptEnableBluetoothIfOff() {
        val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        if (adapter != null && !adapter.isEnabled && hasBlePermissions()) {
            runCatching { enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
        }
    }

    private fun hasBlePermissions(): Boolean {
        val permissions = getBlePermissions()
        return permissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestBlePermissions() {
        blePermissionLauncher.launch(getBlePermissions())
    }

    private fun getBlePermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    private fun startTpmsService() {
        val serviceIntent = Intent(this, BleMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }
}

@Composable
fun TpmsNavHost() {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = "dashboard",
        enterTransition = {
            slideInHorizontally(
                initialOffsetX = { fullWidth -> fullWidth },
                animationSpec = tween(300, easing = FastOutSlowInEasing)
            )
        },
        exitTransition = {
            slideOutHorizontally(
                targetOffsetX = { fullWidth -> -fullWidth },
                animationSpec = tween(300, easing = FastOutSlowInEasing)
            )
        },
        popEnterTransition = {
            slideInHorizontally(
                initialOffsetX = { fullWidth -> -fullWidth },
                animationSpec = tween(300, easing = LinearOutSlowInEasing)
            )
        },
        popExitTransition = {
            slideOutHorizontally(
                targetOffsetX = { fullWidth -> fullWidth },
                animationSpec = tween(300, easing = LinearOutSlowInEasing)
            )
        }
    ) {
        composable("dashboard") {
            DashboardScreen(
                onNavigateToSettings = { navController.navigate("settings") },
                onNavigateToHistory = { navController.navigate("history") }
            )
        }
        composable("settings") {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onNavigateToAlarms = { navController.navigate("settings/alarms") },
                onNavigateToProfiles = { navController.navigate("settings/profiles") },
                onNavigateToPacketFormat = { navController.navigate("settings/packet") },
                onNavigateToTimeouts = { navController.navigate("settings/timeouts") },
                onNavigateToSensors = { navController.navigate("settings/sensors") },
                onNavigateToVehiclePhoto = { navController.navigate("settings/vehicle_photo") },
                onNavigateToTerms = { navController.navigate("settings/terms") },
                onNavigateToExchange = { navController.navigate("settings/exchange") }
            )
        }
        composable("settings/vehicle_photo") {
            VehiclePhotoScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/exchange") {
            ExchangeTyresScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/terms") {
            TermsScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/sensors") {
            SensorManagementScreen(
                onBack = { navController.popBackStack() },
                onNavigateToDiscovery = { navController.navigate("sensor_config") }
            )
        }
        composable("settings/alarms") {
            AlarmConfigScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/profiles") {
            ProfileManagerScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/packet") {
            PacketFormatScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/timeouts") {
            SensorTimeoutConfigScreen(onBack = { navController.popBackStack() })
        }
        composable("history") {
            HistoryScreen(onBack = { navController.popBackStack() })
        }
        composable("sensor_config") {
            SensorConfigScreen(onBack = { navController.popBackStack() })
        }
    }
}
