package com.jemon.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jemon.app.data.VideoRepository
import com.jemon.app.ui.theme.JemonTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadSheet(
    repository: VideoRepository,
    onDismiss: () -> Unit,
    onSearchNow: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    vm: UploadViewModel = viewModel(factory = UploadViewModel.factory(repository)),
) {
    val state by vm.state.collectAsState()
    val sp = JemonTheme.spacing
    val context = LocalContext.current

    var confirmCancel by remember { mutableStateOf(false) }
    val isInFlight = state is UploadUiState.Working

    // The VM is Activity-scoped, so its state would survive sheet close/reopen
    // and the user would see the previous Done/Failed state on next open.
    // Reset on every dismiss path so the next open lands on the picker.
    val dismissAndReset: () -> Unit = {
        vm.reset()
        onDismiss()
    }
    val searchNowAndReset: () -> Unit = {
        vm.reset()
        onSearchNow()
    }

    val pickVideo = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val name = queryDisplayName(context.contentResolver, uri) ?: "upload.mp4"
            val type = context.contentResolver.getType(uri) ?: "video/mp4"
            vm.start(uri, name, type)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (isInFlight) confirmCancel = true else dismissAndReset()
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = sp.md)
                .padding(bottom = sp.xxl),
            verticalArrangement = Arrangement.spacedBy(sp.lg),
        ) {
            Text(
                "Upload video",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = sp.sm),
            )

            val crossfadeMs = JemonTheme.motion.uploadCrossfadeMs
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    val mo = crossfadeMs
                    (fadeIn(tween(mo)) + slideInVertically(tween(mo)) { it / 8 })
                        .togetherWith(fadeOut(tween(mo)))
                },
                contentAlignment = Alignment.Center,
                label = "uploadStage",
            ) { current ->
                when (current) {
                    UploadUiState.Idle -> UploadPickerContent(
                        onPick = { pickVideo.launch(arrayOf("video/*")) },
                    )
                    is UploadUiState.Working -> UploadProgressContent(label = current.label)
                    is UploadUiState.Done -> UploadDoneContent(
                        segmentCount = current.segmentCount,
                        onSearchNow = searchNowAndReset,
                        onDone = dismissAndReset,
                    )
                    is UploadUiState.Failed -> UploadFailedContent(
                        message = current.message,
                        onRetry = { pickVideo.launch(arrayOf("video/*")) },
                        onClose = dismissAndReset,
                    )
                }
            }
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Cancel upload?") },
            text = { Text("The video won't be indexed if you stop now.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    dismissAndReset()
                }) { Text("Cancel upload") }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }) { Text("Keep going") }
            },
        )
    }
}

@Composable
private fun UploadPickerContent(onPick: () -> Unit) {
    val sp = JemonTheme.spacing
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(sp.md)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .border(
                    width = 2.dp,
                    brush = SolidColor(scheme.outline),
                    shape = MaterialTheme.shapes.small,
                )
                .clickable(onClick = onPick),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Filled.Upload,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(sp.sm))
                Text(
                    "Tap to pick a video",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        FilledTonalButton(
            onClick = onPick,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Choose video") }
    }
}

@Composable
private fun UploadProgressContent(label: String) {
    val sp = JemonTheme.spacing
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(sp.md),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
private fun UploadDoneContent(
    segmentCount: Int,
    onSearchNow: () -> Unit,
    onDone: () -> Unit,
) {
    val sp = JemonTheme.spacing
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(sp.md),
    ) {
        Icon(
            Icons.Filled.CheckCircle,
            contentDescription = null,
            modifier = Modifier
                .size(64.dp)
                .scale(1f),
            tint = JemonTheme.statusColors.ready,
        )
        Text(
            "Indexed $segmentCount segments",
            style = MaterialTheme.typography.titleMedium,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(sp.sm),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f)) {
                Text("Done")
            }
            FilledTonalButton(onClick = onSearchNow, modifier = Modifier.weight(1f)) {
                Text("Search now")
            }
        }
    }
}

@Composable
private fun UploadFailedContent(message: String, onRetry: () -> Unit, onClose: () -> Unit) {
    val sp = JemonTheme.spacing
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(sp.md),
    ) {
        Icon(
            Icons.Filled.Error,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.error,
        )
        Text("Upload failed", style = MaterialTheme.typography.titleMedium)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(sp.sm),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) { Text("Close") }
            FilledTonalButton(onClick = onRetry, modifier = Modifier.weight(1f)) { Text("Retry") }
        }
    }
}

private fun queryDisplayName(resolver: android.content.ContentResolver, uri: Uri): String? {
    return resolver.query(uri, null, null, null, null)?.use { c ->
        val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
    }
}
