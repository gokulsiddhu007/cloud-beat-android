package com.cloudbeat.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.cloudbeat.app.data.download.OfflineDownloadManager
import com.cloudbeat.app.data.local.CloudBeatDatabase
import com.cloudbeat.app.data.preferences.SettingsStore
import com.cloudbeat.app.data.remote.CloudBeatApi
import com.cloudbeat.app.data.repository.MusicRepository
import com.cloudbeat.app.player.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var currentApiKey: String = ""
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
            val key = currentApiKey
            val request = if (key.isNotBlank() && chain.request().header("Authorization") == null) {
                chain.request().newBuilder()
                    .header("Authorization", "Bearer $key")
                    .build()
            } else {
                chain.request()
            }
            chain.proceed(request)
        }
        .build()

    val api = CloudBeatApi(mediaOkHttpClient)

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
