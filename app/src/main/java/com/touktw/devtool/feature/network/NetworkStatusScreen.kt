package com.touktw.devtool.feature.network

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkStatusScreen(viewModel: NetworkStatusViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("네트워크 상태") }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            if (state.isLoading) {
                CircularProgressIndicator()
            } else {
                val status = state.status!!
                Text("연결됨: ${status.isConnected}")
                Text("전송 방식: ${status.transport}")
                Text("IP: ${status.ipAddress ?: "unknown"}")
            }
            Button(onClick = { viewModel.refresh() }, modifier = Modifier.padding(top = 16.dp)) {
                Text("새로고침")
            }
        }
    }
}
