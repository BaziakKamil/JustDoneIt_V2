/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.project_detail_pool_restricted_body
import justdoneit.shared.generated.resources.project_detail_pool_restricted_title
import org.jetbrains.compose.resources.stringResource
import pl.kamilbaziak.justdoneit.ui.theme.JustDoneItTheme

@Composable
fun PoolRestrictedStateCard(
    modifier: Modifier = Modifier
) {
    EmptyStateCard(
        icon = Icons.Rounded.Lock,
        title = stringResource(Res.string.project_detail_pool_restricted_title),
        description = stringResource(Res.string.project_detail_pool_restricted_body),
        modifier = modifier
    )
}

@PreviewLightDark
@Composable
private fun PoolRestrictedStateCardPreview() {
    JustDoneItTheme {
        Surface {
            PoolRestrictedStateCard()
        }
    }
}
