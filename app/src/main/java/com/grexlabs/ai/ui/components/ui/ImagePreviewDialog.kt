package com.grexlabs.ai.ui.components.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import coil3.compose.rememberAsyncImagePainter
import com.jvziyaoyao.scale.image.pager.ImagePager
import com.jvziyaoyao.scale.zoomable.pager.rememberZoomablePagerState
import kotlinx.coroutines.launch
import com.grexlabs.ai.R
import com.grexlabs.ai.ui.theme.LocalDarkMode
import com.grexlabs.ai.utils.saveToDownloads
import com.grexlabs.ai.data.ai.tools.FreeBackgroundRemover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ImagePreviewDialog(
    images: List<String>,
    onDismissRequest: () -> Unit,
    prompt: String? = null, // Optional prompt to display
) {
    val context = LocalContext.current
    val state = rememberZoomablePagerState { images.size }
    val scope = rememberCoroutineScope()
    val isDarkMode = LocalDarkMode.current
    
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        // Premium entrance: the viewer scales in with a soft fade.
        val enterScale by animateFloatAsState(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
            label = "imageViewerEnterScale",
        )
        val enterAlpha by animateFloatAsState(
            targetValue = 1f,
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = "imageViewerEnterAlpha",
        )
        var processingBackground by remember { mutableStateOf(false) }
        var transparentImage by remember { mutableStateOf<String?>(null) }
        var backgroundError by remember { mutableStateOf<String?>(null) }

        // Full screen black background in dark mode
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = enterScale
                    scaleY = enterScale
                    alpha = enterAlpha
                }
                .background(if (isDarkMode) Color.Black else Color.Black.copy(alpha = 0.9f))
        ) {
            // Image container - full bleed without rounded corners for proper clipping
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = if (prompt != null) 120.dp else 80.dp) // Space for prompt and button
            ) {
                ImagePager(
                    modifier = Modifier.fillMaxSize(),
                    pagerState = state,
                    imageLoader = { index ->
                        val context = LocalContext.current
                        val source = transparentImage ?: images[index]
                        val request = remember(source, context) {
                            coil3.request.ImageRequest.Builder(context)
                                .data(source)
                                .size(coil3.size.Dimension(2048), coil3.size.Dimension(2048))
                                .build()
                        }
                        val painter = rememberAsyncImagePainter(request)
                        return@ImagePager Pair(painter, painter.intrinsicSize)
                    },
                )
            }

            // Premium top bar: glass close button + file name
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    onClick = { onDismissRequest() },
                    shape = RoundedCornerShape(30.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    contentColor = Color.White,
                ) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cancel),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                val currentName = remember(images, state.currentPage) {
                    images.getOrNull(state.currentPage)
                        ?.substringAfterLast('/')
                        ?.substringBefore('?')
                        ?.takeIf { it.isNotBlank() }
                        ?: "Image"
                }
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = Color.White.copy(alpha = 0.1f),
                    contentColor = Color.White,
                ) {
                    Text(
                        text = currentName,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            // Bottom controls: Prompt text and save button
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.9f)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 24.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Prompt text (if provided)
                    if (!prompt.isNullOrBlank()) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    
                    // Premium action row: transparent background + save
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (processingBackground) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        } else if (transparentImage == null) {
                            Surface(
                                onClick = {
                                    processingBackground = true
                                    backgroundError = null
                                    scope.launch {
                                        val current = images[state.currentPage]
                                        val bytes = withContext(Dispatchers.IO) {
                                            runCatching {
                                                when {
                                                    current.startsWith("data:") ->
                                                        current.substringAfter(',').let {
                                                            kotlin.io.encoding.Base64.decode(it)
                                                        }

                                                    current.startsWith("file://") -> {
                                                        val file = java.io.File(current.removePrefix("file://"))
                                                        file.readBytes()
                                                    }

                                                    else -> {
                                                        val request = okhttp3.Request.Builder()
                                                            .url(current)
                                                            .header("User-Agent", "LastChat/1.0 (Android)")
                                                            .get()
                                                            .build()
                                                        okhttp3.OkHttpClient().newCall(request).execute().use { response ->
                                                            response.body?.bytes() ?: error("download failed")
                                                        }
                                                    }
                                                }
                                            }.getOrNull()
                                        }
                                        if (bytes == null) {
                                            backgroundError = "Could not read the image"
                                            processingBackground = false
                                            return@launch
                                        }
                                        val png = runCatching {
                                            FreeBackgroundRemover.removeBackground(bytes, "image.png")
                                        }.getOrNull()
                                        processingBackground = false
                                        if (png == null) {
                                            backgroundError = "Background removal failed"
                                            return@launch
                                        }
                                        transparentImage = "data:image/png;base64," +
                                            kotlin.io.encoding.Base64.encode(png)
                                    }
                                },
                                shape = RoundedCornerShape(30.dp),
                                color = Color.White.copy(alpha = 0.14f),
                                contentColor = Color.White,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.LayersClear,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Remove background",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(30.dp),
                                color = Color.White.copy(alpha = 0.14f),
                                contentColor = Color.White,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.LayersClear,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Transparent",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Surface(
                            onClick = {
                                scope.launch {
                                    val imgUrl = transparentImage ?: images[state.currentPage]
                                    val uri = imgUrl.toUri()
                                    // Generate filename from URI or use timestamp
                                    val fileName = uri.lastPathSegment?.let {
                                        if (it.contains('.')) it else "image_${System.currentTimeMillis()}.png"
                                    } ?: "image_${System.currentTimeMillis()}.png"
                                    // Use saveToDownloads - same as text link downloads
                                    // Shows native Android Toast which is visible over dialogs
                                    context.saveToDownloads(uri, fileName)
                                    onDismissRequest()
                                }
                            },
                            shape = RoundedCornerShape(30.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = stringResource(R.string.save),
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.save),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
