package com.jemon.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jemon.app.data.UploadProgress
import com.jemon.app.data.VideoRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadScreen(
    repository: VideoRepository,
    onDone: () -> Unit,
    vm: UploadViewModel = viewModel(factory = UploadViewModel.factory(repository)),
) {
    val context = LocalContext.current
    val state by vm.state.collectAsState()

    val pickVideo = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val name = queryDisplayName(context.contentResolver, uri) ?: "upload.mp4"
            val type = context.contentResolver.getType(uri) ?: "video/mp4"
            vm.start(uri, name, type)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Upload") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val s = state) {
                UploadUiState.Idle -> {
                    Text("Pick a video to upload and index.")
                    Button(
                        onClick = { pickVideo.launch(arrayOf("video/*")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Choose video") }
                }
                is UploadUiState.Working -> {
                    Text(s.label, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    CircularProgressIndicator()
                }
                is UploadUiState.Done -> {
                    Text("Indexed ${s.segmentCount} segments.", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Back to library") }
                }
                is UploadUiState.Failed -> {
                    Text("Failed: ${s.message}", color = MaterialTheme.colorScheme.error)
                    Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Back") }
                }
            }
        }
    }
}

private fun queryDisplayName(resolver: android.content.ContentResolver, uri: Uri): String? {
    return resolver.query(uri, null, null, null, null)?.use { c ->
        val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
    }
}
