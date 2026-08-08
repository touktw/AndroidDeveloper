package com.touktw.devtool.feature.quicklaunch

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import com.touktw.devtool.support.launchApp
import com.touktw.devtool.support.noRippleClickableSingle
import com.touktw.devtool.ui.components.CommonContainer
import com.touktw.devtool.ui.components.CommonLoading
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickLaunchScreen(
    viewModel: QuickLaunchViewModel = koinViewModel(),
    onAddClick: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    CommonContainer(
        title = "빠른 실행 추가",
        viewModel = viewModel,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
        ) {

            if (state.isLoading) {
                CommonLoading()
                return@Column
            }

            LazyColumn {
                items(state.apps, key = { it.packageName }) { app ->
                    ListItem(
                        headlineContent = { Text(app.appName) },
                        leadingContent = {
                            Icon(
                                painter = rememberAsyncImagePainter(app.icon),
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = Color.Unspecified,
                            )
                        },
                        trailingContent = {
                            IconButton(onClick = { viewModel.toggleDisableDebugOnLaunch(app.packageName) }) {
                                Icon(
                                    imageVector = Icons.Filled.Build,
                                    contentDescription = if (app.disableDebugOnLaunch) {
                                        "실행 전 디버깅 끄기 해제"
                                    } else {
                                        "실행 전 USB/무선 디버깅 끄기"
                                    },
                                    tint = if (app.disableDebugOnLaunch) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        },
                        modifier = Modifier.clickable {
                            viewModel.prepareLaunch(app.packageName) {
                                context.launchApp(app.packageName)
                                viewModel.recordLaunch(app.packageName)
                            }
                        }
                    )
                }
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(width = 1.dp, color = MaterialTheme.colorScheme.outline)
                            .noRippleClickableSingle(onClick = onAddClick)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "추가하기")
                    }
                }
            }
        }
    }
}
