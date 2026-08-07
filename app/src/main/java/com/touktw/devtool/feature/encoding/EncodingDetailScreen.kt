package com.touktw.devtool.feature.encoding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncodingDetailScreen(toolId: EncodingToolId) {
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }

    Scaffold(
        topBar = { TopAppBar(title = { Text(toolId.title) }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (toolId != EncodingToolId.UUID) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("입력") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            when (toolId) {
                EncodingToolId.BASE64 -> {
                    Button(onClick = { output = EncodingTools.base64Encode(input) }) { Text("Encode") }
                    Button(onClick = { output = EncodingTools.base64Decode(input).getOrElse { "에러: ${it.message}" } }) { Text("Decode") }
                }
                EncodingToolId.URL -> {
                    Button(onClick = { output = EncodingTools.urlEncode(input) }) { Text("Encode") }
                    Button(onClick = { output = EncodingTools.urlDecode(input).getOrElse { "에러: ${it.message}" } }) { Text("Decode") }
                }
                EncodingToolId.HEX -> {
                    Button(onClick = { output = EncodingTools.hexEncode(input) }) { Text("Encode") }
                    Button(onClick = { output = EncodingTools.hexDecode(input).getOrElse { "에러: ${it.message}" } }) { Text("Decode") }
                }
                EncodingToolId.JSON -> {
                    Button(onClick = { output = EncodingTools.jsonPrettyPrint(input).getOrElse { "에러: ${it.message}" } }) { Text("Pretty") }
                    Button(onClick = { output = EncodingTools.jsonMinify(input).getOrElse { "에러: ${it.message}" } }) { Text("Minify") }
                }
                EncodingToolId.TIMESTAMP -> {
                    Button(onClick = {
                        output = input.toLongOrNull()?.let { EncodingTools.epochSecondsToIso(it) }
                            ?: "에러: 숫자(epoch seconds)를 입력하세요"
                    }) { Text("→ 날짜") }
                    Button(onClick = { output = EncodingTools.isoToEpochSeconds(input).getOrElse { "에러: ${it.message}" }.toString() }) { Text("→ Timestamp") }
                }
                EncodingToolId.UUID -> {
                    Button(onClick = { output = EncodingTools.generateUuid() }) { Text("생성") }
                }
            }

            Text("결과: $output", modifier = Modifier.padding(top = 16.dp))
        }
    }
}
