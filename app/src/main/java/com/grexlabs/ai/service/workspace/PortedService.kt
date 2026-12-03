package com.grexlabs.ai.service.workspace

import android.content.Context
import android.os.Build
import android.util.Log
import com.grexlabs.ai.data.db.entity.WorkspaceEntity
import com.grexlabs.ai.data.repository.WorkspaceRepository
import com.grexlabs.ai.data.sync.WorkspaceExportMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.rerere.workspace.RootfsInstallProgress
import me.rerere.workspace.RootfsInstallStage
import me.rerere.workspace.WorkspaceShellStatus

private const val TAG = "WorkspaceEnvManager"

private const val DEFAULT_WORKSPACE_NAME = "Default"
private const val PYTHON_BOOTSTRAP_TIMEOUT_MS = 10 * 60_000L
private val PYTHON_BOOTSTRAP_COMMAND = """
    set -e
    if command -v apt-get >/dev/null 2>&1; then
      export DEBIAN_FRONTEND=noninteractive
      apt-get update
      apt-get install -y --no-install-recommends ca-certificates python3 python3-pip
    elif command -v apk >/dev/null 2>&1; then
      apk add --no-cache ca-certificates python3 py3-pip
    else
      echo "Unsupported rootfs package manager: expected apt-get or apk" >&2
      exit 1
    fi
    python3 --version
    python3 -m pip --version
""".trimIndent()

sealed interface WorkspaceEnvironmentTask {
    val workspaceId: String
    val workspaceName: String

    data class InstallingRootfs(
        override val workspaceId: String,
        override val workspaceName: String,
        val progress: RootfsInstallProgress,
    ) : WorkspaceEnvironmentTask

    data class InstallingPython(
        override val workspaceId: String,
        override val workspaceName: String,
    ) : WorkspaceEnvironmentTask

    data class Completed(
        override val workspaceId: String,
        override val workspaceName: String,
    ) : WorkspaceEnvironmentTask

    data class Failed(
        override val workspaceId: String,
        override val workspaceName: String,
        val error: String,
    ) : WorkspaceEnvironmentTask
}

