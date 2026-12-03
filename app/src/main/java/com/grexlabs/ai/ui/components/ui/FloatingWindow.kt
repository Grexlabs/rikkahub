package com.grexlabs.ai.ui.components.ui

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import com.grexlabs.ai.ui.theme.RikkahubTheme

private class OverlayController(private val context: Context) {
    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private var view: ComposeView? = null
    private var added = false

    fun setContent(content: @Composable () -> Unit) {
        if (view == null) {
            view = ComposeView(context).apply {
                setContent(content)
            }
        }
    }

    fun show() {
        val wm = windowManager ?: return
        val v = view ?: return
        if (added) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            !Settings.canDrawOverlays(context)
        ) {
            return
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            x = (20 * context.resources.displayMetrics.density).toInt()
            y = (20 * context.resources.displayMetrics.density).toInt()
        }
        runCatching {
            wm.addView(v, params)
            added = true
        }
    }

    fun hide() {
        val wm = windowManager ?: return
        val v = view ?: return
        if (!added) return
        runCatching { wm.removeView(v) }
        added = false
    }

    fun cancel() {
        hide()
        view = null
    }
}

@Composable
fun FloatingWindow(
    tag: String,
    visibility: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val currentContent by rememberUpdatedState(content)
    val controller = remember(tag, context) { OverlayController(context) }

    DisposableEffect(controller) {
        controller.setContent {
            RikkahubTheme {
                currentContent()
            }
        }
        onDispose {
            controller.cancel()
        }
    }

    DisposableEffect(visibility, controller) {
        if (visibility) controller.show() else controller.hide()
        onDispose { }
    }
}
