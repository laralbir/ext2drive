package com.laralnet.ext2drive.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.laralnet.ext2drive.domain.model.BackupMode
import com.laralnet.ext2drive.domain.model.DriveAccount
import com.laralnet.ext2drive.domain.model.NetworkPolicy
import com.laralnet.ext2drive.domain.model.UpdateCheckFrequency
import com.laralnet.ext2drive.domain.model.UploadConcurrency
import com.laralnet.ext2drive.ui.theme.FontScaleOption
import com.laralnet.ext2drive.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ext2drive_settings")

data class UserSettings(
    val driveAccount: DriveAccount? = null,
    val rootDriveFolderId: String = "root",
    val rootDriveFolderName: String = "Mi unidad",
    val networkPolicy: NetworkPolicy = NetworkPolicy.WIFI_ONLY,
    val backupMode: BackupMode = BackupMode.MANUAL,
    val maxConcurrentUploads: Int = UploadConcurrency.DEFAULT,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontScale: FontScaleOption = FontScaleOption.NORMAL,
    val demoModeEnabled: Boolean = false,
    val savedSafTreeUris: Set<String> = emptySet(),
    val autoCheckUpdates: Boolean = true,
    val updateCheckFrequency: UpdateCheckFrequency = UpdateCheckFrequency.DAILY,
    val autoDownloadOnWifi: Boolean = false,
    val lastUpdateCheckMillis: Long = 0L,
)