class WorkspaceEnvironmentManager(
    private val context: Context,
    private val workspaceRepository: WorkspaceRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _tasks = MutableStateFlow<Map<String, WorkspaceEnvironmentTask>>(emptyMap())
    val tasks: StateFlow<Map<String, WorkspaceEnvironmentTask>> = _tasks.asStateFlow()

    private val jobs = mutableMapOf<String, Job>()

    fun isBusy(workspaceId: String): Boolean {
        val task = _tasks.value[workspaceId]
        return task is WorkspaceEnvironmentTask.InstallingRootfs || task is WorkspaceEnvironmentTask.InstallingPython
    }

    fun hasRunningTasks(): Boolean {
        return _tasks.value.values.any {
            it is WorkspaceEnvironmentTask.InstallingRootfs || it is WorkspaceEnvironmentTask.InstallingPython
        }
    }

    fun installRootfs(
        workspaceId: String,
        workspaceName: String,
        url: String,
        installPythonAfter: Boolean = false,
    ) {
        if (isBusy(workspaceId)) return

        val job = scope.launch {
            _tasks.update {
                it + (workspaceId to WorkspaceEnvironmentTask.InstallingRootfs(
                    workspaceId = workspaceId,
                    workspaceName = workspaceName,
                    progress = RootfsInstallProgress(stage = RootfsInstallStage.DOWNLOADING),
                ))
            }

            try {
                val installed = workspaceRepository.installRootfs(workspaceId, url) { progress ->
                    _tasks.update { current ->
                        val existing = current[workspaceId]
                        if (existing is WorkspaceEnvironmentTask.InstallingRootfs) {
                            current + (workspaceId to existing.copy(progress = progress))
                        } else {
                            current
                        }
                    }
                }
                if (!installed) {
                    error("Workspace not found: $workspaceId")
                }

                if (installPythonAfter) {
                    _tasks.update {
                        it + (workspaceId to WorkspaceEnvironmentTask.InstallingPython(
                            workspaceId = workspaceId,
                            workspaceName = workspaceName,
                        ))
                    }
                    installPythonInternal(workspaceId)
                }

                _tasks.update {
                    it + (workspaceId to WorkspaceEnvironmentTask.Completed(
                        workspaceId = workspaceId,
                        workspaceName = workspaceName,
                    ))
                }
            } catch (e: CancellationException) {
                _tasks.update { it - workspaceId }
                throw e
            } catch (error: Throwable) {
                Log.e(TAG, "installRootfs failed for workspace $workspaceId", error)
                _tasks.update {
                    it + (workspaceId to WorkspaceEnvironmentTask.Failed(
                        workspaceId = workspaceId,
                        workspaceName = workspaceName,
                        error = error.message ?: "Installation failed",
                    ))
                }
            } finally {
                jobs.remove(workspaceId)
            }
        }
        jobs[workspaceId] = job
    }

    fun installPython(
        workspaceId: String,
        workspaceName: String,
    ) {
        if (isBusy(workspaceId)) return

        val job = scope.launch {
            _tasks.update {
                it + (workspaceId to WorkspaceEnvironmentTask.InstallingPython(
                    workspaceId = workspaceId,
                    workspaceName = workspaceName,
                ))
            }

            try {
                installPythonInternal(workspaceId)
                _tasks.update {
                    it + (workspaceId to WorkspaceEnvironmentTask.Completed(
                        workspaceId = workspaceId,
                        workspaceName = workspaceName,
                    ))
                }
            } catch (e: CancellationException) {
                _tasks.update { it - workspaceId }
                throw e
            } catch (error: Throwable) {
                Log.e(TAG, "installPython failed for workspace $workspaceId", error)
                _tasks.update {
                    it + (workspaceId to WorkspaceEnvironmentTask.Failed(
                        workspaceId = workspaceId,
                        workspaceName = workspaceName,
                        error = error.message ?: "Python installation failed",
                    ))
                }
            } finally {
                jobs.remove(workspaceId)
            }
        }
        jobs[workspaceId] = job
    }

    /**
     * Pre-installs the (tiny) Linux rootfs for the default workspace so the shell and
     * workspace tools are ready for every chat without any manual step.
     */
    fun ensureDefaultWorkspaceRootfs() {
        scope.launch {
            val nativeLibDir = context.applicationInfo.nativeLibraryDir
            val runtime = workspaceRuntimeSupport(nativeLibDir)
            if (!runtime.supported) return@launch
            val workspace = findOrCreateDefaultWorkspace() ?: return@launch
            if (isBusy(workspace.id)) return@launch
            if (workspace.shellStatus == WorkspaceShellStatus.READY.name) return@launch
            installRootfs(
                workspaceId = workspace.id,
                workspaceName = workspace.name,
                url = defaultRootfsUrl(nativeLibDir),
                installPythonAfter = false,
            )
        }
    }

    fun autoRestoreWorkspaces(workspaces: List<WorkspaceExportMetadata>) {
        val targets = workspaces.filter { it.hasRootfs }
        if (targets.isEmpty()) return

        scope.launch {
            for (ws in targets) {
                if (isBusy(ws.id)) continue
                val nativeLibDir = context.applicationInfo.nativeLibraryDir
                val runtime = workspaceRuntimeSupport(nativeLibDir)
                if (!runtime.supported) {
                    Log.w(TAG, "Skipping auto-restore for workspace ${ws.id}: runtime unsupported on this device")
                    continue
                }
                val url = ws.rootfsUrl?.trim()?.ifBlank { null } ?: defaultRootfsUrl(nativeLibDir)
                installRootfs(
                    workspaceId = ws.id,
                    workspaceName = ws.name,
                    url = url,
                    installPythonAfter = ws.hasPython,
                )
                // Await completion of this workspace before starting the next to avoid thrashing CPU/bandwidth
                jobs[ws.id]?.join()
            }
        }
    }

    fun cancel(workspaceId: String) {
        jobs.remove(workspaceId)?.cancel()
        _tasks.update { it - workspaceId }
    }

    fun clearTask(workspaceId: String) {
        _tasks.update { it - workspaceId }
    }

    /** Finds the workspace named [DEFAULT_WORKSPACE_NAME], creating it when missing. */
    private suspend fun findOrCreateDefaultWorkspace(): WorkspaceEntity? {
        workspaceRepository.listFlow().first()
            .firstOrNull { it.name == DEFAULT_WORKSPACE_NAME }
            ?.let { return it }
        runCatching { workspaceRepository.create(DEFAULT_WORKSPACE_NAME) }
            .getOrNull()
            ?.let { return it }
        return workspaceRepository.listFlow().first().firstOrNull()
    }

    /** Installs python3 + pip inside the workspace rootfs using its package manager. */
    private suspend fun installPythonInternal(workspaceId: String) {
        val result = workspaceRepository.executeCommand(
            id = workspaceId,
            command = PYTHON_BOOTSTRAP_COMMAND,
            timeoutMillis = PYTHON_BOOTSTRAP_TIMEOUT_MS,
        )
        require(result.exitCode == 0 && !result.timedOut) {
            buildString {
                append("Python setup failed (exit=")
                append(result.exitCode)
                if (result.timedOut) append(", timed out")
                append(")")
                val stderr = result.stderr.trim()
                if (stderr.isNotBlank()) {
                    append(": ")
                    append(stderr.take(400))
                }
            }
        }
    }
}

