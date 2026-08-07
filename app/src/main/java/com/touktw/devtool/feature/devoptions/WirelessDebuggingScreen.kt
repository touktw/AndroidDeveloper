package com.touktw.devtool.feature.devoptions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel

@Composable
fun WirelessDebuggingScreen(viewModel: WirelessDebuggingViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    if (!state.isSupported) return

    Column(modifier = Modifier.padding(16.dp)) {
        Text("무선 디버깅")
        if (state.hasPermission) {
            Row {
                Text("활성화")
                Switch(checked = state.isEnabled, onCheckedChange = { viewModel.toggle(it) })
            }
            Text("일부 제조사 기기에서는 동작하지 않을 수 있습니다.")
        } else {
            Text("USB 디버깅과 동일한 adb 권한이 필요합니다. 위 안내를 먼저 따라주세요.")
        }
    }
}
