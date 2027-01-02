package com.erkantaylan.listenalong.core.ui

import androidx.compose.runtime.Composable
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.PrimaryButton

/**
 * First launch, signed out, or the session ended: the library and playlists
 * need a sign-in. Downloaded songs still play meanwhile (Library ▸ Downloads).
 */
@Composable
fun SignInNeeded(actions: AppActions) {
    EmptyState(
        "Sign in to see this.", "Your listen-along account on ${actions.serverName()}. Downloads play without it.",
    ) { PrimaryButton("Sign in", actions.signIn, tag = "sign-in") }
}
