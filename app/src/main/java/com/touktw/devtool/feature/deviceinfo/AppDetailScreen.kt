package com.touktw.devtool.feature.deviceinfo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

private data class AppDetailUiState(
    val detail: AppDetail? = null,
    val error: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(packageName: String, provider: InstalledAppsProvider = koinInject()) {
    val uiState by produceState(initialValue = AppDetailUiState(), packageName) {
        val result = withContext(Dispatchers.IO) { runCatching { provider.getAppDetail(packageName) } }
        value = result.fold(
            onSuccess = { AppDetailUiState(detail = it) },
            onFailure = { e -> AppDetailUiState(error = e.message ?: "앱 정보를 불러오지 못했습니다") },
        )
    }
    val current = uiState.detail
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.error) {
        uiState.error?.let { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(current?.appName ?: "") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (uiState.error != null) {
            Text("앱 정보를 불러올 수 없습니다.", modifier = Modifier.padding(padding).padding(16.dp))
            return@Scaffold
        }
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
