package com.touktw.devtool.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.touktw.devtool.core.ui.DeviceSpecKey
import com.touktw.devtool.core.ui.DevOptionsKey
import com.touktw.devtool.core.ui.EncodingListKey
import com.touktw.devtool.core.ui.InstalledAppsKey
import com.touktw.devtool.core.ui.NetworkStatusKey
import com.touktw.devtool.core.ui.QrGenerateKey
import com.touktw.devtool.core.ui.QrScanKey

data class HomeTool(val title: String, val key: NavKey)

private val homeTools = listOf(
    HomeTool("인코딩/변환 도구", EncodingListKey),
    HomeTool("기기 정보", DeviceSpecKey),
    HomeTool("설치된 앱", InstalledAppsKey),
    HomeTool("네트워크 상태", NetworkStatusKey),
    HomeTool("QR 생성", QrGenerateKey),
    HomeTool("QR 스캔", QrScanKey),
    HomeTool("개발자 옵션", DevOptionsKey),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onToolClick: (NavKey) -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Android Developer") }) }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.padding(padding)
        ) {
            items(homeTools) { tool ->
                Card(
                    modifier = Modifier
                        .padding(8.dp)
                        .clickable { onToolClick(tool.key) }
                ) {
                    Text(text = tool.title, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}
