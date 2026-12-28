package com.akash.appkhoji.data.diagnostics

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DumpRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _dumps = MutableStateFlow<List<DumpFileInfo>>(emptyList())
    val dumps: StateFlow<List<DumpFileInfo>> = _dumps.asStateFlow()

    val dumpDirectory: File
        get() {
            val dir = context.getExternalFilesDir("dumps") ?: File(context.filesDir, "dumps")
            if (!dir.exists()) dir.mkdirs()
            return dir
        }

    suspend fun saveDump(dump: NodeTreeDump): DumpFileInfo = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(dump.capturedAtMillis))
        val safeTag = dump.captureTag.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]"), "_")
            .trim('_')
            .ifBlank { "manual" }
        val fileName = "dump_${stamp}_${safeTag}.json"
        val target = uniqueFile(dumpDirectory, fileName)
        val encoded = json.encodeToString(dump)
        target.writeText(encoded, Charsets.UTF_8)

        val info = DumpFileInfo(
            fileName = target.name,
            absolutePath = target.absolutePath,
            sizeBytes = target.length(),
            modifiedAtMillis = target.lastModified(),
            summary = dump.summary,
            captureTag = dump.captureTag,
            activePackageName = dump.activePackageName,
        )
        refreshInternal()
        info
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        refreshInternal()
    }

    suspend fun readDump(fileName: String): NodeTreeDump? = withContext(Dispatchers.IO) {
        val file = File(dumpDirectory, fileName)
        if (!file.exists()) return@withContext null
        runCatching {
            json.decodeFromString<NodeTreeDump>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    suspend fun renameTag(fileName: String, newTag: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(dumpDirectory, fileName)
        if (!file.exists()) return@withContext false
        val cleanTag = newTag.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]"), "_")
            .trim('_')
            .ifBlank { "manual" }
        val parsed = runCatching {
            json.decodeFromString<NodeTreeDump>(file.readText(Charsets.UTF_8))
        }.getOrNull() ?: return@withContext false

        val updated = parsed.copy(captureTag = cleanTag)
        file.writeText(json.encodeToString(updated), Charsets.UTF_8)
        refreshInternal()
        true
    }

    suspend fun deleteDump(fileName: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(dumpDirectory, fileName)
        val deleted = file.exists() && file.delete()
        refreshInternal()
        deleted
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        dumpDirectory.listFiles()?.filter { it.isFile && it.extension == "json" }?.forEach { it.delete() }
        refreshInternal()
    }

    fun getShareUri(fileName: String): Uri? {
        val file = File(dumpDirectory, fileName)
        if (!file.exists()) return null
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }

    private fun refreshInternal() {
        val files = dumpDirectory.listFiles()
            ?.filter { it.isFile && it.extension == "json" }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

        _dumps.value = files.map { file ->
            val parsed = runCatching {
                json.decodeFromString<NodeTreeDump>(file.readText(Charsets.UTF_8))
            }.getOrNull()
            DumpFileInfo(
                fileName = file.name,
                absolutePath = file.absolutePath,
                sizeBytes = file.length(),
                modifiedAtMillis = file.lastModified(),
                summary = parsed?.summary,
                captureTag = parsed?.captureTag ?: "manual",
                activePackageName = parsed?.activePackageName,
            )
        }
    }

    private fun uniqueFile(dir: File, desiredName: String): File {
        val base = desiredName.removeSuffix(".json")
        var candidate = File(dir, desiredName)
        var counter = 2
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$counter.json")
            counter++
        }
        return candidate
    }
}
