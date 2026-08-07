package com.touktw.devtool.feature.devoptions

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private const val TAG = "DevOptionsDebug"

@Composable
fun WirelessDebuggingScreen(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Log.d(TAG, "WirelessDebuggingScreen recomposed with enabled=$enabled")
    Column(modifier = Modifier.padding(16.dp)) {
        Text("무선 디버깅")
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("활성화")
            Switch(
                checked = enabled,
                onCheckedChange = {
                    Log.d(TAG, "Wireless switch onCheckedChange fired with $it")
                    onToggle(it)
                }
            )
        }
        Text("일부 제조사 기기에서는 동작하지 않을 수 있습니다.")
    }
}
