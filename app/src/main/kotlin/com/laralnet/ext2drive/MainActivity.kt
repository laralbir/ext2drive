package com.laralnet.ext2drive

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.laralnet.ext2drive.ui.Ext2DriveApp
import com.laralnet.ext2drive.ui.Ext2DriveViewModel
import com.laralnet.ext2drive.ui.UiOneShotEvent

class MainActivity : ComponentActivity() {

    private val viewModel: Ext2DriveViewModel by viewModels()

    private val safPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.registerExternalTreeUri(uri)
        }
    }

    private val targetedSafPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                viewModel.registerExternalTreeUri(uri)
            }
        }
    }

    private val authResolutionLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.handleGoogleAuthResult(result.data)
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(Unit) {
                viewModel.events.collect { event ->
                    when (event) {
                        is UiOneShotEvent.LaunchAuthIntent -> {
                            authResolutionLauncher.launch(
                                IntentSenderRequest.Builder(event.intentSender).build(),
                            )
                        }
                        is UiOneShotEvent.LaunchSystemIntent -> {
                            startActivity(event.intent)
                        }
                        is UiOneShotEvent.LaunchSafPicker -> {
                            val targetIntent = event.intent
                            if (targetIntent != null) {
                                runCatching {
                                    targetedSafPickerLauncher.launch(targetIntent)
                                }.onFailure {
                                    safPickerLauncher.launch(null)
                                }
                            } else {
                                safPickerLauncher.launch(null)
                            }
                        }
                        is UiOneShotEvent.ShowMessage -> {
                            snackbarHostState.showSnackbar(event.message)
                        }
                    }
                }
            }

            Ext2DriveApp(
                uiState = uiState,
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onOpenSafPicker = { safPickerLauncher.launch(null) },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkMountedExternalVolumes()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
