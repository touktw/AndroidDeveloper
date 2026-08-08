package com.touktw.devtool.feature.network

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.touktw.devtool.support.Event
import com.touktw.devtool.support.OnEvent
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkStatusScreen(viewModel: NetworkStatusViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    OnEvent(viewModel.event) { event ->
        when (event) {
            is Event.Error -> {
                event.message?.let {
                    snackbarHostState.showSnackbar(it)
                }
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("네트워크 상태") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            val status = state.status
            if (state.isLoading) {
                CircularProgressIndicator()
            } else if (status != null) {
                Text("연결됨: ${status.isConnected}")
                Text("전송 방식: ${status.transport}")
                Text("IP: ${status.ipAddress ?: "unknown"}")
            } else {
                Text("네트워크 상태를 불러올 수 없습니다.")
            }
            Button(onClick = { viewModel.refresh() }, modifier = Modifier.padding(top = 16.dp)) {
                Text("새로고침")
            }
        }
    }
}
