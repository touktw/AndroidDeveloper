package com.touktw.devtool.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.support.CommonEvent
import com.touktw.devtool.support.Event
import com.touktw.devtool.support.OnEvent
import timber.log.Timber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommonContainer(
    title: String = "",
    viewModel: BaseViewModel? = null,
    isRefreshing: Boolean = false,
    useRefresh: Boolean = false,
    onRefresh: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onEvent: (Event) -> Unit = {},
    content: @Composable () -> Unit,
) {
    viewModel?.let { viewModel ->
        OnEvent(viewModel.event) { event ->
            Timber.d("### event:$event")
            when (event) {
                is CommonEvent.Error -> {
                    event.message?.let {
                        snackbarHostState.showSnackbar(it)
                    }
                }

                else -> onEvent(event)
            }
        }
    }



    Scaffold(
        topBar = { TopAppBar(title = { Text(title) }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (useRefresh) {
            PullToRefreshBox(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
            ) {
                content()
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                content()
            }
        }
    }
}