package com.grexlabs.ai.service

import android.content.Context
import android.util.Log
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import com.grexlabs.ai.data.ai.transformers.Base64ImageToLocalFileTransformer
import com.grexlabs.ai.data.ai.transformers.DocumentAsPromptTransformer
import com.grexlabs.ai.data.ai.transformers.InputMessageTransformer
import com.grexlabs.ai.data.ai.transformers.OcrTransformer
import com.grexlabs.ai.data.ai.transformers.OutputMessageTransformer
import com.grexlabs.ai.data.ai.transformers.PlaceholderTransformer
import com.grexlabs.ai.data.ai.transformers.RegexOutputTransformer
import com.grexlabs.ai.data.ai.transformers.ThinkTagTransformer
import com.grexlabs.ai.data.repository.ChatAttachmentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

enum class ChatPersistenceMode(
    val routeValue: String,
) {
    NORMAL("normal"),
    TEMPORARY("temporary"),
    PERSIST_ON_REPLY("persist_on_reply");

    companion object {
        fun fromRouteValue(value: String?): ChatPersistenceMode? {
            return entries.firstOrNull { it.routeValue == value }
        }
    }
}

enum class ContextManagementActivity {
    SUMMARIZING,
}

internal val defaultChatInputTransformers: List<InputMessageTransformer> = listOf(
    PlaceholderTransformer,
    DocumentAsPromptTransformer,
    OcrTransformer,
)

internal val defaultChatOutputTransformers: List<OutputMessageTransformer> = listOf(
    ThinkTagTransformer,
    Base64ImageToLocalFileTransformer,
    RegexOutputTransformer,
)

private const val TAG = "LastChatWorkManager"

fun Context.initializeLastChatWorkManager(): WorkManager? {
    return try {
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(
                applicationContext,
                Configuration.Builder().build(),
            )
        }
        WorkManager.getInstance(applicationContext)
    } catch (error: NoSuchMethodError) {
        Log.e(TAG, "WorkManager JobScheduler API is unavailable on this device", error)
        null
    } catch (error: Throwable) {
        Log.e(TAG, "WorkManager initialization failed", error)
        null
    }
}

fun Context.workManagerOrNull(): WorkManager? = initializeLastChatWorkManager()

const val CHAT_STORAGE_MAINTENANCE_WORK_NAME = "chat_storage_maintenance"

class ChatStorageMaintenanceWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params), KoinComponent {
    private val chatAttachmentRepository: ChatAttachmentRepository by inject()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            chatAttachmentRepository.runMaintenance()
            Result.success()
        } catch (throwable: Throwable) {
            Log.e(CHAT_STORAGE_MAINTENANCE_WORK_NAME, "Chat storage maintenance failed", throwable)
            Result.retry()
        }
    }
}
