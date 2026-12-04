package com.grexlabs.ai.di

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.http.HttpHeaders
import io.pebbletemplates.pebble.PebbleEngine
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import me.rerere.ai.provider.ProviderManager
import me.rerere.common.http.AcceptLanguageBuilder
import me.rerere.mediagen.provider.MediaGenerationManager
import com.grexlabs.ai.AppScope
import com.grexlabs.ai.BuildConfig
import com.grexlabs.ai.data.ai.AIRequestInterceptor
import com.grexlabs.ai.data.ai.ConversationMetaGenerator
import com.grexlabs.ai.data.ai.MemoryConsolidationScheduler
import com.grexlabs.ai.data.ai.MemoryConsolidator
import com.grexlabs.ai.data.ai.RequestLoggingInterceptor
import com.grexlabs.ai.data.ai.TranslationHandler
import com.grexlabs.ai.data.ai.UsageRecorder
import com.grexlabs.ai.data.ai.account.ProviderAccountManager
import com.grexlabs.ai.data.ai.mcp.McpManager
import com.grexlabs.ai.data.ai.transformers.AssistantTemplateLoader
import com.grexlabs.ai.data.ai.transformers.TemplateTransformer
import com.grexlabs.ai.data.datastore.SettingsStore
import com.grexlabs.ai.data.db.AppDatabase
import com.grexlabs.ai.data.db.AppDatabaseFactory
import com.grexlabs.ai.data.db.fts.MessageFtsManager
import com.grexlabs.ai.data.remote.ModelsDevUpdater
import com.grexlabs.ai.data.remote.RemoteFileStore
import com.grexlabs.ai.data.remote.GrexlabsAPI
import com.grexlabs.ai.data.remote.SettingsProxyAuthenticator
import com.grexlabs.ai.data.remote.SettingsProxySelector
import com.grexlabs.ai.data.remote.SettingsSocks5Authenticator
import com.grexlabs.ai.data.remote.SponsorAPI
import com.grexlabs.ai.data.sync.BackupManager
import com.grexlabs.ai.data.sync.S3Sync
import com.grexlabs.ai.data.sync.webdav.WebDavSync
import com.grexlabs.ai.service.memoryDreamKeepAlive
import me.rerere.common.platform.android.OkHttpPlatformHttpClient
import me.rerere.search.PlatformBingSearchClient
import me.rerere.search.SearchService
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.koin.dsl.module
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

