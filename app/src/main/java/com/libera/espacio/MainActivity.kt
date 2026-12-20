package com.libera.espacio

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.libera.espacio.ui.LiberaRoot
import com.libera.espacio.ui.MainViewModel
import com.libera.espacio.ui.theme.LiberaTheme

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val legacyPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            vm.refreshAccess()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            LiberaTheme {
                LiberaRoot(
                    vm = vm,
                    onRequestStorage = { requestStorageAccess() },
                    onOpenUsageSettings = { openUsageSettings() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshAccess()
    }

    private fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName"),
                    )
                )
            } catch (e: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (e2: Exception) {
                    // este teléfono no tiene esa pantalla de ajustes
                }
            }
        } else {
            legacyPermissions.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                )
            )
        }
    }

    private fun openUsageSettings() {
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (e2: Exception) {
                // este teléfono no tiene esa pantalla de ajustes
            }
        }
    }
}
