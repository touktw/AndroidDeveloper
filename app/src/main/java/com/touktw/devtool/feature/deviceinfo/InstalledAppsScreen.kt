package com.touktw.devtool.feature.deviceinfo

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil3.compose.rememberAsyncImagePainter
import com.touktw.devtool.support.Event
import com.touktw.devtool.support.OnEvent
import com.touktw.devtool.support.launchApp
import com.touktw.devtool.support.noRippleClickableSingle
import com.touktw.devtool.ui.components.CommonLoading
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstalledAppsScreen(
    onAppClick: (String) -> Unit,
    viewModel: InstalledAppsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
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
        topBar = { TopAppBar(title = { Text("설치된 앱") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (state.isLoading) {
            CommonLoading()
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.padding(padding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.apps) { app ->
                AppItem(
                    modifier = Modifier,
                    app = app,
                    onClickDetail = {
                        onAppClick(app.packageName)
                    },
                    onClickLaunch = {
                        context.launchApp(app.packageName)
                    }
                )
            }
        }
    }
}

@Composable
fun AppItem(
    modifier: Modifier = Modifier,
    app: InstalledAppSummary,
    onClickLaunch: () -> Unit = {},
    onClickDetail: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .border(
                width = 1.dp,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.outline
            )
            .noRippleClickableSingle(onClick = onClickDetail)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = rememberAsyncImagePainter(app.icon),
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = Color.Unspecified,
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(text = app.appName)
            }
        }
        HorizontalDivider()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .noRippleClickableSingle(onClick = onClickLaunch),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                modifier = Modifier
                    .size(30.dp),
                contentDescription = "run"
            )
        }
    }
}

@Composable
@Preview
private fun Preview() {
    val context = LocalContext.current
    AppItem(
        app = InstalledAppSummary(
            packageName = "com.some.package",
            appName = "App Name",
            versionName = null,
            isSystemApp = true,
            icon = ContextCompat.getDrawable(
                context,
                com.google.android.gms.base.R.drawable.common_full_open_on_phone
            )
        )
    )
}
