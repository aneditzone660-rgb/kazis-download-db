package com.example

import android.app.Application
import com.example.analyzer.UrlAnalyzerEngine
import com.example.database.AppRepository
import com.example.database.KazisTubeDatabase
import com.example.downloader.DownloadEngine
import com.example.notifications.DownloadNotificationHelper
import com.example.providers.BackendApiClient
import com.example.providers.DirectHttpProvider
import com.example.providers.FuturePrivateApiProvider
import com.example.providers.OfficialApiProvider
import com.example.providers.ProviderRegistry
import com.example.storage.LocalStorageManager
import com.example.utils.NetworkUtils
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class KazisTubeApp : Application() {

    lateinit var database: KazisTubeDatabase
        private set
    lateinit var repository: AppRepository
        private set
    lateinit var okHttpClient: OkHttpClient
        private set
    lateinit var backendApiClient: BackendApiClient
        private set
    lateinit var providerRegistry: ProviderRegistry
        private set
    lateinit var urlAnalyzer: UrlAnalyzerEngine
        private set
    lateinit var storageManager: LocalStorageManager
        private set
    lateinit var notificationHelper: DownloadNotificationHelper
        private set
    lateinit var downloadEngine: DownloadEngine
        private set

    override fun onCreate() {
        super.onCreate()
        database = KazisTubeDatabase.getInstance(this)
        repository = AppRepository(database)

        okHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()

        backendApiClient = BackendApiClient(okHttpClient)
        providerRegistry = ProviderRegistry(
            listOf(
                DirectHttpProvider(okHttpClient),
                OfficialApiProvider(),
                FuturePrivateApiProvider(backendApiClient)
            )
        )

        urlAnalyzer = UrlAnalyzerEngine(
            providerRegistry = providerRegistry,
            isNetworkConnected = { NetworkUtils.isNetworkAvailable(this) }
        )

        storageManager = LocalStorageManager(this)
        notificationHelper = DownloadNotificationHelper(this)
        downloadEngine = DownloadEngine(
            context = this,
            okHttpClient = okHttpClient,
            repository = repository,
            storageManager = storageManager,
            notificationHelper = notificationHelper
        )
    }
}
