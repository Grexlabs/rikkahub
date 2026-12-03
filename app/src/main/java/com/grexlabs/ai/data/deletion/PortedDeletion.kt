package com.grexlabs.ai.data.deletion

/**
 * Shared grace window for destructive actions that offer Undo.
 *
 * Must match the default duration of the app toaster so the Undo action cannot
 * outlive the restore snapshot / delayed wipe job.
 */
const val DESTRUCTIVE_UNDO_WINDOW_MS = 6_000L
