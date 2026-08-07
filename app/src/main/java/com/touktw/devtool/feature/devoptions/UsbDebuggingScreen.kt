package com.touktw.devtool.feature.devoptions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel

@Composable
fun UsbDebuggingScreen(viewModel: UsbDebuggingViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    Column(modifier = Modifier.padding(16.dp)) {
        Text("USB 디버깅")
        if (state.hasPermission) {
            Row {
                Text("활성화")
                Switch(checked = state.isEnabled, onCheckedChange = { viewModel.toggle(it) })
            }
        } else {
            val command = SecureSettingsPermission.grantCommand(context)
            Text("권한이 없습니다. PC에서 아래 명령어를 실행한 뒤 새로고침하세요:")
            Text(command)
            Button(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("adb grant command", command))
            }) { Text("명령어 복사") }
            Button(onClick = { viewModel.refresh() }) { Text("새로고침") }
        }
    }
}
