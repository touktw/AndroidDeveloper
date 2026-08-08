package com.touktw.devtool.feature.deviceinfo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
fun DeviceInfoScreen(viewModel: DeviceInfoViewModel = koinViewModel()) {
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
        topBar = { TopAppBar(title = { Text("기기 정보") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (state.isLoading) {
                CircularProgressIndicator()
                return@Column
            }
            val spec = state.deviceSpec
            val screen = state.screenInfo
            if (spec == null || screen == null) {
                Text("기기 정보를 불러올 수 없습니다.")
                return@Column
            }
            Text("모델: ${spec.manufacturer} ${spec.model}")
            Text("OS: Android ${spec.osVersion} (API ${spec.apiLevel})")
            Text("CPU ABI: ${spec.cpuAbi}")
            Text("RAM: ${spec.availableRamBytes / 1_000_000}MB / ${spec.totalRamBytes / 1_000_000}MB")
            Text("저장공간: ${spec.availableStorageBytes / 1_000_000_000}GB / ${spec.totalStorageBytes / 1_000_000_000}GB")
            Text("화면: ${screen.widthPx}x${screen.heightPx}px, ${screen.densityDpi}dpi, density=${screen.density}")
            Text("Refresh rate: ${screen.refreshRateHz}Hz")
        }
    }
}
