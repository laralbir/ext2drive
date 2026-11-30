package com.laralnet.ext2drive

import android.app.Application
import com.laralnet.ext2drive.data.DeviceEnvironmentDetector
import com.laralnet.ext2drive.data.drive.DelegatingDriveClient
import com.laralnet.ext2drive.data.drive.GoogleAuthManager
import com.laralnet.ext2drive.data.drive.GoogleDriveRestClient
import com.laralnet.ext2drive.data.drive.SimulatedDriveClient
import com.laralnet.ext2drive.data.local.Ext2DriveDatabaseHelper
import com.laralnet.ext2drive.data.local.SqliteCameraRuleStore
import com.laralnet.ext2drive.data.local.SqliteEventLogStore
import com.laralnet.ext2drive.data.local.SqliteUploadedFileStore
import com.laralnet.ext2drive.data.network.NetworkMonitor
import com.laralnet.ext2drive.data.preferences.SettingsRepository
import com.laralnet.ext2drive.data.storage.CompositeExternalStorageRepository
import com.laralnet.ext2drive.data.storage.RemovableVolumeObserver
import com.laralnet.ext2drive.data.storage.SafExternalStorageRepository
import com.laralnet.ext2drive.data.storage.SimulatedStorageRepository
import com.laralnet.ext2drive.data.update.ApkInstaller
import com.laralnet.ext2drive.data.update.GitHubReleaseUpdateClient
import com.laralnet.ext2drive.domain.BackupEngine
import com.laralnet.ext2drive.domain.BackupErrorHandler
import com.laralnet.ext2drive.domain.BackupPlanner
import com.laralnet.ext2drive.domain.CameraDetector
import com.laralnet.ext2drive.domain.ConflictResolver
import com.laralnet.ext2drive.domain.TransferTelemetryCalculator
import com.laralnet.ext2drive.service.BackupNotificationManager
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {

    val appEnvironment = DeviceEnvironmentDetector.currentEnvironment()
    val isDemoModeAllowed = appEnvironment.isDemoModeAllowed

    private val dbHelper = Ext2DriveDatabaseHelper(application)

    val settingsRepository = SettingsRepository(application, demoModeAllowed = isDemoModeAllowed)
    val uploadedFileStore = SqliteUploadedFileStore(dbHelper)
    val cameraRuleStore = SqliteCameraRuleStore(dbHelper)
    val eventLogStore = SqliteEventLogStore(dbHelper)

    val networkMonitor = NetworkMonitor(application)
    val googleAuthManager = GoogleAuthManager(application)

    private val okHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 12
            },
        )
        .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    val simulatedDriveClient = SimulatedDriveClient()
    val realDriveClient = GoogleDriveRestClient(
        httpClient = okHttpClient,
        tokenProvider = { googleAuthManager.getOrRefreshAccessToken(forceRefresh = false) },
        refreshTokenProvider = { googleAuthManager.getOrRefreshAccessToken(forceRefresh = true) },
    )
    val driveClient = DelegatingDriveClient(
        settingsRepository = settingsRepository,
        realClient = realDriveClient,
        simulatedClient = simulatedDriveClient,
        demoModeAllowed = isDemoModeAllowed,
    )

    val safStorageRepository = SafExternalStorageRepository(application, settingsRepository)
    val simulatedStorageRepository = SimulatedStorageRepository(scanStepDelayMillis = 35L)
    val storageRepository = CompositeExternalStorageRepository(
        safRepository = safStorageRepository,
        simulatedRepository = simulatedStorageRepository,
        settingsRepository = settingsRepository,
        demoModeAllowed = isDemoModeAllowed,
    )
    val removableVolumeObserver = RemovableVolumeObserver(
        context = application,
        onDisconnectCallback = { safStorageRepository.notifyExternalMediaChanged(connected = false) },
    )

    val cameraDetector = CameraDetector()
    val conflictResolver = ConflictResolver()
    val backupPlanner = BackupPlanner(uploadedFileStore)
    val errorHandler = BackupErrorHandler()
    val telemetryCalculator = TransferTelemetryCalculator()

    val backupEngine = BackupEngine(
        storageRepository = storageRepository,
        driveClient = driveClient,
        uploadedFileStore = uploadedFileStore,
        cameraRuleStore = cameraRuleStore,
        eventLogStore = eventLogStore,
        networkStatusProvider = networkMonitor,
        cameraDetector = cameraDetector,
        conflictResolver = conflictResolver,
        backupPlanner = backupPlanner,
        errorHandler = errorHandler,
        telemetryCalculator = telemetryCalculator,
    )

    val notificationManager = BackupNotificationManager(application)

    val updateClient = GitHubReleaseUpdateClient(
        httpClient = okHttpClient,
        updatesDir = File(application.cacheDir, "updates"),
    )
    val apkInstaller = ApkInstaller(application)
}

class Ext2DriveApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationManager.ensureChannels()
        container.removableVolumeObserver.start()
    }
}
