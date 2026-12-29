/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.brand_logo_description
import justdoneit.shared.generated.resources.brand_name
import justdoneit.shared.generated.resources.ic_justdoneit_logo_dark
import justdoneit.shared.generated.resources.session_checking
import justdoneit.shared.generated.resources.session_retry_connection
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.components.InlineErrorBanner
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun SessionLoadingScreen(
    restoreError: String?,
    isRestoring: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Image(
                    painter = painterResource(Res.drawable.ic_justdoneit_logo_dark),
                    contentDescription = stringResource(Res.string.brand_logo_description),
                    modifier = Modifier.size(64.dp).clip(MaterialTheme.shapes.large)
                )
                Text(
                    text = stringResource(Res.string.brand_name),
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground
                )
                if (restoreError != null && !isRestoring) {
                    InlineErrorBanner(message = restoreError)
                    Button(
                        onClick = onRetry,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.session_retry_connection),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    CircularProgressIndicator(
                        color = colors.secondary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = stringResource(Res.string.session_checking),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SessionLoadingScreenPreview() {
    JustDoneItTheme {
        SessionLoadingScreen(
            restoreError = null,
            isRestoring = true,
            onRetry = {}
        )
    }
}
