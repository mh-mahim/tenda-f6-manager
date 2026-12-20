package com.tendaf6.manager.engine

import android.content.Context
import com.tendaf6.manager.core.router.TendaApiClient
import com.tendaf6.manager.data.AppDatabase
import com.tendaf6.manager.data.ConfigSnapshotEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ConfigSnapshotManager(
    private val context: Context,
    private val api: TendaApiClient,
    private val db: AppDatabase,
) {
    private fun snapshotDir(): File = File(context.filesDir, "config_snapshots").apply { mkdirs() }

    suspend fun takeSnapshot(reason: String): Result<ConfigSnapshotEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = api.downloadConfigBackup()
            val ts = System.currentTimeMillis()
            val file = File(snapshotDir(), "tenda_f6_$ts.cfg")
            file.writeBytes(bytes)
            val entity = ConfigSnapshotEntity(
                timestampMs = ts,
                reason = reason,
                filePath = file.absolutePath,
                sizeBytes = bytes.size.toLong(),
            )
            db.configSnapshotDao().insert(entity)
            entity
        }
    }

    suspend fun restoreSnapshot(snapshot: ConfigSnapshotEntity): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(snapshot.filePath)
            if (!file.exists()) error("Snapshot file is missing.")
            val res = api.uploadConfigBackup(file.name, file.readBytes())
            res.errCode
        }
    }

    suspend fun deleteSnapshot(snapshot: ConfigSnapshotEntity) = withContext(Dispatchers.IO) {
        runCatching { File(snapshot.filePath).delete() }
        db.configSnapshotDao().deleteById(snapshot.id)
    }
}
