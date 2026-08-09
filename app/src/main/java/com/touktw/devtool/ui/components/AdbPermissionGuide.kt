package com.touktw.devtool.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable
fun AdbPermissionGuide(
    command: String,
    onClickRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier = modifier) {
        Text("권한이 없습니다. PC에서 아래 명령어를 실행한 뒤 새로고침하세요:")
        Text(command)
        CommonButton(
            text = "명령어 복사",
            onClick = {
                val clipboard =
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("adb grant command", command))
            }
        )
        CommonButton(text = "새로고침", onClick = onClickRefresh)
    }
}
