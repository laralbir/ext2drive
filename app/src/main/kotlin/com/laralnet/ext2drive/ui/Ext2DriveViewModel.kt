package com.laralnet.ext2drive.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.laralnet.ext2drive.BuildConfig
import com.laralnet.ext2drive.Ext2DriveApplication
import com.laralnet.ext2drive.data.ThirdPartyLibrariesCatalog
import com.laralnet.ext2drive.data.drive.AuthRequestOutcome
import com.laralnet.ext2drive.data.preferences.UserSettings
import com.laralnet.ext2drive.data.storage.DemoCardProfile
import com.laralnet.ext2drive.data.storage.RemovableVolumeEvent
import com.laralnet.ext2drive.data.update.ApkInstallLaunchResult
import com.laralnet.ext2drive.data.update.UpdateCheckOutcome
import com.laralnet.ext2drive.domain.AppEnvironment
import com.laralnet.ext2drive.domain.ByteFormatter
import com.laralnet.ext2drive.domain.DriveFolderNavigator
import com.laralnet.ext2drive.domain.DriveHttpException
import com.laralnet.ext2drive.domain.ExternalVolumePromptPolicy
import com.laralnet.ext2drive.domain.model.AppUpdateState
import com.laralnet.ext2drive.domain.model.BackupMode
import com.laralnet.ext2drive.domain.model.BackupState
import com.laralnet.ext2drive.domain.model.CameraDetectionResult
import com.laralnet.ext2drive.domain.model.CameraRule
import com.laralnet.ext2drive.domain.model.ConflictResolution
import com.laralnet.ext2drive.domain.model.DetectedRemovableVolume
import com.laralnet.ext2drive.domain.model.DriveAccount
import com.laralnet.ext2drive.domain.model.DriveFolder
import com.laralnet.ext2drive.domain.model.EventLogEntry
import com.laralnet.ext2drive.domain.model.ExternalStorageDevice
import com.laralnet.ext2drive.domain.model.FileCategory
import com.laralnet.ext2drive.domain.model.LogLevel
import com.laralnet.ext2drive.domain.model.NetworkPolicy
import com.laralnet.ext2drive.domain.model.ReleaseUpdateInfo
import com.laralnet.ext2drive.domain.model.ScanProgress
import com.laralnet.ext2drive.domain.model.StorageFileItem
import com.laralnet.ext2drive.domain.model.ThirdPartyLibrary
import com.laralnet.ext2drive.domain.model.UpdateCheckFrequency
import com.laralnet.ext2drive.service.BackupForegroundService
import com.laralnet.ext2drive.service.BackupLaunchPayload
import com.laralnet.ext2drive.ui.theme.FontScaleOption
import com.laralnet.ext2drive.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class AppDestination(val label: String) {
    HOME("Inicio"),
    EXPLORER("Explorar"),
    BACKUP("Backup"),
    SETTINGS("Ajustes"),
    CAMERA_RULES("Reglas"),
    LOGS("Eventos"),
    ABOUT("Acerca de"),
}

enum class FileSyncBadge {
    NEW,
    UPLOADED,
    MODIFIED,
}

sealed interface UiOneShotEvent {
    data class LaunchAuthIntent(val intentSender: android.content.IntentSender) : UiOneShotEvent
    data class LaunchSystemIntent(val intent: Intent) : UiOneShotEvent
    data class LaunchSafPicker(val intent: Intent? = null) : UiOneShotEvent
    data class ShowMessage(val message: String) : UiOneShotEvent
}

