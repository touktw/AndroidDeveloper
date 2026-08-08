package com.touktw.devtool.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onEvent: (Event) -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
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
        content(padding)
    }
}