package com.touktw.devtool.feature.deviceinfo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.touktw.devtool.ui.components.CommonContainer
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(
    packageName: String,
    viewModel: AppDetailViewModel = koinViewModel(parameters = { parametersOf(packageName) }),
) {
    val state by viewModel.state.collectAsState()
    val current = state.detail

    CommonContainer(
        viewModel = viewModel,
        title = current?.appName ?: "",
    ) { padding ->
        if (!state.isLoading && current == null) {
            Text("앱 정보를 불러올 수 없습니다.", modifier = Modifier
                .padding(padding)
                .padding(16.dp))
            return@CommonContainer
        }
        if (current == null) {
            CircularProgressIndicator(modifier = Modifier.padding(padding))
            return@CommonContainer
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