class SettingsRepository(
    private val context: Context,
    private val demoModeAllowed: Boolean = false,
) {

    private object Keys {
        val ACCOUNT_EMAIL = stringPreferencesKey("account_email")
        val ACCOUNT_NAME = stringPreferencesKey("account_name")
        val ACCOUNT_IS_DEMO = booleanPreferencesKey("account_is_demo")
        val ROOT_FOLDER_ID = stringPreferencesKey("root_folder_id")
        val ROOT_FOLDER_NAME = stringPreferencesKey("root_folder_name")
        val NETWORK_POLICY = stringPreferencesKey("network_policy")
        val BACKUP_MODE = stringPreferencesKey("backup_mode")
        val MAX_CONCURRENT_UPLOADS = intPreferencesKey("max_concurrent_uploads")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_SCALE = stringPreferencesKey("font_scale")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val SAF_TREE_URIS = stringSetPreferencesKey("saf_tree_uris")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val UPDATE_FREQUENCY = stringPreferencesKey("update_frequency")
        val AUTO_DOWNLOAD_WIFI = booleanPreferencesKey("auto_download_wifi")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val email = prefs[Keys.ACCOUNT_EMAIL]
        val rawDemo = demoModeAllowed && (prefs[Keys.DEMO_MODE] ?: true)
        val storedAccountIsDemo = prefs[Keys.ACCOUNT_IS_DEMO] ?: false
        val account = when {
            !email.isNullOrBlank() && (!storedAccountIsDemo || demoModeAllowed) -> DriveAccount(
                email = email,
                displayName = prefs[Keys.ACCOUNT_NAME] ?: email,
                isDemo = storedAccountIsDemo && demoModeAllowed,
            )
            rawDemo -> DriveAccount(
                email = "demo@ext2drive.laralnet.com",
                displayName = "Cuenta Demo (Google Drive)",
                isDemo = true,
            )
            else -> null
        }

        val rawRootId = prefs[Keys.ROOT_FOLDER_ID]
        val rawRootName = prefs[Keys.ROOT_FOLDER_NAME]
        val resolvedRootId = when {
            !demoModeAllowed && rawRootId == "demo_root_backups" -> "root"
            !rawRootId.isNullOrBlank() -> rawRootId
            rawDemo -> "demo_root_backups"
            else -> "root"
        }
        val resolvedRootName = when {
            !demoModeAllowed && rawRootId == "demo_root_backups" -> "Mi unidad"
            !rawRootName.isNullOrBlank() -> rawRootName
            rawDemo -> "Ext2Drive Backups"
            else -> "Mi unidad"
        }

        UserSettings(
            driveAccount = account,
            rootDriveFolderId = resolvedRootId,
            rootDriveFolderName = resolvedRootName,
            networkPolicy = prefs[Keys.NETWORK_POLICY]?.let { runCatching { NetworkPolicy.valueOf(it) }.getOrNull() }
                ?: NetworkPolicy.WIFI_ONLY,
            backupMode = prefs[Keys.BACKUP_MODE]?.let { runCatching { BackupMode.valueOf(it) }.getOrNull() }
                ?: BackupMode.MANUAL,
            maxConcurrentUploads = UploadConcurrency.clamp(
                prefs[Keys.MAX_CONCURRENT_UPLOADS] ?: UploadConcurrency.DEFAULT,
            ),
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            fontScale = prefs[Keys.FONT_SCALE]?.let { runCatching { FontScaleOption.valueOf(it) }.getOrNull() }
                ?: FontScaleOption.NORMAL,
            demoModeEnabled = rawDemo,
            savedSafTreeUris = prefs[Keys.SAF_TREE_URIS] ?: emptySet(),
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            updateCheckFrequency = prefs[Keys.UPDATE_FREQUENCY]?.let {
                runCatching { UpdateCheckFrequency.valueOf(it) }.getOrNull()
            } ?: UpdateCheckFrequency.DAILY,
            autoDownloadOnWifi = prefs[Keys.AUTO_DOWNLOAD_WIFI] ?: false,
            lastUpdateCheckMillis = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
        )
    }

    suspend fun updateDriveAccount(account: DriveAccount?) {
        context.dataStore.edit { prefs ->
            if (account == null) {
                prefs.remove(Keys.ACCOUNT_EMAIL)
                prefs.remove(Keys.ACCOUNT_NAME)
                prefs[Keys.ACCOUNT_IS_DEMO] = false
            } else {
                prefs[Keys.ACCOUNT_EMAIL] = account.email
                prefs[Keys.ACCOUNT_NAME] = account.displayName
                prefs[Keys.ACCOUNT_IS_DEMO] = account.isDemo
            }
        }
    }

    suspend fun updateRootFolder(folderId: String, folderName: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ROOT_FOLDER_ID] = folderId
            prefs[Keys.ROOT_FOLDER_NAME] = folderName
        }
    }

    suspend fun updateNetworkPolicy(policy: NetworkPolicy) {
        context.dataStore.edit { it[Keys.NETWORK_POLICY] = policy.name }
    }

    suspend fun updateBackupMode(mode: BackupMode) {
        context.dataStore.edit { it[Keys.BACKUP_MODE] = mode.name }
    }

    suspend fun updateMaxConcurrentUploads(count: Int) {
        context.dataStore.edit { it[Keys.MAX_CONCURRENT_UPLOADS] = UploadConcurrency.clamp(count) }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateFontScale(scale: FontScaleOption) {
        context.dataStore.edit { it[Keys.FONT_SCALE] = scale.name }
    }

    suspend fun updateDemoMode(enabled: Boolean) {
        val effective = demoModeAllowed && enabled
        context.dataStore.edit { prefs ->
            prefs[Keys.DEMO_MODE] = effective
            if (effective && prefs[Keys.ACCOUNT_EMAIL].isNullOrBlank()) {
                prefs[Keys.ROOT_FOLDER_ID] = "demo_root_backups"
                prefs[Keys.ROOT_FOLDER_NAME] = "Ext2Drive Backups"
            }
        }
    }

    suspend fun addSafTreeUri(uriString: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SAF_TREE_URIS] ?: emptySet()
            prefs[Keys.SAF_TREE_URIS] = current + uriString
        }
    }

    suspend fun updateAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun updateCheckFrequency(frequency: UpdateCheckFrequency) {
        context.dataStore.edit { it[Keys.UPDATE_FREQUENCY] = frequency.name }
    }

    suspend fun updateAutoDownloadOnWifi(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DOWNLOAD_WIFI] = enabled }
    }

    suspend fun updateLastCheckTimestamp(timestampMillis: Long) {
        context.dataStore.edit { it[Keys.LAST_UPDATE_CHECK] = timestampMillis }
    }
}
