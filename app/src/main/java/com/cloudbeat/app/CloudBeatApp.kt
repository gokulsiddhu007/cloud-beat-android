package com.cloudbeat.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.cloudbeat.app.data.download.OfflineDownloadManager
import com.cloudbeat.app.data.local.CloudBeatDatabase
import com.cloudbeat.app.data.preferences.SettingsStore
import com.cloudbeat.app.data.remote.AudiusApi
import com.cloudbeat.app.data.remote.CloudBeatApi
import com.cloudbeat.app.data.repository.MusicRepository
import com.cloudbeat.app.player.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var currentApiKey: String = ""
        private set

    @Volatile
    var currentServerHost: String = ""
        private set

    @Volatile
    var autoCacheEnabled: Boolean = true
        private set

    val settingsStore = SettingsStore(appContext)

    val mediaOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request()
            val key = currentApiKey
            val targetHost = currentServerHost
            // Never leak the Cloudflare API key to third-party hosts (Audius, SoundHelix, CDNs)
            val isCloudflareHost = targetHost.isNotBlank() &&
                req.url.host.equals(targetHost, ignoreCase = true)
            val finalRequest = if (isCloudflareHost && key.isNotBlank() && req.header("Authorization") == null) {
                req.newBuilder()
                    .header("Authorization", "Bearer $key")
                    .build()
            } else {
                req
            }
            chain.proceed(finalRequest)
        }
        .build()

    val api = CloudBeatApi(mediaOkHttpClient)
    val audiusApi = AudiusApi(mediaOkHttpClient)

    val database: CloudBeatDatabase = Room.databaseBuilder(
        appContext,
        CloudBeatDatabase::class.java,
        "cloudbeat.db"
    ).fallbackToDestructiveMigration().build()

    val downloadManager = OfflineDownloadManager(
        context = appContext,
        okHttpClient = mediaOkHttpClient,
        downloadDao = database.downloadDao()
    )

    val repository = MusicRepository(
        api = api,
        audiusApi = audiusApi,
        trackDao = database.trackDao(),
        playlistDao = database.playlistDao(),
        downloadDao = database.downloadDao(),
        recentPlayDao = database.recentPlayDao(),
        settingsStore = settingsStore
    )

    val playerController = PlayerController(
        context = appContext,
        onTrackStarted = { trackId ->
            scope.launch { repository.markPlayed(trackId) }
        }
    )

    init {
        scope.launch {
            settingsStore.settings.collect { settings ->
                currentApiKey = settings.apiKey.trim()
                currentServerHost = settings.serverUrl.toHttpUrlOrNull()?.host.orEmpty()
                autoCacheEnabled = settings.autoCache
            }
        }
    }
}

class CloudBeatApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(container.mediaOkHttpClient)
            .crossfade(true)
            .build()
    }
}