val dataSourceModule = module {
    single {
        SettingsStore(context = get(), scope = get())
    }

    single {
        val context: Context = get()
        AppDatabaseFactory.create(context)
    }

    single {
        AssistantTemplateLoader(settingsStore = get())
    }

    single {
        val engine = PebbleEngine.Builder()
            .loader(get<AssistantTemplateLoader>())
            .defaultLocale(Locale.getDefault())
            .autoEscaping(false)
            .build()
        // 消息模板按助手 ID 缓存，内容取自设置，设置变了就让已编译的模板失效
        val settingsStore = get<SettingsStore>()
        get<AppScope>().launch {
            settingsStore.settingsFlow.collect { engine.templateCache.invalidateAll() }
        }
        engine
    }

    single { TemplateTransformer(engine = get(), settingsStore = get()) }

    single {
        get<AppDatabase>().conversationDao()
    }

    single {
        get<AppDatabase>().memoryDao()
    }

    single {
        get<AppDatabase>().memoryConsolidationDao()
    }

    single {
        get<AppDatabase>().genMediaDao()
    }

    single {
        get<AppDatabase>().messageNodeDao()
    }

    single {
        get<AppDatabase>().managedFileDao()
    }

    single {
        get<AppDatabase>().favoriteDao()
    }

    single {
        get<AppDatabase>().workspaceDao()
    }

    single {
        get<AppDatabase>().folderDao()
    }

    single {
        get<AppDatabase>().mediaCreationDao()
    }

    single {
        get<AppDatabase>().translationHistoryDao()
    }

    single {
        get<AppDatabase>().usageRecordDao()
    }

    single { get<AppDatabase>().chatEpisodeDao() }
    single { get<AppDatabase>().embeddingCacheDao() }
    single { get<AppDatabase>().usageStatsDao() }
    single { get<AppDatabase>().chatAttachmentDao() }
    single { get<AppDatabase>().conversationAttachmentRefDao() }

    single {
        UsageRecorder(dao = get(), scope = get<AppScope>())
    }

    single {
        MessageFtsManager(get())
    }

    single { McpManager(settingsStore = get(), appScope = get(), filesManager = get()) }

    single {
        MemoryConsolidator(
            providerManager = get(),
            usageRecorder = get(),
            memoryRepository = get(),
            conversationRepo = get(),
            consolidationDao = get(),
            settingsStore = get(),
        )
    }

    single {
        MemoryConsolidationScheduler(
            scope = get<AppScope>(),
            worker = get<MemoryConsolidator>(),
            keepAlive = memoryDreamKeepAlive(get<Context>()),
            isAppVisible = { ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) },
        )
    }

    single {
        TranslationHandler(providerManager = get(), usageRecorder = get())
    }

    single {
        ConversationMetaGenerator(context = get(), providerManager = get(), usageRecorder = get())
    }

    single<OkHttpClient> {
        val settingsStore: SettingsStore = get()
        val acceptLang = AcceptLanguageBuilder.fromAndroid(get())
            .build()
        java.net.Authenticator.setDefault(SettingsSocks5Authenticator(settingsStore))
        val initialNetworkSetting = settingsStore.settingsFlow.value.networkSetting
        val appliedProxySetting = AtomicReference(
            Triple(
                initialNetworkSetting.proxyUrl,
                initialNetworkSetting.proxyUsername,
                initialNetworkSetting.proxyPassword,
            )
        )
        lateinit var client: OkHttpClient
        client = OkHttpClient.Builder()
            .proxySelector(SettingsProxySelector(settingsStore))
            .proxyAuthenticator(SettingsProxyAuthenticator(settingsStore))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.MINUTES)
            .writeTimeout(120, TimeUnit.SECONDS)
            .followSslRedirects(true)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val networkSetting = settingsStore.settingsFlow.value.networkSetting
                val currentProxySetting = Triple(
                    networkSetting.proxyUrl,
                    networkSetting.proxyUsername,
                    networkSetting.proxyPassword,
                )
                if (appliedProxySetting.getAndSet(currentProxySetting) != currentProxySetting) {
                    client.connectionPool.evictAll()
                }

                val originalRequest = chain.request()
                val requestBuilder = originalRequest.newBuilder()
                    .addHeader(HttpHeaders.AcceptLanguage, acceptLang)

                if (originalRequest.header(HttpHeaders.UserAgent) == null) {
                    val userAgent = settingsStore.settingsFlow.value.networkSetting.userAgent
                        .trim()
                        .ifEmpty { "Grexlabs-Android/${BuildConfig.VERSION_NAME}" }
                    requestBuilder.addHeader(HttpHeaders.UserAgent, userAgent)
                }

                chain.proceed(requestBuilder.build())
            }
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                val contentTypeHeader = request.header("Content-Type")
                if (
                    contentTypeHeader != null &&
                    contentTypeHeader.contains(";") &&
                    contentTypeHeader.substringBefore(";").trim().equals("application/json", ignoreCase = true)
                ) {
                    chain.proceed(
                        request.newBuilder()
                            .header("Content-Type", contentTypeHeader.substringBefore(";").trim())
                            .build()
                    )
                } else {
                    chain.proceed(request)
                }
            }
            .addNetworkInterceptor(RequestLoggingInterceptor())
            .addInterceptor(AIRequestInterceptor())
            .addInterceptor(HttpLoggingInterceptor().apply {
                redactHeader("Proxy-Authorization")
                level = HttpLoggingInterceptor.Level.HEADERS
            })
            .build()
        client.also {
            SearchService.init(it, get())
            val platformClient = OkHttpPlatformHttpClient(it)
            SearchService.installPlatformHttpClient(platformClient)
            SearchService.installBingSearchClient(PlatformBingSearchClient(platformClient))
            SearchService.installAcceptLanguageProvider { acceptLang }
        }
    }

    single {
        SponsorAPI.create(get())
    }

    single {
        ModelsDevUpdater(context = get(), client = get())
    }

    single {
        ProviderAccountManager(
            settingsStore = get(),
            appScope = get(),
            client = get(),
        )
    }

    // On-device (LiteRT-LM) provider stack
    single { me.rerere.locallm.LocalModelStore(get()) }
    single { me.rerere.locallm.LiteRtCatalog(get()) }
    single {
        me.rerere.locallm.ModelInstall(
            context = get(),
            huggingFaceTokenProvider = { get<com.grexlabs.ai.data.datastore.SecretKeyManager>().getHuggingFaceToken() },
        )
    }
    single {
        me.rerere.locallm.LocalDownloadManager(
            context = get(),
            install = get(),
            store = get(),
            catalog = get(),
        )
    }
    single { me.rerere.locallm.LiteRtRuntime(context = get(), store = get()) }
    single { me.rerere.locallm.LiteRtEmbedder(context = get()) }
    single<me.rerere.common.inference.LocalInferenceManager> {
        com.grexlabs.ai.data.ai.local.AndroidLocalInferenceManager(
            liteRtRuntime = get(),
            embedder = get(),
            speechRuntime = get(),
        )
    }
    single {
        me.rerere.locallm.litert.LiteRtProvider(
            context = get(),
            runtime = get(),
            store = get(),
            embedder = get(),
            inferenceManager = get(),
        )
    }

    // On-device speech recognition (sherpa-onnx) stack
    single { me.rerere.asr.local.SherpaModelStore(get()) }
    single { me.rerere.asr.local.SherpaCatalog(get()) }
    single { me.rerere.asr.local.SherpaModelInstall(get()) }
    single {
        me.rerere.asr.local.SherpaDownloadManager(
            context = get(),
            install = get(),
            store = get(),
        )
    }
    single { me.rerere.asr.local.SherpaSttRuntime() }

    single {
        ProviderManager(client = get(), context = get(), accountCredentials = get<ProviderAccountManager>())
            .apply {
                registerProvider(
                    me.rerere.locallm.litert.LiteRtProvider.NAME,
                    get<me.rerere.locallm.litert.LiteRtProvider>(),
                )
            }
    }

    single { BackupManager(context = get(), database = get(), settingsStore = get(), json = get()) }

    single {
        WebDavSync(
            backupManager = get(),
            context = get(),
            httpClient = get()
        )
    }

    single<HttpClient> {
        HttpClient(OkHttp) {
            engine {
                config {
                    connectTimeout(20, TimeUnit.SECONDS)
                    readTimeout(10, TimeUnit.MINUTES)
                    writeTimeout(120, TimeUnit.SECONDS)
                    followSslRedirects(true)
                    followRedirects(true)
                    retryOnConnectionFailure(true)
                }
            }
        }
    }

    single {
        S3Sync(
            backupManager = get(),
            context = get(),
            httpClient = get()
        )
    }

    single {
        RemoteFileStore(
            settingsStore = get(),
            httpClient = get(),
            scope = get<AppScope>()
        )
    }

    single {
        MediaGenerationManager(client = get())
    }

    single<Retrofit> {
        Retrofit.Builder()
            .baseUrl("https://api.rikka-ai.com")
            .addConverterFactory(get<Json>().asConverterFactory("application/json; charset=UTF8".toMediaType()))
            .build()
    }

    single<GrexlabsAPI> {
        get<Retrofit>().create(GrexlabsAPI::class.java)
    }

    single {
        com.grexlabs.ai.data.ai.models.ModelCatalogService(
            context = get(),
            httpClient = get(),
            fileStore = get(),
        )
    }

    single {
        com.grexlabs.ai.data.ai.models.ModelMetadataResolver(
            snapshotProvider = { get<com.grexlabs.ai.data.ai.models.ModelCatalogService>().snapshotOrNull() }
        )
    }
}
