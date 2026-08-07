package com.touktw.devtool.feature.encoding

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.serialization.Serializable

@Serializable
enum class EncodingToolId(val title: String) {
    BASE64("Base64"),
    URL("URL Encode/Decode"),
    HEX("Hex"),
    JSON("JSON Pretty/Minify"),
    TIMESTAMP("Timestamp ↔ Date"),
    UUID("UUID Generator"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncodingListScreen(onToolClick: (EncodingToolId) -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("인코딩/변환 도구") }) }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding)) {
            items(EncodingToolId.entries.toList()) { tool ->
                ListItem(
                    headlineContent = { Text(tool.title) },
                    modifier = Modifier.clickable { onToolClick(tool) }
                )
            }
        }
    }
}
