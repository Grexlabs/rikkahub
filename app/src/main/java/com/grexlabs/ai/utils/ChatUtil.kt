package com.grexlabs.ai.utils

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import me.rerere.ai.ui.UIMessage
import com.grexlabs.ai.Screen
import com.grexlabs.ai.navigation.CHAT_ROUTE_TARGET_KEY
import com.grexlabs.ai.navigation.ChatRouteTarget
import kotlin.uuid.Uuid

private const val TAG = "ChatUtil"

fun navigateToChatPage(
    navController: NavHostController,
    chatId: Uuid = Uuid.random(),
    initText: String? = null,
    initFiles: List<Uri> = emptyList(),
    searchQuery: String? = null,
    persistenceMode: String? = null,
    focusLatestMessageKey: String? = null,
    nodeId: Uuid? = null,
) {
    Log.i(TAG, "navigateToChatPage: navigate to $chatId")
    val target = ChatRouteTarget(
        id = chatId.toString(),
        text = initText,
        files = initFiles.map { it.toString() },
        searchQuery = searchQuery,
        persistenceMode = persistenceMode,
        focusLatestMessageKey = focusLatestMessageKey,
    )
    val isAlreadyOnChat = navController.currentBackStackEntry
        ?.let { backStackEntry ->
            runCatching { backStackEntry.toRoute<Screen.Chat>() }.isSuccess
        } == true
    if (isAlreadyOnChat) {
        navController.currentBackStackEntry
            ?.savedStateHandle
            ?.set(CHAT_ROUTE_TARGET_KEY, target)
        return
    }
    navController.navigate(
        route = Screen.Chat(
            id = target.id,
            text = target.text,
            files = target.files,
            searchQuery = target.searchQuery,
            persistenceMode = target.persistenceMode,
            focusLatestMessageKey = target.focusLatestMessageKey,
        ),
    ) {
        popUpTo(0) {
            inclusive = true
        }
        launchSingleTop = true
    }
}

fun Context.copyMessageToClipboard(message: UIMessage) {
    this.writeClipboardText(message.toText())
}

private val ALLOWED_MIME_TYPES = setOf(
    "text/plain", "text/html", "text/css", "text/javascript", "text/csv", "text/xml",
    "application/json", "application/javascript", "application/pdf",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/epub+zip"
)

private val ALLOWED_FILE_EXTENSIONS = setOf(
    "txt", "md", "csv", "json", "js", "jsx", "mjs", "cjs",
    "html", "css", "vue", "svelte", "xml", "agc",
    "py", "rb", "lua", "sql", "java", "kt", "ts", "tsx",
    "dart", "php", "swift", "go",
    "bat", "cmd", "ps1", "psm1", "sh", "bash", "zsh", "fish",
    "c", "h", "cpp", "cc", "cxx", "hpp", "hh", "hxx",
    "rs", "cs", "markdown", "mdx",
    "toml", "ini", "env", "gradle", "kts", "properties",
    "proto", "graphql", "gql", "yml", "yaml"
)

fun isAllowedFileType(fileName: String, mime: String): Boolean {
    if (mime in ALLOWED_MIME_TYPES || mime.startsWith("text/")) return true
    val extension = fileName.substringAfterLast('.', "").lowercase()
    return extension in ALLOWED_FILE_EXTENSIONS
}
