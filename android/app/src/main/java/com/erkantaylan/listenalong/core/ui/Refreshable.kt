package com.erkantaylan.listenalong.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.erkantaylan.listenalong.core.designsystem.Palette

/**
 * Pull to refresh. The indicator shows only for a refresh the listener pulled
 * for: one that runs by itself (coming back, a saved list being renewed) is
 * quiet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val state = rememberPullToRefreshState()
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing, pulled) {
        if (!refreshing && pulled) {
            // Let an instant answer be seen, and the indicator go away properly.
            kotlinx.coroutines.delay(350)
            pulled = false
        }
    }
    PullToRefreshBox(
        isRefreshing = pulled, onRefresh = { pulled = true; onRefresh() }, state = state, modifier = modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(state, pulled, Modifier.align(Alignment.TopCenter), containerColor = Palette.overlay, color = Palette.accentFg)
        },
        content = { Box(Modifier.fillMaxSize(), content = content) },
    )
}