data class Ext2DriveUiState(
    val currentDestination: AppDestination = AppDestination.HOME,
    val settings: UserSettings = UserSettings(),
    val devices: List<ExternalStorageDevice> = emptyList(),
    val activeDevice: ExternalStorageDevice? = null,
    val scannedItems: List<StorageFileItem> = emptyList(),
    val fileSyncBadges: Map<String, FileSyncBadge> = emptyMap(),
    val isScanningDevice: Boolean = false,
    val scanProgress: ScanProgress? = null,
    val pendingExternalVolumePrompt: DetectedRemovableVolume? = null,
    val detectedCamera: CameraDetectionResult = CameraDetectionResult.Unknown,
    val selectedRelativePaths: Set<String> = emptySet(),
    val explorerCurrentFolder: String = "",
    val explorerSearchQuery: String = "",
    val explorerCategoryFilter: FileCategory? = null,
    val explorerGridMode: Boolean = false,
    val backupState: BackupState = BackupState.Idle,
    val cameraRules: List<CameraRule> = emptyList(),
    val logs: List<EventLogEntry> = emptyList(),
    val networkSummary: String = "Wi-Fi conectado",
    val driveFolders: List<DriveFolder> = emptyList(),
    val driveFolderBreadcrumbs: List<DriveFolder> = listOf(DriveFolderNavigator.ROOT_FOLDER),
    val driveCurrentBrowsePath: String = DriveFolderNavigator.ROOT_FOLDER.name,
    val isLoadingDriveFolders: Boolean = false,
    val isCreatingDriveFolder: Boolean = false,
    val driveFolderError: String? = null,
    val driveFolderNeedsReauth: Boolean = false,
    val activeDemoProfile: DemoCardProfile? = null,
    val appEnvironment: AppEnvironment = AppEnvironment.PRODUCTION,
    val isDemoModeAllowed: Boolean = false,
    val libraries: List<ThirdPartyLibrary> = ThirdPartyLibrariesCatalog.all,
    val appUpdateState: AppUpdateState = AppUpdateState.Idle,
) {
    val totalScannedFilesCount: Int get() = scannedItems.count { !it.isDirectory }
    val totalScannedFilesBytes: Long get() = scannedItems.filterNot { it.isDirectory }.sumOf { it.sizeBytes }
    val selectedFilesCount: Int
        get() {
            if (selectedRelativePaths.isEmpty()) return 0
            return scannedItems.count { item ->
                !item.isDirectory && selectedRelativePaths.any { sel ->
                    item.relativePath == sel || item.relativePath.startsWith("$sel/")
                }
            }
        }
    val selectedFilesBytes: Long
        get() {
            if (selectedRelativePaths.isEmpty()) return 0L
            return scannedItems.filter { item ->
                !item.isDirectory && selectedRelativePaths.any { sel ->
                    item.relativePath == sel || item.relativePath.startsWith("$sel/")
                }
            }.sumOf { it.sizeBytes }
        }
}

