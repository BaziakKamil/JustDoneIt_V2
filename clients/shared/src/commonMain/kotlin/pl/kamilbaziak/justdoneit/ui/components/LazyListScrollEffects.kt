/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import pl.kamilbaziak.justdoneit.network.ApiError

private const val DEFAULT_LOAD_MORE_PREFETCH_THRESHOLD = 3

/**
 * Returns `true` once [listState] has scrolled past the very top of its content.
 * Keyed on [listState] so the derived flag updates only when the boolean actually flips.
 */
@Composable
fun rememberScrolledPastTop(listState: LazyListState): Boolean {
    val scrolledPastTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    return scrolledPastTop
}

/**
 * Triggers [onLoadNextPage] when the user scrolls within [prefetchThreshold] items of the end.
 * Explicitly gates on `actionError == null` so a failed page load never causes an infinite retry
 * or snackbar flood loop — manual retry via [LoadMoreFooterButton] or pull-to-refresh remains active.
 */
@Composable
fun InfiniteScrollEffect(
    listState: LazyListState,
    hasMore: Boolean,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    actionError: ApiError?,
    onLoadNextPage: () -> Unit,
    prefetchThreshold: Int = DEFAULT_LOAD_MORE_PREFETCH_THRESHOLD
) {
    val currentHasMore by rememberUpdatedState(hasMore)
    val currentIsLoading by rememberUpdatedState(isLoading)
    val currentIsLoadingMore by rememberUpdatedState(isLoadingMore)
    val currentActionError by rememberUpdatedState(actionError)
    val currentOnLoadNextPage by rememberUpdatedState(onLoadNextPage)

    val shouldLoadMore by remember(listState, prefetchThreshold) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItemsCount = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            currentHasMore &&
                !currentIsLoading &&
                !currentIsLoadingMore &&
                currentActionError == null &&
                totalItemsCount > 0 &&
                lastVisibleIndex >= totalItemsCount - prefetchThreshold
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            currentOnLoadNextPage()
        }
    }
}
