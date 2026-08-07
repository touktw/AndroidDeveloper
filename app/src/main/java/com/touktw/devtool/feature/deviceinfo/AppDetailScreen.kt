package com.touktw.devtool.feature.deviceinfo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(packageName: String, provider: InstalledAppsProvider = koinInject()) {
    val detail by produceState<AppDetail?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) { provider.getAppDetail(packageName) }
    }
    val current = detail

    Scaffold(
        topBar = { TopAppBar(title = { Text(current?.appName ?: "") }) }
    ) { padding ->
        if (current == null) {
            CircularProgressIndicator(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("패키지: ${current.packageName}")
            Text("버전: ${current.versionName ?: "unknown"} (${current.versionCode})")
            Text("서명 SHA-256: ${current.signatureSha256 ?: "unknown"}")
            Text("권한 (${current.permissions.size}):")
            current.permissions.forEach { Text("- $it") }
        }
    }
}