class Ext2DriveViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as Ext2DriveApplication
    private val container = app.container

    private val _uiState = MutableStateFlow(
        Ext2DriveUiState(
            appEnvironment = container.appEnvironment,
            isDemoModeAllowed = container.isDemoModeAllowed,
            activeDemoProfile = if (container.isDemoModeAllowed) container.simulatedStorageRepository.currentProfile() else null,
        ),
    )
    val uiState: StateFlow<Ext2DriveUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiOneShotEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiOneShotEvent> = _events.asSharedFlow()

    private var didAutoCheckUpdatesThisSession = false
    private val volumePromptPolicy = ExternalVolumePromptPolicy()
    private val driveNavigator = DriveFolderNavigator()
    private var scanJob: Job? = null
    private var usbProbeJob: Job? = null

    init {
        viewModelScope.launch {
            container.settingsRepository.settings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
                refreshDevicesAndScan()
                checkMountedExternalVolumes()
                if (!didAutoCheckUpdatesThisSession) {
                    didAutoCheckUpdatesThisSession = true
                    maybeAutoCheckForUpdates(settings)
                }
            }
        }
        viewModelScope.launch {
            container.backupEngine.state.collect { backupState ->
                _uiState.update { it.copy(backupState = backupState) }
                if (backupState is BackupState.Completed) {
                    refreshSyncBadges()
                }
            }
        }
        viewModelScope.launch {
            container.eventLogStore.observeLogs().collect { logs ->
                _uiState.update { it.copy(logs = logs) }
            }
        }
        viewModelScope.launch {
            container.storageRepository.connectionEvents.collect {
                refreshDevicesAndScan()
            }
        }
        viewModelScope.launch {
            container.removableVolumeObserver.events.collect { event ->
                when (event) {
                    is RemovableVolumeEvent.VolumeMounted -> {
                        checkMountedExternalVolumes()
                        refreshDevicesAndScan()
                    }
                    is RemovableVolumeEvent.VolumeUnmounted,
                    RemovableVolumeEvent.UsbDeviceDetached -> {
                        usbProbeJob?.cancel()
                        checkMountedExternalVolumes()
                        refreshDevicesAndScan()
                    }
                    RemovableVolumeEvent.UsbDeviceAttached -> {
                        scheduleUsbVolumeProbes()
                    }
                }
            }
        }
        loadCameraRules()
        refreshNetworkSummary()
    }

    fun navigateTo(destination: AppDestination) {
        _uiState.update { it.copy(currentDestination = destination) }
        if (destination == AppDestination.CAMERA_RULES) loadCameraRules()
        if (destination == AppDestination.SETTINGS) refreshDriveFolders()
        refreshNetworkSummary()
    }

    fun refreshNetworkSummary() {
        _uiState.update {
            it.copy(networkSummary = container.networkMonitor.currentNetworkSummary())
        }
    }

    fun refreshDevicesAndScan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val activeLabel = _uiState.value.activeDevice?.label ?: "almacenamiento externo"
            _uiState.update {
                it.copy(
                    isScanningDevice = true,
                    scanProgress = ScanProgress(deviceLabel = activeLabel, percentage = 0),
                )
            }
            val devices = runCatching { container.storageRepository.getConnectedDevices() }.getOrDefault(emptyList())
            val currentId = _uiState.value.activeDevice?.id
            val active = devices.firstOrNull { it.id == currentId } ?: devices.firstOrNull()
            val rules = container.cameraRuleStore.getRules()
            val items = if (active != null) {
                _uiState.update {
                    it.copy(
                        devices = devices,
                        activeDevice = active,
                        scanProgress = ScanProgress(deviceLabel = active.label, percentage = 0),
                    )
                }
                try {
                    container.storageRepository.scanFiles(active) { progress ->
                        _uiState.update { it.copy(scanProgress = progress) }
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Throwable) {
                    emptyList()
                }
            } else {
                emptyList()
            }
            val detected = container.cameraDetector.detect(items, rules)

            _uiState.update {
                it.copy(
                    devices = devices,
                    activeDevice = active,
                    scannedItems = items,
                    detectedCamera = detected,
                    isScanningDevice = false,
                    scanProgress = null,
                    activeDemoProfile = container.simulatedStorageRepository.currentProfile(),
                    cameraRules = rules,
                )
            }
            refreshSyncBadges()
        }
    }

    private fun scheduleUsbVolumeProbes() {
        usbProbeJob?.cancel()
        usbProbeJob = viewModelScope.launch {
            val delays = listOf(0L, 1500L, 3500L)
            for (waitMs in delays) {
                if (waitMs > 0L) delay(waitMs)
                val prompted = checkMountedExternalVolumesNow()
                if (prompted != null) break
            }
        }
    }

    fun checkMountedExternalVolumes() {
        viewModelScope.launch {
            checkMountedExternalVolumesNow()
        }
    }

    private suspend fun checkMountedExternalVolumesNow(): DetectedRemovableVolume? {
        val savedDevices = runCatching { container.safStorageRepository.getConnectedDevices() }.getOrDefault(emptyList())
        val mountedVolumes = runCatching {
            container.safStorageRepository.getMountedRemovableVolumes(savedDevices)
        }.getOrDefault(emptyList())

        val bState = _uiState.value.backupState
        val isBackupRunning = bState is BackupState.Scanning ||
            bState is BackupState.Uploading ||
            bState is BackupState.AwaitingConflictResolution ||
            bState is BackupState.AwaitingUnknownOrigin

        val candidate = volumePromptPolicy.evaluate(
            mountedVolumes = mountedVolumes,
            activeDeviceId = _uiState.value.activeDevice?.id,
            isBackupRunning = isBackupRunning,
        )

        if (candidate != null && candidate.id != _uiState.value.pendingExternalVolumePrompt?.id) {
            Log.i("Ext2DriveStorage", "Detected removable volume: ${candidate.label} (${candidate.id})")
            appendInfoLog(
                "Hardware USB/SD",
                "Almacenamiento externo detectado: ${candidate.label}",
                "Preguntando al usuario si desea seleccionarlo para análisis y backup.",
            )
        }
        _uiState.update { it.copy(pendingExternalVolumePrompt = candidate) }
        return candidate
    }

    fun acceptExternalVolumePrompt(volume: DetectedRemovableVolume) {
        volumePromptPolicy.markSelected(volume.id)
        _uiState.update { it.copy(pendingExternalVolumePrompt = null) }

        val existingDevice = _uiState.value.devices.firstOrNull { it.id == volume.matchedAuthorizedDeviceId }
        if (volume.isAlreadyAuthorized && existingDevice != null) {
            selectActiveDevice(existingDevice)
            return
        }

        val targetedIntent = container.safStorageRepository.createOpenDocumentTreeIntentForVolume(volume.id)
        _events.tryEmit(UiOneShotEvent.LaunchSafPicker(targetedIntent))
    }

    fun dismissExternalVolumePrompt(volume: DetectedRemovableVolume) {
        volumePromptPolicy.dismiss(volume.id)
        _uiState.update { it.copy(pendingExternalVolumePrompt = null) }
    }

    private suspend fun refreshSyncBadges() {
        val state = _uiState.value
        val origin = (state.detectedCamera as? CameraDetectionResult.Detected)?.originKey ?: "custom"
        val map = mutableMapOf<String, FileSyncBadge>()
        for (item in state.scannedItems.filterNot { it.isDirectory }) {
            val rec = container.uploadedFileStore.findRecord(item.relativePath, origin)
            map[item.relativePath] = when {
                rec == null -> FileSyncBadge.NEW
                rec.fileSizeBytes != item.sizeBytes || kotlin.math.abs(rec.lastModifiedMillis - item.lastModifiedMillis) > 2_000L ->
                    FileSyncBadge.MODIFIED
                else -> FileSyncBadge.UPLOADED
            }
        }
        _uiState.update { it.copy(fileSyncBadges = map) }
    }

    fun selectActiveDevice(device: ExternalStorageDevice) {
        _uiState.update {
            it.copy(
                activeDevice = device,
                explorerCurrentFolder = "",
                selectedRelativePaths = emptySet(),
            )
        }
        refreshDevicesAndScan()
    }

    fun registerExternalTreeUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanningDevice = true,
                    scanProgress = ScanProgress(
                        deviceLabel = "Carpeta seleccionada",
                        percentage = 0,
                        currentPath = "Abriendo acceso a la unidad...",
                    ),
                )
            }
            val device = container.safStorageRepository.registerTreeUri(uri)
            if (device != null) {
                _uiState.update {
                    it.copy(
                        activeDevice = device,
                        scanProgress = ScanProgress(
                            deviceLabel = device.label,
                            percentage = 0,
                            currentPath = "Iniciando análisis...",
                        ),
                    )
                }
                appendInfoLog("Almacenamiento", "Unidad conectada", "Acceso concedido a ${device.label}")
                refreshDevicesAndScan()
                if (_uiState.value.settings.backupMode == BackupMode.AUTOMATIC) {
                    startFullBackup()
                }
            } else {
                _uiState.update { it.copy(isScanningDevice = false, scanProgress = null) }
                _events.tryEmit(UiOneShotEvent.ShowMessage("No se pudo abrir la carpeta seleccionada."))
            }
        }
    }

    fun selectDemoCardProfile(profile: DemoCardProfile) {
        if (!container.isDemoModeAllowed) return
        viewModelScope.launch {
            container.settingsRepository.updateDemoMode(true)
            container.simulatedStorageRepository.selectProfile(profile)
            _uiState.update {
                it.copy(
                    activeDemoProfile = profile,
                    explorerCurrentFolder = "",
                    selectedRelativePaths = emptySet(),
                )
            }
            appendInfoLog("Simulador SD", "Tarjeta conectada: ${profile.title}", profile.subtitle)
            refreshDevicesAndScan()
            if (_uiState.value.settings.backupMode == BackupMode.AUTOMATIC) {
                startFullBackup()
            }
        }
    }

    fun simulateModifiedFileOnCard() {
        if (!container.isDemoModeAllowed) return
        viewModelScope.launch {
            container.simulatedStorageRepository.simulateFileModified()
            refreshDevicesAndScan()
            _events.tryEmit(UiOneShotEvent.ShowMessage("Se modificó el primer archivo de la tarjeta para probar conflictos FileZilla."))
        }
    }

    fun simulateUsbDisconnect() {
        if (!container.isDemoModeAllowed) return
        viewModelScope.launch {
            container.simulatedStorageRepository.simulateDisconnect()
            appendWarningLog("Hardware USB/SD", "Desconexión simulada", "Se simuló la extracción física de la tarjeta SD.")
            refreshDevicesAndScan()
        }
    }

    fun reconnectDemoCard() {
        if (!container.isDemoModeAllowed) return
        viewModelScope.launch {
            container.simulatedStorageRepository.reconnectCurrentProfile()
            refreshDevicesAndScan()
        }
    }

    fun startFullBackup() {
        val device = _uiState.value.activeDevice ?: run {
            val msg = if (container.isDemoModeAllowed) {
                "Conecta una tarjeta SD o activa una tarjeta demo primero."
            } else {
                "Conecta una tarjeta SD o unidad USB OTG primero."
            }
            _events.tryEmit(UiOneShotEvent.ShowMessage(msg))
            return
        }
        BackupForegroundService.startBackup(
            app,
            BackupLaunchPayload(deviceId = device.id, backupAll = true),
        )
        navigateTo(AppDestination.BACKUP)
    }

    fun startSelectedBackup() {
        val device = _uiState.value.activeDevice ?: return
        val selected = _uiState.value.selectedRelativePaths.toList()
        if (selected.isEmpty()) {
            startFullBackup()
            return
        }
        BackupForegroundService.startBackup(
            app,
            BackupLaunchPayload(
                deviceId = device.id,
                selectedRelativePaths = selected,
                backupAll = false,
            ),
        )
        navigateTo(AppDestination.BACKUP)
    }

    fun abortBackup() {
        container.backupEngine.abortBackup()
        BackupForegroundService.abortBackup(app)
    }

    fun submitUnknownOriginFolder(folderName: String, saveAsRule: Boolean) {
        container.backupEngine.submitUnknownOriginFolder(folderName, saveAsRule)
        if (saveAsRule) loadCameraRules()
    }

    fun submitConflictResolution(resolution: ConflictResolution) {
        container.backupEngine.submitConflictResolution(resolution)
    }

    fun dismissBackupCompletion() {
        container.backupEngine.resetToIdle()
    }

    // Explorer controls
    fun openExplorerFolder(relativePath: String) {
        _uiState.update { it.copy(explorerCurrentFolder = relativePath) }
    }

    fun navigateExplorerUp() {
        val current = _uiState.value.explorerCurrentFolder
        if (current.isEmpty()) return
        val parent = current.substringBeforeLast('/', "")
        _uiState.update { it.copy(explorerCurrentFolder = parent) }
    }

    fun setExplorerSearchQuery(query: String) {
        _uiState.update { it.copy(explorerSearchQuery = query) }
    }

    fun setExplorerCategoryFilter(category: FileCategory?) {
        _uiState.update { it.copy(explorerCategoryFilter = category) }
    }

    fun toggleExplorerGridMode() {
        _uiState.update { it.copy(explorerGridMode = !it.explorerGridMode) }
    }

    fun toggleSelection(relativePath: String) {
        _uiState.update { state ->
            val next = state.selectedRelativePaths.toMutableSet()
            if (relativePath in next) next.remove(relativePath) else next.add(relativePath)
            state.copy(selectedRelativePaths = next)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedRelativePaths = emptySet()) }
    }

    // Camera rules CRUD
    fun loadCameraRules() {
        viewModelScope.launch {
            val rules = container.cameraRuleStore.getRules()
            _uiState.update { it.copy(cameraRules = rules) }
        }
    }

    fun toggleRuleEnabled(rule: CameraRule) {
        viewModelScope.launch {
            container.cameraRuleStore.upsertRule(rule.copy(isEnabled = !rule.isEnabled))
            loadCameraRules()
            refreshDevicesAndScan()
        }
    }

    fun saveCameraRule(rule: CameraRule) {
        viewModelScope.launch {
            container.cameraRuleStore.upsertRule(rule)
            appendInfoLog("Reglas", "Regla guardada: ${rule.name}", "Destino: ${rule.targetFolder}")
            loadCameraRules()
            refreshDevicesAndScan()
        }
    }

    fun deleteCameraRule(ruleId: String) {
        viewModelScope.launch {
            container.cameraRuleStore.deleteRule(ruleId)
            loadCameraRules()
            refreshDevicesAndScan()
        }
    }

    fun resetDefaultCameraRules() {
        viewModelScope.launch {
            container.cameraRuleStore.resetDefaults()
            appendInfoLog("Reglas", "Reglas restauradas", "Se restablecieron las firmas de cámara por defecto.")
            loadCameraRules()
            refreshDevicesAndScan()
        }
    }

    // Settings & Google Auth
    fun connectGoogleDriveAccount() {
        viewModelScope.launch {
            when (val outcome = container.googleAuthManager.requestDriveAuthorization()) {
                is AuthRequestOutcome.Authorized -> applyGoogleAccount(outcome.account)
                is AuthRequestOutcome.NeedsResolution -> {
                    _events.tryEmit(UiOneShotEvent.LaunchAuthIntent(outcome.pendingIntent.intentSender))
                }
                is AuthRequestOutcome.Failed -> {
                    appendWarningLog("Google Drive", "No se pudo conectar cuenta real", outcome.message)
                    _events.tryEmit(UiOneShotEvent.ShowMessage(outcome.message))
                }
            }
        }
    }

    fun handleGoogleAuthResult(data: Intent?) {
        viewModelScope.launch {
            when (val outcome = container.googleAuthManager.handleAuthorizationResult(data)) {
                is AuthRequestOutcome.Authorized -> applyGoogleAccount(outcome.account)
                is AuthRequestOutcome.NeedsResolution -> Unit
                is AuthRequestOutcome.Failed -> {
                    appendWarningLog("Google Drive", "Autorización no completada", outcome.message)
                    _events.tryEmit(UiOneShotEvent.ShowMessage(outcome.message))
                }
            }
        }
    }

    private suspend fun applyGoogleAccount(account: DriveAccount) {
        container.settingsRepository.updateDemoMode(false)
        container.settingsRepository.updateDriveAccount(account)
        appendInfoLog("Google Drive", "Cuenta vinculada", account.email)
        refreshDriveFolders()
    }

    fun enableDemoAccount() {
        if (!container.isDemoModeAllowed) return
        viewModelScope.launch {
            container.googleAuthManager.signOut()
            container.settingsRepository.updateDemoMode(true)
            container.settingsRepository.updateDriveAccount(
                DriveAccount(
                    email = "demo@ext2drive.laralnet.com",
                    displayName = "Cuenta Demo (Google Drive)",
                    isDemo = true,
                ),
            )
            container.settingsRepository.updateRootFolder("demo_root_backups", "Ext2Drive Backups")
            refreshDriveFolders()
            _events.tryEmit(UiOneShotEvent.ShowMessage("Modo demostración activado."))
        }
    }

    fun openDriveFolderBrowser() {
        driveNavigator.resetToRoot()
        syncNavigatorToUiState()
        refreshDriveFolders("root")
    }

    fun enterDriveFolder(folder: DriveFolder) {
        driveNavigator.enterFolder(folder)
        syncNavigatorToUiState()
        refreshDriveFolders(folder.id)
    }

    fun navigateDriveFolderUp() {
        if (!driveNavigator.navigateUp()) return
        syncNavigatorToUiState()
        refreshDriveFolders(driveNavigator.currentFolder.id)
    }

    fun navigateDriveBreadcrumb(index: Int) {
        driveNavigator.navigateToBreadcrumb(index)
        syncNavigatorToUiState()
        refreshDriveFolders(driveNavigator.currentFolder.id)
    }

    private fun syncNavigatorToUiState() {
        _uiState.update {
            it.copy(
                driveFolderBreadcrumbs = driveNavigator.breadcrumbs,
                driveCurrentBrowsePath = driveNavigator.currentDisplayPath,
            )
        }
    }

    fun refreshDriveFolders(parentId: String = driveNavigator.currentFolder.id) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingDriveFolders = true,
                    driveFolderError = null,
                    driveFolderNeedsReauth = false,
                )
            }
            runCatching { container.driveClient.listFolders(parentId) }
                .onSuccess { folders ->
                    Log.i("Ext2DriveDrive", "Listed ${folders.size} Drive folders under $parentId")
                    _uiState.update {
                        it.copy(
                            driveFolders = folders,
                            isLoadingDriveFolders = false,
                            driveFolderError = null,
                            driveFolderNeedsReauth = false,
                        )
                    }
                }
                .onFailure { t ->
                    val needsReauth = t is DriveHttpException && (t.statusCode == 401 || t.statusCode == 403)
                    val friendly = formatDriveFolderError(t)
                    Log.w("Ext2DriveDrive", "Failed listing Drive folders ($parentId): ${t.message}", t)
                    appendWarningLog("Google Drive", "No se pudieron listar carpetas", friendly)
                    _uiState.update {
                        it.copy(
                            isLoadingDriveFolders = false,
                            driveFolderError = friendly,
                            driveFolderNeedsReauth = needsReauth,
                        )
                    }
                }
        }
    }

    fun selectCurrentBrowseFolder(onSelected: () -> Unit = {}) {
        val current = driveNavigator.currentFolder
        val pathLabel = driveNavigator.currentDisplayPath
        viewModelScope.launch {
            container.settingsRepository.updateRootFolder(current.id, pathLabel)
            appendInfoLog("Google Drive", "Carpeta destino actualizada", pathLabel)
            _events.tryEmit(UiOneShotEvent.ShowMessage("Carpeta de backup: \"$pathLabel\"."))
            onSelected()
        }
    }

    fun selectDriveRootFolder(folder: DriveFolder, onSelected: () -> Unit = {}) {
        val pathLabel = driveNavigator.displayPathForChild(folder)
        viewModelScope.launch {
            container.settingsRepository.updateRootFolder(folder.id, pathLabel)
            appendInfoLog("Google Drive", "Carpeta destino actualizada", pathLabel)
            _events.tryEmit(UiOneShotEvent.ShowMessage("Carpeta de backup: \"$pathLabel\"."))
            onSelected()
        }
    }

    fun createAndSelectDriveFolder(
        name: String,
        selectAfterCreate: Boolean = true,
        onSuccess: () -> Unit = {},
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val parent = driveNavigator.currentFolder
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCreatingDriveFolder = true,
                    driveFolderError = null,
                    driveFolderNeedsReauth = false,
                )
            }
            runCatching {
                val created = container.driveClient.ensureFolderPath(parent.id, trimmed)
                if (selectAfterCreate) {
                    val pathLabel = driveNavigator.displayPathForChild(created)
                    container.settingsRepository.updateRootFolder(created.id, pathLabel)
                    created to pathLabel
                } else {
                    driveNavigator.enterFolder(created)
                    created to driveNavigator.currentDisplayPath
                }
            }.onSuccess { (created, pathLabel) ->
                Log.i("Ext2DriveDrive", "Created Drive folder '$pathLabel' (${created.id})")
                appendInfoLog("Google Drive", "Carpeta creada en Drive", "$pathLabel (${created.id})")
                syncNavigatorToUiState()
                _uiState.update {
                    it.copy(
                        isCreatingDriveFolder = false,
                        driveFolderError = null,
                        driveFolderNeedsReauth = false,
                    )
                }
                refreshDriveFolders(driveNavigator.currentFolder.id)
                val msg = if (selectAfterCreate) {
                    "Carpeta \"$pathLabel\" creada y seleccionada."
                } else {
                    "Carpeta \"${created.name}\" creada."
                }
                _events.tryEmit(UiOneShotEvent.ShowMessage(msg))
                if (selectAfterCreate) onSuccess()
            }.onFailure { t ->
                val needsReauth = t is DriveHttpException && (t.statusCode == 401 || t.statusCode == 403)
                val friendly = formatDriveFolderError(t)
                Log.w("Ext2DriveDrive", "Failed creating Drive folder '$trimmed' under ${parent.id}: ${t.message}", t)
                appendWarningLog("Google Drive", "Error creando carpeta '$trimmed'", friendly)
                _uiState.update {
                    it.copy(
                        isCreatingDriveFolder = false,
                        driveFolderError = friendly,
                        driveFolderNeedsReauth = needsReauth,
                    )
                }
            }
        }
    }

    private fun formatDriveFolderError(t: Throwable): String {
        return when (t) {
            is DriveHttpException -> when (t.statusCode) {
                401 -> "Sesión de Google Drive caducada o pendiente de permisos (HTTP 401). Pulsa «Autorizar Google Drive» para renovarla."
                403 -> "Permisos insuficientes para listar todas las carpetas existentes (HTTP 403). Pulsa «Autorizar Google Drive» para conceder acceso."
                else -> "Error HTTP ${t.statusCode} de Google Drive: ${t.responseBody.take(160)}"
            }
            else -> t.localizedMessage ?: "No se pudo comunicar con Google Drive."
        }
    }

    fun updateNetworkPolicy(policy: NetworkPolicy) {
        viewModelScope.launch { container.settingsRepository.updateNetworkPolicy(policy) }
    }

    fun updateBackupMode(mode: BackupMode) {
        viewModelScope.launch { container.settingsRepository.updateBackupMode(mode) }
    }

    fun updateMaxConcurrentUploads(count: Int) {
        viewModelScope.launch { container.settingsRepository.updateMaxConcurrentUploads(count) }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.settingsRepository.updateThemeMode(mode) }
    }

    fun updateFontScale(scale: FontScaleOption) {
        viewModelScope.launch { container.settingsRepository.updateFontScale(scale) }
    }

    fun updateAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateAutoCheckUpdates(enabled) }
    }

    fun updateCheckFrequency(frequency: UpdateCheckFrequency) {
        viewModelScope.launch { container.settingsRepository.updateCheckFrequency(frequency) }
    }

    fun updateAutoDownloadOnWifi(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateAutoDownloadOnWifi(enabled) }
    }

    private fun maybeAutoCheckForUpdates(settings: UserSettings) {
        if (!settings.autoCheckUpdates || settings.updateCheckFrequency == UpdateCheckFrequency.MANUAL) return
        val elapsed = System.currentTimeMillis() - settings.lastUpdateCheckMillis
        if (elapsed >= settings.updateCheckFrequency.intervalMillis) {
            checkForUpdates(manual = false)
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (_uiState.value.appUpdateState is AppUpdateState.Checking ||
            _uiState.value.appUpdateState is AppUpdateState.Downloading
        ) return

        viewModelScope.launch {
            _uiState.update { it.copy(appUpdateState = AppUpdateState.Checking) }
            val outcome = container.updateClient.checkLatestRelease(BuildConfig.VERSION_NAME)
            container.settingsRepository.updateLastCheckTimestamp(System.currentTimeMillis())

            when (outcome) {
                is UpdateCheckOutcome.UpToDate -> {
                    _uiState.update {
                        if (manual) AppUpdateState.UpToDate(outcome.currentVersion).let { s ->
                            it.copy(appUpdateState = s)
                        } else {
                            it.copy(appUpdateState = AppUpdateState.Idle)
                        }
                    }
                    if (manual) {
                        _events.tryEmit(UiOneShotEvent.ShowMessage("Ya tienes la última versión (v${outcome.currentVersion})."))
                    }
                }
                is UpdateCheckOutcome.UpdateAvailable -> {
                    val release = outcome.release
                    _uiState.update { it.copy(appUpdateState = AppUpdateState.UpdateAvailable(release)) }
                    appendInfoLog("Actualizador", "Nueva versión disponible: ${release.tagName}", release.apkFileName)
                    val settings = _uiState.value.settings
                    val wifiOk = container.networkMonitor.isNetworkAllowed(NetworkPolicy.WIFI_ONLY)
                    if (settings.autoDownloadOnWifi && wifiOk) {
                        downloadAvailableUpdate(release)
                    }
                }
                is UpdateCheckOutcome.Error -> {
                    _uiState.update {
                        if (manual) it.copy(appUpdateState = AppUpdateState.Error(outcome.message))
                        else it.copy(appUpdateState = AppUpdateState.Idle)
                    }
                    if (manual) {
                        _events.tryEmit(UiOneShotEvent.ShowMessage(outcome.message))
                    }
                }
            }
        }
    }

    fun downloadAvailableUpdate(releaseOverride: ReleaseUpdateInfo? = null) {
        val release = releaseOverride
            ?: (_uiState.value.appUpdateState as? AppUpdateState.UpdateAvailable)?.release
            ?: return

        viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(appUpdateState = AppUpdateState.Downloading(release, 0L, release.apkSizeBytes))
                }
                val file = container.updateClient.downloadApk(release) { sent, total ->
                    _uiState.update {
                        it.copy(appUpdateState = AppUpdateState.Downloading(release, sent, total))
                    }
                }
                appendInfoLog("Actualizador", "APK descargada: ${release.tagName}", file.absolutePath)
                _uiState.update {
                    it.copy(appUpdateState = AppUpdateState.ReadyToInstall(release, file.absolutePath))
                }
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: "No se pudo descargar la actualización desde GitHub."
                appendWarningLog("Actualizador", "Error descargando APK", msg)
                _uiState.update { it.copy(appUpdateState = AppUpdateState.Error(msg)) }
            }
        }
    }

    fun installDownloadedUpdate() {
        val state = _uiState.value.appUpdateState as? AppUpdateState.ReadyToInstall ?: return
        when (val res = container.apkInstaller.launchInstall(File(state.apkAbsolutePath))) {
            ApkInstallLaunchResult.LaunchedInstaller -> {
                viewModelScope.launch {
                    appendInfoLog("Actualizador", "Instalador lanzado", state.release.apkFileName)
                }
            }
            is ApkInstallLaunchResult.NeedsUnknownSourcesPermission -> {
                _events.tryEmit(
                    UiOneShotEvent.ShowMessage("Concede permiso para instalar aplicaciones de Ext2Drive y vuelve a pulsar Instalar."),
                )
                _events.tryEmit(UiOneShotEvent.LaunchSystemIntent(res.settingsIntent))
            }
            is ApkInstallLaunchResult.Failed -> {
                _events.tryEmit(UiOneShotEvent.ShowMessage(res.message))
            }
        }
    }

    fun dismissUpdateBanner() {
        _uiState.update { it.copy(appUpdateState = AppUpdateState.Idle) }
    }

    fun clearUploadedHistory() {
        viewModelScope.launch {
            container.uploadedFileStore.clearAll()
            container.simulatedDriveClient.clearSimulatedFiles()
            refreshSyncBadges()
            appendInfoLog("Historial", "Índice local limpiado", "Los archivos volverán a evaluarse en el próximo backup.")
            _events.tryEmit(UiOneShotEvent.ShowMessage("Historial de archivos subidos limpiado."))
        }
    }

    fun clearLogs() {
        viewModelScope.launch { container.eventLogStore.clearLogs() }
    }

    fun buildLogsExportText(): String {
        return _uiState.value.logs.joinToString("\n") { entry ->
            "[${entry.level}] ${entry.category} - ${entry.title}: ${entry.message}" +
                (entry.technicalDetail?.let { " ($it)" } ?: "")
        }
    }

    private suspend fun appendInfoLog(category: String, title: String, message: String) {
        container.eventLogStore.append(
            EventLogEntry(
                id = UUID.randomUUID().toString(),
                timestampMillis = System.currentTimeMillis(),
                level = LogLevel.INFO,
                category = category,
                title = title,
                message = message,
            ),
        )
    }

    private suspend fun appendWarningLog(category: String, title: String, message: String) {
        container.eventLogStore.append(
            EventLogEntry(
                id = UUID.randomUUID().toString(),
                timestampMillis = System.currentTimeMillis(),
                level = LogLevel.WARNING,
                category = category,
                title = title,
                message = message,
            ),
        )
    }
}
