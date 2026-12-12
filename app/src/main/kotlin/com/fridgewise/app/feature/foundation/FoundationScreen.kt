package com.fridgewise.app.feature.foundation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun FoundationRoute(viewModel: FoundationViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    FoundationScreen(state = state, onRetry = viewModel::refresh)
}

@Composable
fun FoundationScreen(
    state: FoundationUiState,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (state) {
            FoundationUiState.Loading -> {
                CircularProgressIndicator()
            }

            is FoundationUiState.Ready -> {
                Text(state.title)
                Text(state.subtitle)
            }

            is FoundationUiState.Error -> {
                Text(state.message)
                Button(onClick = onRetry) { Text("Thử lại") }
            }
        }
    }
}
