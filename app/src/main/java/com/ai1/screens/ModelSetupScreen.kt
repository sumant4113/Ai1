package com.ai1.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ai1.models.ModelState
import com.ai1.viewmodel.ModelSetupUiState

@Composable
fun ModelSetupScreen(
    uiState: ModelSetupUiState,
    onWifiOnlyChange: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onCancelClick: () -> Unit,
    onStartChattingClick: () -> Unit,
    onDeleteModelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onDownloadClick()
    }

    fun requestPermissionAndDownload() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onDownloadClick()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Model setup",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (val state = uiState.modelState) {
                    is ModelState.NotDownloaded -> {
                        Text(
                            text = "This feature needs a ${uiState.totalMb} MB AI model. It stays on your phone.",
                            style = MaterialTheme.typography.bodyLarge
                        )

                        WifiOnlySwitchRow(
                            checked = uiState.wifiOnly,
                            onCheckedChange = onWifiOnlyChange
                        )

                        Button(
                            onClick = ::requestPermissionAndDownload,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Download")
                        }
                    }

                    is ModelState.Waiting -> {
                        Text(
                            text = if (uiState.wifiOnly) "Waiting for Wi-Fi…" else "Waiting for network…",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        WifiOnlySwitchRow(
                            checked = uiState.wifiOnly,
                            onCheckedChange = onWifiOnlyChange
                        )
                        OutlinedButton(
                            onClick = onCancelClick,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Cancel")
                        }
                    }

                    is ModelState.Downloading -> {
                        val progress = if (state.totalMb > 0) {
                            (state.doneMb.toFloat() / state.totalMb.toFloat()).coerceIn(0f, 1f)
                        } else 0f

                        Text(
                            text = "${state.doneMb} of ${state.totalMb} MB",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        WifiOnlySwitchRow(
                            checked = uiState.wifiOnly,
                            onCheckedChange = onWifiOnlyChange
                        )
                        OutlinedButton(
                            onClick = onCancelClick,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Cancel")
                        }
                    }

                    is ModelState.Checking -> {
                        Text(
                            text = "Checking the file…",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }

                    is ModelState.Ready -> {
                        Text(
                            text = "Model ready (${uiState.totalMb} MB verified)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF157447)
                        )
                        Button(
                            onClick = onStartChattingClick,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Start chatting")
                        }
                        TextButton(
                            onClick = onDeleteModelClick,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Remove file")
                        }
                    }

                    is ModelState.Failed -> {
                        Text(
                            text = state.reason,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                        Button(
                            onClick = ::requestPermissionAndDownload,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Try again")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}

@Composable
private fun WifiOnlySwitchRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Wi-Fi only",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}