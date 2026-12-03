package com.grexlabs.ai.web

enum class WebServerPhase {
    Idle,
    Starting,
    Running,
    Stopping,
    Error,
}

/**
 * Mirrors the lastchat `WebServerState.phase` view on top of grexlabs' existing
 * [WebServerState], which tracks `isRunning` / `isLoading` / `error` instead of an
 * explicit phase enum.
 *
 * Note: grexlabs' state cannot distinguish Starting from Stopping (both collapse to
 * `isLoading == true` while not running), so both map to [WebServerPhase.Starting];
 * `Error` and `Running` map directly.
 */
val WebServerState.phase: WebServerPhase
    get() = when {
        error != null -> WebServerPhase.Error
        isLoading -> WebServerPhase.Starting
        isRunning -> WebServerPhase.Running
        else -> WebServerPhase.Idle
    }
