package com.touktw.devtool.feature.intents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.touktw.devtool.support.launchUri
import com.touktw.devtool.ui.components.CommonButton
import com.touktw.devtool.ui.components.CommonContainer
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeepLinkTesterScreen(viewModel: DeepLinkTesterViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    fun launch(uri: String) {
        val target = viewModel.prepareLaunch(uri) ?: return
        if (!context.launchUri(target)) {
            viewModel.reportLaunchFailed()
        }
    }

    CommonContainer(
        title = "딥링크/인텐트 테스터",
        viewModel = viewModel,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = state.uriInput,
                onValueChange = viewModel::onUriInputChange,
                label = { Text("URI") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { launch(state.uriInput) }),
                modifier = Modifier.fillMaxWidth(),
            )
            CommonButton(
                modifier = Modifier.fillMaxWidth(),
                text = "실행",
                enabled = state.uriInput.isNotBlank(),
                onClick = { launch(state.uriInput) },
            )
            if (state.history.isEmpty()) {
                Text("최근 실행한 URI가 없습니다.", modifier = Modifier.padding(top = 16.dp))
            } else {
                LazyColumn {
                    items(state.history, key = { it }) { uri ->
                        ListItem(
                            headlineContent = { Text(uri) },
                            trailingContent = {
                                IconButton(onClick = { viewModel.deleteHistoryItem(uri) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "히스토리에서 삭제")
                                }
                            },
                            modifier = Modifier.clickable { launch(uri) },
                        )
                    }
                }
            }
        }
    }
}
