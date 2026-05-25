package com.jemon.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jemon.app.ui.PingState
import com.jemon.app.ui.theme.JemonTheme

@Composable
fun HealthIndicator(state: PingState, modifier: Modifier = Modifier) {
    val statusColors = JemonTheme.statusColors
    when (state) {
        PingState.Idle -> Icon(
            Icons.Filled.CloudOff,
            contentDescription = "Server status: not checked",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        PingState.Pinging -> CircularProgressIndicator(
            strokeWidth = 2.dp,
            modifier = modifier.size(20.dp).semantics { contentDescription = "Server status: checking" },
        )
        PingState.Reachable -> Icon(
            Icons.Filled.CheckCircle,
            contentDescription = "Server status: reachable",
            tint = statusColors.ready,
            modifier = modifier,
        )
        PingState.Unreachable -> Icon(
            Icons.Filled.Error,
            contentDescription = "Server status: unreachable",
            tint = MaterialTheme.colorScheme.error,
            modifier = modifier,
        )
    }
}
