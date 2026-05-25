package com.jemon.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jemon.app.BuildConfig
import com.jemon.app.data.SettingsStore
import com.jemon.app.data.VideoRepository
import com.jemon.app.ui.components.HealthIndicator
import com.jemon.app.ui.components.SectionHeader
import com.jemon.app.ui.theme.JemonTheme
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settingsStore: SettingsStore,
    repository: VideoRepository,
    onBack: () -> Unit,
    vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(settingsStore, repository)),
) {
    val sp = JemonTheme.spacing
    val savedUrl by vm.baseUrl.collectAsState()
    val ping by vm.ping.collectAsState()
    val error by vm.error.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var input by remember { mutableStateOf(savedUrl) }
    LaunchedEffect(savedUrl) {
        if (input.isEmpty()) input = savedUrl
    }
    LaunchedEffect(Unit) { vm.ping() }

    LaunchedEffect(error) {
        val e = error
        if (e != null && ping == PingState.Unreachable) {
            scope.launch {
                snackbar.showSnackbar("Server unreachable")
                vm.clearError()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(sp.md),
        ) {
            item { SectionHeader("Server") }
            item {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    elevation = CardDefaults.elevatedCardElevation(1.dp.let { it }),
                ) {
                    Column(
                        modifier = Modifier.padding(sp.md),
                        verticalArrangement = Arrangement.spacedBy(sp.md),
                    ) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = {
                                input = it
                                vm.onUrlInputChanged(it)
                            },
                            label = { Text("Base URL") },
                            placeholder = { Text("http://192.168.1.10:8000") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    vm.saveNow(input)
                                    focusManager.clearFocus()
                                },
                            ),
                            trailingIcon = { HealthIndicator(state = ping) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "URL saves automatically. App pings /health after each change.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(sp.lg)) }
            item { SectionHeader("About") }
            item {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column {
                        ListItem(
                            headlineContent = { Text("Version") },
                            trailingContent = {
                                Text(
                                    BuildConfig.VERSION_NAME,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        ListItem(
                            headlineContent = { Text("Source code") },
                            trailingContent = {
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "View source code, opens browser",
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
