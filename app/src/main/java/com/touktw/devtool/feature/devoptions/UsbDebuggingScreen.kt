package com.touktw.devtool.feature.devoptions

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.touktw.devtool.feature.devoptions.tile.UsbDebuggingTileService
import com.touktw.devtool.feature.devoptions.tile.UsbDebuggingTileSpec
import com.touktw.devtool.support.requestAddTile
import com.touktw.devtool.ui.components.CommonButton

@Composable
fun UsbDebuggingScreen(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    Column(modifier = Modifier.padding(16.dp)) {
        Text("USB 디버깅")
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("활성화")
            Switch(
                checked = enabled,
                onCheckedChange = {
                    onToggle(it)
                }
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            CommonButton(text = "빠른 설정 추가") {
                context.requestAddTile(
                    service = UsbDebuggingTileService::class.java,
                    spec = UsbDebuggingTileSpec
                )
            }
        }
    }

}
