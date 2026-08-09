package com.touktw.devtool.feature.devoptions

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.touktw.devtool.feature.devoptions.tile.AllDebuggingTileService
import com.touktw.devtool.feature.devoptions.tile.AllDebuggingTileSpec
import com.touktw.devtool.feature.devoptions.tile.UsbDebuggingTileService
import com.touktw.devtool.feature.devoptions.tile.UsbDebuggingTileSpec
import com.touktw.devtool.feature.devoptions.tile.WirelessDebuggingTileService
import com.touktw.devtool.feature.devoptions.tile.WirelessDebuggingTileSpec
import com.touktw.devtool.support.requestAddTile
import com.touktw.devtool.ui.components.AdbPermissionGuide
import com.touktw.devtool.ui.components.CommonButton
import com.touktw.devtool.ui.components.CommonContainer
import org.koin.androidx.compose.koinViewModel

@Composable
fun DevOptionsScreen(viewModel: DevOptionsViewModel = koinViewModel()) {
    // collectAsStateWithLifecycle() only kept delivering the first emission in this
    // Navigation 3 (alpha) nav entry — later _state updates never triggered
    // recomposition, so the switch appeared stuck until the whole screen was
    // re-entered. Every other screen in this app uses plain collectAsState() and
    // works correctly; matching that pattern here fixes it.
    val state by viewModel.state.collectAsState()
    DevOptionsLayout(
        hasPermission = state.hasPermission,
        devOptions = state.devOptions,
        wirelessDebuggingSupport = state.wirelessDebuggingSupport,
        onToggleUsbDebugging = viewModel::toggleUsbDebugging,
        onToggleWirelessDebugging = viewModel::toggleWirelessDebugging,
        onToggleStayOnWhileCharging = viewModel::toggleStayOnWhileCharging,
        onClickRefresh = viewModel::refresh
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevOptionsLayout(
    hasPermission: Boolean = false,
    devOptions: DevOptions = DevOptions(),
    wirelessDebuggingSupport: Boolean = false,
    onToggleUsbDebugging: (Boolean) -> Unit = {},
    onToggleWirelessDebugging: (Boolean) -> Unit = {},
    onToggleStayOnWhileCharging: (Boolean) -> Unit = {},
    onClickRefresh: () -> Unit = {},
) {
    val context = LocalContext.current
    CommonContainer(
        title = "개발자 옵션"
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Button(onClick = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            }) { Text("개발자 옵션 화면 열기") }

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            if (!hasPermission) {
                AdbPermissionGuide(
                    command = SecureSettingsPermission.grantCommand(context),
                    onClickRefresh = onClickRefresh,
                )
            } else {
                ToggleSection(
                    title = "USB 디버깅",
                    enabled = devOptions.usbDebugging,
                    onToggle = onToggleUsbDebugging,
                )
                if (wirelessDebuggingSupport) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
                    ToggleSection(
                        title = "무선 디버깅",
                        desc = "일부 제조사 기기에서는 동작하지 않을 수 있습니다.",
                        enabled = devOptions.wirelessDebugging,
                        onToggle = onToggleWirelessDebugging,
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
                ToggleSection(
                    title = "충전중 화면켜짐",
                    enabled = devOptions.stayOnWhileCharging,
                    onToggle = onToggleStayOnWhileCharging,
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    AddTileSection()
                }

            }
        }
    }
}

@Composable
private fun AddTileSection() {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("빠른 설정 추가", style = MaterialTheme.typography.titleMedium)
        FlowRow(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CommonButton(text = "USB 디버깅") {
                context.requestAddTile(
                    service = UsbDebuggingTileService::class.java,
                    spec = UsbDebuggingTileSpec
                )
            }
            CommonButton(text = "무선 디버깅") {
                context.requestAddTile(
                    service = WirelessDebuggingTileService::class.java,
                    spec = WirelessDebuggingTileSpec
                )
            }
            CommonButton(text = "USB/무선 디버깅") {
                context.requestAddTile(
                    service = AllDebuggingTileService::class.java,
                    spec = AllDebuggingTileSpec
                )
            }
        }
    }
}

@Composable
private fun ToggleSection(
    title: String,
    desc: String = "",
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (desc.isNotEmpty()) Text(desc, style = MaterialTheme.typography.bodySmall)
        Switch(
            checked = enabled,
            onCheckedChange = {
                onToggle(it)
            }
        )
    }
}

@Composable
@Preview
private fun Preview() {
    DevOptionsLayout(
        hasPermission = true,
        wirelessDebuggingSupport = true
    )
}

