package com.touktw.devtool.feature.devoptions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.touktw.devtool.ui.components.CommonButton
import org.koin.androidx.compose.koinViewModel

@Composable
fun DevOptionsScreen(viewModel: DevOptionsViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Log.d("DevOptionsDebug", "DevOptionsScreen recomposed, viewModel=$viewModel, state=$state")
    DevOptionsLayout(
        hasPermission = state.hasPermission,
        usbDebuggingEnabled = state.usbDebuggingEnabled,
        wirelessDebuggingEnabled = state.wirelessDebuggingEnabled,
        wirelessDebuggingSupport = state.wirelessDebuggingSupport,
        onToggleUsbDebugging = viewModel::toggleUsbDebugging,
        onToggleWirelessDebugging = viewModel::toggleWirelessDebugging,
        onClickRefresh = viewModel::refresh
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Preview
private fun DevOptionsLayout(
    hasPermission: Boolean = false,
    usbDebuggingEnabled: Boolean = false,
    wirelessDebuggingEnabled: Boolean = false,
    wirelessDebuggingSupport: Boolean = false,
    onToggleUsbDebugging: (Boolean) -> Unit = {},
    onToggleWirelessDebugging: (Boolean) -> Unit = {},
    onClickRefresh: () -> Unit = {},
) {
    val context = LocalContext.current
    Scaffold(
        topBar = { TopAppBar(title = { Text("개발자 옵션") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Button(onClick = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            }) { Text("개발자 옵션 화면 열기") }

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            if (!hasPermission) {
                val command = SecureSettingsPermission.grantCommand(context)
                Text("권한이 없습니다. PC에서 아래 명령어를 실행한 뒤 새로고침하세요:")
                Text(command)
                CommonButton(
                    text = "명령어 복사",
                    onClick = {
                        val clipboard =
                            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(
                            ClipData.newPlainText(
                                "adb grant command",
                                command
                            )
                        )
                    }
                )
                CommonButton(text = "새로고침", onClick = onClickRefresh)
            } else {
                UsbDebuggingScreen(
                    enabled = usbDebuggingEnabled,
                    onToggle = onToggleUsbDebugging,
                )

                if (wirelessDebuggingSupport) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
                    WirelessDebuggingScreen(
                        enabled = wirelessDebuggingEnabled,
                        onToggle = onToggleWirelessDebugging,
                    )
                }
            }
        }
    }
}

