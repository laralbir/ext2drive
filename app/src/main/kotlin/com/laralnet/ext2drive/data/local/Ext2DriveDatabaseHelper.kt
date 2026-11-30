package com.laralnet.ext2drive.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.laralnet.ext2drive.domain.DefaultCameraRules
import com.laralnet.ext2drive.domain.model.CameraRule
import com.laralnet.ext2drive.domain.model.EventLogEntry
import com.laralnet.ext2drive.domain.model.LogLevel
import com.laralnet.ext2drive.domain.model.UploadedFileRecord
import com.laralnet.ext2drive.domain.port.CameraRuleStore
import com.laralnet.ext2drive.domain.port.EventLogStore
import com.laralnet.ext2drive.domain.port.UploadedFileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Ext2DriveDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {
    init {
        setWriteAheadLoggingEnabled(true)
    }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE uploaded_files (
                id TEXT PRIMARY KEY,
                local_relative_path TEXT NOT NULL,
                camera_origin TEXT NOT NULL,
                drive_file_id TEXT NOT NULL,
                drive_folder_id TEXT NOT NULL,
                file_size INTEGER NOT NULL,
                last_modified_ms INTEGER NOT NULL,
                md5_checksum TEXT,
                uploaded_at_ms INTEGER NOT NULL,
                UNIQUE(local_relative_path, camera_origin)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE camera_rules (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                target_folder TEXT NOT NULL,
                folder_patterns_json TEXT NOT NULL,
                file_extensions_json TEXT NOT NULL,
                filename_prefixes_json TEXT NOT NULL,
                priority INTEGER NOT NULL,
                is_custom INTEGER NOT NULL,
                is_enabled INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE event_logs (
                id TEXT PRIMARY KEY,
                timestamp_ms INTEGER NOT NULL,
                level TEXT NOT NULL,
                category TEXT NOT NULL,
                title TEXT NOT NULL,
                message TEXT NOT NULL,
                technical_detail TEXT
            )
            """.trimIndent(),
        )
        seedDefaultRules(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun seedDefaultRules(db: SQLiteDatabase) {
        DefaultCameraRules.all.forEach { rule ->
            db.insertWithOnConflict(
                "camera_rules",
                null,
                rule.toContentValues(),
                SQLiteDatabase.CONFLICT_IGNORE,
            )
        }
    }

    companion object {
        private const val DATABASE_NAME = "ext2drive.db"
        private const val DATABASE_VERSION = 1
    }
}

private val json = Json { ignoreUnknownKeys = true }

private fun CameraRule.toContentValues(): ContentValues = ContentValues().apply {
    put("id", id)
    put("name", name)
    put("target_folder", targetFolder)
    put("folder_patterns_json", json.encodeToString(folderPatterns))
    put("file_extensions_json", json.encodeToString(fileExtensions))
    put("filename_prefixes_json", json.encodeToString(filenamePrefixes))
    put("priority", priority)
    put("is_custom", if (isCustom) 1 else 0)
    put("is_enabled", if (isEnabled) 1 else 0)
}

class SqliteUploadedFileStore(
    private val dbHelper: Ext2DriveDatabaseHelper,
) : UploadedFileStore {

    override suspend fun findRecord(localRelativePath: String, cameraOrigin: String): UploadedFileRecord? =
        withContext(Dispatchers.IO) {
            dbHelper.readableDatabase.rawQuery(
                """
                SELECT id, local_relative_path, camera_origin, drive_file_id, drive_folder_id,
                       file_size, last_modified_ms, md5_checksum, uploaded_at_ms
                FROM uploaded_files
                WHERE local_relative_path = ? AND camera_origin = ?
                LIMIT 1
                """.trimIndent(),
                arrayOf(localRelativePath, cameraOrigin),
            ).use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                UploadedFileRecord(
                    id = cursor.getString(0),
                    localRelativePath = cursor.getString(1),
                    cameraOrigin = cursor.getString(2),
                    driveFileId = cursor.getString(3),
                    driveFolderId = cursor.getString(4),
                    fileSizeBytes = cursor.getLong(5),
                    lastModifiedMillis = cursor.getLong(6),
                    md5Checksum = cursor.getString(7),
                    uploadedAtMillis = cursor.getLong(8),
                )
            }
        }

    override suspend fun saveRecord(record: UploadedFileRecord) {
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put("id", record.id)
                put("local_relative_path", record.localRelativePath)
                put("camera_origin", record.cameraOrigin)
                put("drive_file_id", record.driveFileId)
                put("drive_folder_id", record.driveFolderId)
                put("file_size", record.fileSizeBytes)
                put("last_modified_ms", record.lastModifiedMillis)
                put("md5_checksum", record.md5Checksum)
                put("uploaded_at_ms", record.uploadedAtMillis)
            }
            dbHelper.writableDatabase.insertWithOnConflict(
                "uploaded_files",
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }
    }

    override suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            dbHelper.writableDatabase.delete("uploaded_files", null, null)
        }
    }
}

class SqliteCameraRuleStore(
    private val dbHelper: Ext2DriveDatabaseHelper,
) : CameraRuleStore {

    override suspend fun getRules(): List<CameraRule> = withContext(Dispatchers.IO) {
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT id, name, target_folder, folder_patterns_json, file_extensions_json,
                   filename_prefixes_json, priority, is_custom, is_enabled
            FROM camera_rules
            ORDER BY priority ASC, name ASC
            """.trimIndent(),
            null,
        ).use { cursor ->
            val list = mutableListOf<CameraRule>()
            while (cursor.moveToNext()) {
                list.add(
                    CameraRule(
                        id = cursor.getString(0),
                        name = cursor.getString(1),
                        targetFolder = cursor.getString(2),
                        folderPatterns = runCatching { json.decodeFromString<List<String>>(cursor.getString(3)) }.getOrDefault(emptyList()),
                        fileExtensions = runCatching { json.decodeFromString<List<String>>(cursor.getString(4)) }.getOrDefault(emptyList()),
                        filenamePrefixes = runCatching { json.decodeFromString<List<String>>(cursor.getString(5)) }.getOrDefault(emptyList()),
                        priority = cursor.getInt(6),
                        isCustom = cursor.getInt(7) == 1,
                        isEnabled = cursor.getInt(8) == 1,
                    ),
                )
            }
            if (list.isEmpty()) DefaultCameraRules.all else list
        }
    }

    override suspend fun upsertRule(rule: CameraRule) {
        withContext(Dispatchers.IO) {
            dbHelper.writableDatabase.insertWithOnConflict(
                "camera_rules",
                null,
                rule.toContentValues(),
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }
    }

    override suspend fun deleteRule(ruleId: String) {
        withContext(Dispatchers.IO) {
            dbHelper.writableDatabase.delete("camera_rules", "id = ?", arrayOf(ruleId))
        }
    }

    override suspend fun resetDefaults() {
        withContext(Dispatchers.IO) {
            val db = dbHelper.writableDatabase
            db.delete("camera_rules", null, null)
            DefaultCameraRules.all.forEach { rule ->
                db.insertWithOnConflict(
                    "camera_rules",
                    null,
                    rule.toContentValues(),
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
        }
    }
}

class SqliteEventLogStore(
    private val dbHelper: Ext2DriveDatabaseHelper,
) : EventLogStore {
    private val logsFlow = MutableStateFlow(queryAllLogs())

    override fun observeLogs(): Flow<List<EventLogEntry>> = logsFlow.asStateFlow()

    override suspend fun append(entry: EventLogEntry) {
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put("id", entry.id)
                put("timestamp_ms", entry.timestampMillis)
                put("level", entry.level.name)
                put("category", entry.category)
                put("title", entry.title)
                put("message", entry.message)
                put("technical_detail", entry.technicalDetail)
            }
            dbHelper.writableDatabase.insertWithOnConflict(
                "event_logs",
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE,
            )
            // Keep latest 300 logs so storage stays bounded
            dbHelper.writableDatabase.execSQL(
                "DELETE FROM event_logs WHERE id NOT IN (SELECT id FROM event_logs ORDER BY timestamp_ms DESC LIMIT 300)",
            )
            logsFlow.value = queryAllLogs()
        }
    }

    override suspend fun clearLogs() {
        withContext(Dispatchers.IO) {
            dbHelper.writableDatabase.delete("event_logs", null, null)
            logsFlow.value = emptyList()
        }
    }

    private fun queryAllLogs(): List<EventLogEntry> {
        return dbHelper.readableDatabase.rawQuery(
            """
            SELECT id, timestamp_ms, level, category, title, message, technical_detail
            FROM event_logs
            ORDER BY timestamp_ms DESC
            LIMIT 300
            """.trimIndent(),
            null,
        ).use { cursor ->
            val items = mutableListOf<EventLogEntry>()
            while (cursor.moveToNext()) {
                items.add(
                    EventLogEntry(
                        id = cursor.getString(0),
                        timestampMillis = cursor.getLong(1),
                        level = runCatching { LogLevel.valueOf(cursor.getString(2)) }.getOrDefault(LogLevel.INFO),
                        category = cursor.getString(3),
                        title = cursor.getString(4),
                        message = cursor.getString(5),
                        technicalDetail = cursor.getString(6),
                    ),
                )
            }
            items
        }
    }
}