data class WorkspaceRuntimeSupport(
    val supported: Boolean,
    val abi: String?,
    val message: String,
)

fun workspaceRuntimeSupport(nativeLibraryDir: String): WorkspaceRuntimeSupport {
    val nativePath = nativeLibraryDir.lowercase()
    val abi = when {
        "x86_64" in nativePath -> "x86_64"
        "arm64" in nativePath || "aarch64" in nativePath -> "arm64-v8a"
        "armeabi" in nativePath || "/arm" in nativePath || "\\arm" in nativePath -> "armeabi-v7a"
        else -> Build.SUPPORTED_64_BIT_ABIS.firstOrNull()
            ?: Build.SUPPORTED_ABIS.firstOrNull()
    }
    return when (abi) {
        "arm64-v8a", "x86_64", "armeabi-v7a", "armeabi" -> WorkspaceRuntimeSupport(
            supported = true,
            abi = abi,
            message = "",
        )
        else -> WorkspaceRuntimeSupport(
            supported = false,
            abi = abi,
            message = "Linux workspaces are not available for this device ABI: ${abi ?: "unknown"}.",
        )
    }
}

/**
 * Rootfs archives to try, in order. The first one that installs wins; the others are
 * fallbacks for devices where a base image does not work.
 */
fun rootfsUrlCandidates(nativeLibraryDir: String): List<String> {
    val nativePath = nativeLibraryDir.lowercase()
    val abi = when {
        "x86_64" in nativePath -> "x86_64"
        "arm64" in nativePath || "aarch64" in nativePath -> "arm64-v8a"
        "armeabi" in nativePath || "/arm" in nativePath -> "armeabi-v7a"
        else -> "arm64-v8a"
    }
    return when (abi) {
        "armeabi-v7a" -> listOf(
            "https://dl-cdn.alpinelinux.org/alpine/v3.24/releases/armv7/alpine-minirootfs-3.24.4-armv7.tar.gz",
            "https://dl-cdn.alpinelinux.org/alpine/v3.19/releases/armv7/alpine-minirootfs-3.19.9-armv7.tar.gz",
        )
        "x86_64" -> listOf(
            "https://mirrors.aliyun.com/ubuntu-cdimage/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.3-base-amd64.tar.gz",
            "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.3-base-amd64.tar.gz",
            "https://dl-cdn.alpinelinux.org/alpine/v3.24/releases/x86_64/alpine-minirootfs-3.24.4-x86_64.tar.gz",
        )
        else -> listOf(
            // Aliyun mirror first (fast + reliable from CN), then the official mirrors.
            "https://mirrors.aliyun.com/ubuntu-cdimage/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.3-base-arm64.tar.gz",
            "https://mirrors.tuna.tsinghua.edu.cn/ubuntu-cdimage/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.3-base-arm64.tar.gz",
            "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.3-base-arm64.tar.gz",
            "https://dl-cdn.alpinelinux.org/alpine/v3.24/releases/aarch64/alpine-minirootfs-3.24.4-aarch64.tar.gz",
        )
    }
}

fun defaultRootfsUrl(nativeLibraryDir: String): String {
    val nativePath = nativeLibraryDir.lowercase()
    val abi = when {
        "x86_64" in nativePath -> "x86_64"
        "arm64" in nativePath || "aarch64" in nativePath -> "arm64-v8a"
        "armeabi" in nativePath || "/arm" in nativePath || "\\arm" in nativePath -> "armeabi-v7a"
        else -> Build.SUPPORTED_64_BIT_ABIS.firstOrNull()
            ?: Build.SUPPORTED_ABIS.firstOrNull()
            ?: "arm64-v8a"
    }
    // Alpine minirootfs: tiny (~4 MB), musl based and works great with PRoot.
    return when (abi) {
        "armeabi-v7a", "armeabi" ->
            "https://dl-cdn.alpinelinux.org/alpine/v3.24/releases/armv7/alpine-minirootfs-3.24.4-armv7.tar.gz"
        "x86_64" ->
            "https://dl-cdn.alpinelinux.org/alpine/v3.24/releases/x86_64/alpine-minirootfs-3.24.4-x86_64.tar.gz"
        else ->
            "https://dl-cdn.alpinelinux.org/alpine/v3.24/releases/aarch64/alpine-minirootfs-3.24.4-aarch64.tar.gz"
    }
}
