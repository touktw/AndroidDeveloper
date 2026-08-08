package com.touktw.devtool.feature.network

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.touktw.devtool.core.util.logOnFailure
import com.touktw.devtool.ui.components.CommonButton
import com.touktw.devtool.ui.components.CommonContainer
import kotlinx.coroutines.launch

@Preview
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrGenerateScreen() {
    var text by remember { mutableStateOf("") }
    var bitmap: Bitmap? by remember { mutableStateOf(null) }
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(true) }
    val snackbarHostState = remember { SnackbarHostState() }

    fun createQr() {
        scope.launch {
            enabled = false
            bitmap = runCatching { QrCodeGenerator.generate(text) }
                .logOnFailure("Failed to generate QR code for input of length ${text.length}")
                .getOrNull()
            if (bitmap == null) {
                snackbarHostState.showSnackbar("QR 생성에 실패했습니다.")
            }
            enabled = true
        }
    }

    CommonContainer(
        title = "QR 생성",
        snackbarHostState = snackbarHostState,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("텍스트 또는 URL") },
                modifier = Modifier.fillMaxWidth()
            )
            CommonButton(
                modifier = Modifier.fillMaxWidth(),
                text = "생성",
                onClick = ::createQr,
                enabled = enabled
            )
            bitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "생성된 QR 코드",
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
    }
}
