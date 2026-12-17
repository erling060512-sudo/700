package com.taiying.zsb700

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream

/**
 * 专升本700词 · 语音资源包（壳端）。
 *
 * 在线下载拉项目 Release 托管的整包 zip：Range 断点续传，下载后校验
 * 大小与 SHA-256，再暂存解包、核对 manifest 条数，全部通过才替换现有包。
 * 导入走 SAF 选 zip，同一套暂存解包。播放时拦截在线发音请求，命中本地
 * 文件直接喂 WebResourceResponse，未命中放行网络，页面发音逻辑不动。
 *
 * 存储：filesDir/voice-pack/audio/<sha1>.mp3 + manifest.json，
 * sha1 = SHA-1 hex of UTF-8 bytes of "<accent>\n<text>"，accent ∈ {US, UK}。
 * 未下完的整包留在 filesDir/voice-pack-<sha 前 12 位>.zip.part，
 * 失败保留进度，下次点在线下载继续；校验/解包失败不替换已有资源包。
 */
class VoicePackManager(context: Context) {

    // 只持有 applicationContext，不持有 Activity，避免后台下载拖住已销毁的页面。
    private val appContext: Context = context.applicationContext

    /** 事件出口：MainActivity 设置，销毁时清空；回调可能来自后台线程。 */
    @Volatile
    var eventSink: ((JSONObject) -> Unit)? = null

    private data class PackConfig(
        val version: String,
        val url: String,
        val size: Long,
        val sha256: String
    )

    private data class InstallResult(
        val count: Int,
        val bytes: Long,
        val missing: Int,
        val packVersion: String?
    )

    companion object {
        private const val FORMAT = "zsb700-voice-pack"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0 Mobile Safari/537.36"

        // version.json 拉不到/配置无效时的兜底，与仓库 version.json 同步维护。
        private val FALLBACK_CONFIG = PackConfig(
            version = "1.1",
            url = "https://github.com/erling060512-sudo/700/releases/download/" +
                "voice-pack-v1/zsb700-voice-pack-v1.zip",
            size = 78259018L,
            sha256 = "0e7c41e95f2c6e06caca7f9d8bf486e6b645d2e88911cdfd731f6e8b8a2f0189"
        )
        private val VERSION_JSON_URLS = listOf(
            "https://erling060512-sudo.github.io/700/version.json",
            "https://raw.githubusercontent.com/erling060512-sudo/700/main/version.json",
            "https://cdn.jsdelivr.net/gh/erling060512-sudo/700@main/version.json"
        )
        private val PACK_URL_REGEX = Regex(
            """^https://github\.com/erling060512-sudo/700/releases/download/[^/]+/[^/?#]+\.zip$"""
        )
        private val SHA256_REGEX = Regex("""^[0-9a-fA-F]{64}$""")

        // 进程级共享：Activity 重建后新 Manager 也能看到“正在下载”，防重复启动。
        private val downloading = AtomicBoolean(false)
        private val importing = AtomicBoolean(false)

        // v2.23：下载/导入/删除共用一把操作锁。此前三者只互相看对方的标志
        // 再 CAS 自己的标志，两个操作同时进来可能都通过检查（都看到对方
        // 没在跑），然后共用同一个暂存目录互相踩；删除更是只检查不占锁，
        // 删一半时导入能启动、删除线程随后把新包/暂存目录一并删掉。现在
        // 先 CAS 这把锁才算占位，下载/导入标志只作状态显示，删除也占锁。
        private val operating = AtomicBoolean(false)

        /** sha1 文件名：SHA-1 hex of UTF-8 "<accent>\n<text>"，与打包端逐字一致。 */
        fun fileNameFor(accent: String, text: String): String {
            val digest = MessageDigest.getInstance("SHA-1")
                .digest("$accent\n$text".toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) } + ".mp3"
        }

        /** MP3 头校验：ID3 标签，或帧同步 0xFFEx。 */
        fun isValidMp3(bytes: ByteArray): Boolean {
            if (bytes.size < 3) return false
            if (bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() &&
                bytes[2] == '3'.code.toByte()
            ) return true
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            return b0 == 0xFF && (b1 and 0xE0) == 0xE0
        }

        fun isValidMp3File(file: File): Boolean {
            if (!file.isFile || file.length() <= 0L) return false
            return try {
                FileInputStream(file).use { input ->
                    val head = ByteArray(3)
                    val n = input.read(head)
                    n == 3 && isValidMp3(head)
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun packDir(): File = File(appContext.filesDir, "voice-pack")
    private fun audioDir(): File = File(packDir(), "audio")
    private fun manifestFile(): File = File(packDir(), "manifest.json")
    private fun partialFile(config: PackConfig): File =
        File(appContext.filesDir, "voice-pack-${config.sha256.take(12)}.zip.part")

    private fun emit(event: JSONObject) {
        try {
            eventSink?.invoke(event)
        } catch (_: Exception) {
            // 页面已销毁/回调抛错都不影响下载本身。
        }
    }

    private fun emitError(message: String) {
        emit(JSONObject().put("type", "error").put("message", message))
    }

    private fun emitProgress(phase: String, done: Long, total: Long, unit: String? = null) {
        val event = JSONObject()
            .put("type", "progress")
            .put("phase", phase)
            .put("done", done)
            .put("total", total)
            .put("bytes", done)
        if (unit != null) event.put("unit", unit)
        emit(event)
    }

    // ---------- 状态 ----------

    /**
     * {installed, count, bytes, packVersion, downloading, partialBytes}。
     * count 按 manifest 条目里本地文件齐全的条数算（双口音共用同一物理
     * 文件时也算两条），bytes 是本地音频文件总大小。
     */
    fun statusJson(): String {
        val files = try {
            audioDir().listFiles()?.filter {
                it.isFile && it.name.endsWith(".mp3") && it.length() > 0L
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        val bytes = files.sumOf { it.length() }
        val fileNames = files.mapTo(HashSet()) { it.name }
        val count = manifestEntryCount(fileNames) ?: files.size
        val partialBytes = try {
            appContext.filesDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("voice-pack-") && it.name.endsWith(".zip.part") }
                ?.maxOfOrNull { it.length() } ?: 0L
        } catch (_: Exception) {
            0L
        }
        return JSONObject()
            .put("installed", count > 0)
            .put("count", count)
            .put("bytes", bytes)
            .put("packVersion", readPackVersion() ?: JSONObject.NULL)
            .put("downloading", downloading.get())
            .put("partialBytes", partialBytes)
            .toString()
    }

    private fun readManifest(): JSONObject? {
        return try {
            val f = manifestFile()
            if (!f.isFile) null else JSONObject(f.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    private fun manifestEntryCount(fileNames: Set<String>): Int? {
        val entries = readManifest()?.optJSONArray("entries") ?: return null
        var count = 0
        for (i in 0 until entries.length()) {
            val file = entries.optJSONObject(i)?.optString("file") ?: continue
            if (file.substringAfterLast('/') in fileNames) count++
        }
        return count
    }

    // manifest 可能有四千多条，不必整份解析；packVersion 在文件头几 KB 内。
    private fun readPackVersion(): String? {
        return try {
            val f = manifestFile()
            if (!f.isFile) return null
            val head = FileInputStream(f).use { input ->
                val buf = ByteArray(4096)
                val n = input.read(buf)
                if (n <= 0) "" else String(buf, 0, n, Charsets.UTF_8)
            }
            Regex(""""packVersion"\s*:\s*"([^"]*)"""").find(head)?.groupValues?.get(1)
        } catch (_: Exception) {
            null
        }
    }

    // ---------- 在线下载整包 ----------

    /**
     * payloadJson 可为页面传来的 {"voicePack": {version,url,size,sha256}}，
     * 也兼容旧版清单数组（内容忽略）。配置优先用页面传的，其次拉
     * version.json，最后用内置直链兜底。
     */
    fun startDownload(payloadJson: String) {
        if (!operating.compareAndSet(false, true)) { // v2.23：与导入/删除互斥
            emitError(
                when {
                    importing.get() -> "语音包正在导入，请稍后再下载"
                    downloading.get() -> "语音包正在下载中"
                    else -> "语音包正在删除，请稍后再下载"
                }
            )
            return
        }
        downloading.set(true)
        Thread {
            try {
                downloadWholePack(payloadJson)
            } catch (e: Exception) {
                emitError("语音资源包下载失败：${e.message ?: "未知错误"}，可点「在线下载」重试")
            } finally {
                downloading.set(false)
                operating.set(false)
            }
        }.apply { isDaemon = true }.start()
    }

    private fun parsePackConfig(obj: JSONObject?): PackConfig? {
        if (obj == null) return null
        val version = obj.optString("version").trim()
        val url = obj.optString("url").trim()
        val size = obj.optLong("size", 0L)
        val sha256 = obj.optString("sha256").trim().lowercase()
        if (version.isEmpty() || size <= 0L) return null
        if (!PACK_URL_REGEX.matches(url)) return null
        if (!SHA256_REGEX.matches(sha256)) return null
        return PackConfig(version, url, size, sha256)
    }

    private fun configFromPayload(payloadJson: String): PackConfig? {
        return try {
            parsePackConfig(JSONObject(payloadJson).optJSONObject("voicePack"))
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchRemotePackConfig(): PackConfig? {
        for (url in VERSION_JSON_URLS) {
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 12000
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    if (conn.responseCode !in 200..299) continue
                    val text = conn.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        var total = 0
                        while (total < buf.size) {
                            val n = input.read(buf, total, buf.size - total)
                            if (n < 0) break
                            total += n
                        }
                        String(buf, 0, total, Charsets.UTF_8)
                    }
                    parsePackConfig(JSONObject(text).optJSONObject("voicePack"))?.let {
                        return it
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                // 换下一条直链；全失败用兜底配置。
            }
        }
        return null
    }

    private fun resolvePackConfig(payloadJson: String): PackConfig =
        configFromPayload(payloadJson) ?: fetchRemotePackConfig() ?: FALLBACK_CONFIG

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (n > 0) digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    private fun downloadWholePack(payloadJson: String) {
        val config = resolvePackConfig(payloadJson)
        val partial = partialFile(config)
        partial.parentFile?.mkdirs()

        // 已下完但上次解包没成功：先校验，过了直接重试解包，不重复下载。
        if (partial.isFile && partial.length() == config.size) {
            emitProgress("verify", config.size, config.size, "bytes")
            if (sha256Of(partial) == config.sha256) {
                installDownloadedPack(partial, config)
                return
            }
            partial.delete()
        }
        if (partial.isFile && partial.length() > config.size) partial.delete()

        var existing = if (partial.isFile) partial.length() else 0L
        emitProgress("download", existing, config.size, "bytes")

        val conn = (URL(config.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 30000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", USER_AGENT)
            if (existing > 0L) setRequestProperty("Range", "bytes=$existing-")
        }
        try {
            val code = conn.responseCode
            val append = when {
                code == HttpURLConnection.HTTP_PARTIAL -> {
                    val range = conn.getHeaderField("Content-Range") ?: ""
                    val start = Regex("""bytes\s+(\d+)-""").find(range)
                        ?.groupValues?.get(1)?.toLongOrNull()
                    if (existing <= 0L || start != existing) {
                        throw IllegalStateException("服务器续传位置对不上")
                    }
                    true
                }
                code in 200..299 -> {
                    // 服务器没理 Range：从头下，覆盖半包。
                    existing = 0L
                    false
                }
                code == 416 && existing == config.size -> {
                    // 已下满但本地校验没过/还没校验：走下面统一校验。
                    false
                }
                else -> throw IllegalStateException("服务器返回 HTTP $code")
            }

            if (!(code == 416 && existing == config.size)) {
                var current = existing
                var lastProgressAt = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(partial, append).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            if (n == 0) continue
                            output.write(buf, 0, n)
                            current += n
                            if (current > config.size) {
                                throw IllegalStateException("下载大小超过资源包大小")
                            }
                            val now = System.currentTimeMillis()
                            if (now - lastProgressAt >= 400L) {
                                lastProgressAt = now
                                emitProgress("download", current, config.size, "bytes")
                            }
                        }
                        output.flush()
                    }
                }
                emitProgress("download", current, config.size, "bytes")
                if (current != config.size) {
                    throw IllegalStateException(
                        "下载未完成（已下 ${current}/${config.size} 字节），进度已保留"
                    )
                }
            }
        } catch (e: Exception) {
            // 大小超限说明文件不可信，删掉避免下次续传卡死；其余失败保留半包续传。
            if (partial.isFile && partial.length() > config.size) partial.delete()
            throw e
        } finally {
            conn.disconnect()
        }

        emitProgress("verify", config.size, config.size, "bytes")
        if (partial.length() != config.size || sha256Of(partial) != config.sha256) {
            partial.delete()
            throw IllegalStateException("资源包校验失败，已删除坏文件")
        }
        installDownloadedPack(partial, config)
    }

    private fun installDownloadedPack(partial: File, config: PackConfig) {
        val result = installFromZip(
            openStream = { FileInputStream(partial) },
            expectedConfig = config,
            emitUnpackProgress = true
        )
        partial.delete()
        emit(
            JSONObject()
                .put("type", "done")
                .put("count", result.count)
                .put("bytes", result.bytes)
                .put("missing", result.missing)
                .put("total", result.count + result.missing)
        )
    }

    // ---------- 导入资源包（SAF 选 zip） ----------

    /**
     * 校验 manifest 后暂存解包，全部成功才替换现有包；失败/取消不破坏
     * 已下载的包。防 zip 路径穿越：只接受 manifest.json 与
     * audio/<40位hex>.mp3，且解出路径必须落在暂存目录内。
     */
    fun importFromUri(uri: Uri) {
        if (!operating.compareAndSet(false, true)) { // v2.23：与下载/删除互斥
            emitError(
                when {
                    downloading.get() -> "语音包正在下载中，请下完再导入"
                    importing.get() -> "语音包正在导入中"
                    else -> "语音包正在删除，请稍后再导入"
                }
            )
            return
        }
        importing.set(true)
        Thread {
            try {
                val result = installFromZip(
                    openStream = { appContext.contentResolver.openInputStream(uri) },
                    expectedConfig = null,
                    emitUnpackProgress = false
                )
                emit(
                    JSONObject()
                        .put("type", "done")
                        .put("count", result.count)
                        .put("bytes", result.bytes)
                        .put("missing", result.missing)
                        .put("imported", true)
                )
            } catch (e: Exception) {
                emitError("语音包导入失败：${e.message ?: "未知错误"}")
            } finally {
                importing.set(false)
                operating.set(false)
            }
        }.apply { isDaemon = true }.start()
    }

    private fun installFromZip(
        openStream: () -> InputStream?,
        expectedConfig: PackConfig?,
        emitUnpackProgress: Boolean
    ): InstallResult {
        // 第一遍只找 manifest.json 并校验，不对就整包拒绝、不动现有文件。
        var manifestText: String? = null
        val first = openStream() ?: throw IllegalStateException("打不开资源包文件")
        ZipInputStream(first).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name == "manifest.json") {
                    manifestText = zip.readBytes().toString(Charsets.UTF_8)
                    break
                }
                entry = zip.nextEntry
            }
        }
        val manifest = try {
            manifestText?.let { JSONObject(it) }
        } catch (_: Exception) {
            null
        }
        if (manifest == null || manifest.optString("format") != FORMAT) {
            throw IllegalStateException("这不是专升本700词语音资源包（manifest 校验不过）")
        }
        val packVersion = manifest.optString("packVersion").ifEmpty { null }
        if (expectedConfig != null && packVersion != expectedConfig.version) {
            throw IllegalStateException("资源包版本对不上")
        }
        val entries = manifest.optJSONArray("entries")
            ?: throw IllegalStateException("资源包清单不完整")
        val referenced = LinkedHashMap<String, Long>()
        for (i in 0 until entries.length()) {
            val e = entries.optJSONObject(i)
                ?: throw IllegalStateException("资源包清单不完整")
            val file = e.optString("file").substringAfterLast('/')
            if (!Regex("""[0-9a-f]{40}\.mp3""").matches(file)) {
                throw IllegalStateException("资源包清单不完整")
            }
            val size = e.optLong("size", 0L)
            val old = referenced[file]
            if (old != null && old > 0L && size > 0L && old != size) {
                throw IllegalStateException("资源包清单不完整")
            }
            referenced[file] = maxOf(old ?: 0L, size)
        }
        if (referenced.isEmpty()) throw IllegalStateException("资源包里没有可用的音频文件")
        val countsTotal = manifest.optJSONObject("counts")?.optInt("total", -1) ?: -1
        // v2.23：手动导入与在线整包同口径校验（此前 counts/齐全/大小只查
        // 在线整包，手动导入一个残包也能替换掉已装好的完整包）
        if (countsTotal > 0 && countsTotal != entries.length()) {
            throw IllegalStateException("资源包清单条数对不上")
        }

        val staging = File(appContext.filesDir, "voice-pack-importing")
        staging.deleteRecursively()
        val stagingAudio = File(staging, "audio")
        if (!stagingAudio.mkdirs()) {
            throw IllegalStateException("无法创建导入目录")
        }
        val stagingCanonical = staging.canonicalPath
        val audioEntryName = Regex("""audio/[0-9a-f]{40}\.mp3""")
        val extracted = HashMap<String, Long>()
        var skipped = 0
        try {
            val second = openStream()
                ?: throw IllegalStateException("打不开资源包文件")
            ZipInputStream(second).use { zip ->
                var entry = zip.nextEntry
                var lastProgressAt = 0L
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && audioEntryName.matches(name)) {
                        val dest = File(staging, name)
                        // 路径穿越防线：解出路径必须在暂存目录内。
                        if (dest.canonicalPath.startsWith(stagingCanonical + File.separator)) {
                            val data = zip.readBytes()
                            if (isValidMp3(data) && writeAtomically(dest, data)) {
                                extracted[dest.name] = data.size.toLong()
                            } else {
                                skipped++
                            }
                        } else {
                            skipped++
                        }
                        if (emitUnpackProgress) {
                            val now = System.currentTimeMillis()
                            if (now - lastProgressAt >= 400L) {
                                lastProgressAt = now
                                emitProgress(
                                    "unpack",
                                    extracted.size.toLong(),
                                    referenced.size.toLong()
                                )
                            }
                        }
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (e: Exception) {
            staging.deleteRecursively()
            throw e
        }

        if (extracted.isEmpty()) {
            staging.deleteRecursively()
            throw IllegalStateException("资源包里没有可用的音频文件")
        }
        // v2.23：手动导入与在线整包同口径——必须与 manifest 逐条对齐
        // （文件齐全、大小对得上、MP3 头已在解包时逐个验过），缺一条/
        // 坏一条都整包拒绝、删暂存目录，现有包原样保留，不被残包冲掉。
        if (extracted.keys != referenced.keys) {
            staging.deleteRecursively()
            throw IllegalStateException("资源包文件不齐全，已保留原资源包")
        }
        for ((file, size) in referenced) {
            if (size > 0L && extracted[file] != size) {
                staging.deleteRecursively()
                throw IllegalStateException("资源包文件大小对不上，已保留原资源包")
            }
        }
        if (emitUnpackProgress) {
            emitProgress("unpack", extracted.size.toLong(), referenced.size.toLong())
        }

        // manifest 最后写入暂存目录，再整体替换现有包。
        if (!writeAtomically(
                File(staging, "manifest.json"),
                manifestText!!.toByteArray(Charsets.UTF_8)
            )
        ) {
            staging.deleteRecursively()
            throw IllegalStateException("资源包写入失败")
        }
        replacePackDir(staging)

        var represented = 0
        for (i in 0 until entries.length()) {
            val file = entries.optJSONObject(i)?.optString("file")
                ?.substringAfterLast('/') ?: continue
            if (file in extracted) represented++
        }
        // v2.23：严格校验后能走到这里的包必然齐全，missing 恒为 0；
        // 字段保留给页面文案兼容。skipped 只作解包过程计数。
        val missing = maxOf(entries.length() - represented, 0)
        return InstallResult(
            count = represented,
            bytes = extracted.values.sum(),
            missing = missing,
            packVersion = packVersion
        )
    }

    // 先把旧包挪到备份位，新包就位成功才删备份；失败尽量恢复旧包。
    private fun replacePackDir(staging: File) {
        val target = packDir()
        val backup = File(appContext.filesDir, "voice-pack-backup")
        backup.deleteRecursively()
        var backedUp = false
        if (target.exists()) {
            backedUp = target.renameTo(backup)
            if (!backedUp) {
                staging.deleteRecursively()
                throw IllegalStateException("无法替换现有资源包")
            }
        }
        try {
            if (!staging.renameTo(target)) {
                staging.copyRecursively(target, overwrite = true)
                staging.deleteRecursively()
            }
        } catch (e: Exception) {
            target.deleteRecursively()
            if (backedUp) backup.renameTo(target)
            staging.deleteRecursively()
            throw IllegalStateException("资源包写入失败：${e.message ?: "未知错误"}")
        }
        if (backedUp) backup.deleteRecursively()
    }

    // 先写临时文件再改名，半截文件不会被拦截误喂。
    private fun writeAtomically(dest: File, bytes: ByteArray): Boolean {
        val tmp = File(dest.parentFile, dest.name + ".tmp-" + Thread.currentThread().id)
        return try {
            dest.parentFile?.mkdirs()
            FileOutputStream(tmp).use { it.write(bytes) }
            if (dest.exists()) dest.delete()
            if (tmp.renameTo(dest)) true else {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
                dest.isFile
            }
        } catch (_: Exception) {
            try {
                tmp.delete()
            } catch (_: Exception) {
            }
            false
        }
    }

    /** SAF 里用户取消选择时回调页面，别让页面一直等。 */
    fun importCancelled() {
        emitError("已取消导入")
    }

    // ---------- 删除 ----------

    fun deletePack() {
        if (!operating.compareAndSet(false, true)) { // v2.23：删除也占操作锁，与下载/导入互斥
            emitError("语音包正在下载/导入中，先等它结束再删除")
            return
        }
        Thread {
            try {
                packDir().deleteRecursively()
                File(appContext.filesDir, "voice-pack-importing").deleteRecursively()
                File(appContext.filesDir, "voice-pack-backup").deleteRecursively()
                appContext.filesDir.listFiles()
                    ?.filter {
                        it.isFile && it.name.startsWith("voice-pack-") &&
                            it.name.endsWith(".zip.part")
                    }
                    ?.forEach { it.delete() }
                emit(
                    JSONObject()
                        .put("type", "done")
                        .put("count", 0)
                        .put("bytes", 0)
                        .put("missing", 0)
                        .put("deleted", true)
                )
            } catch (e: Exception) {
                emitError("删除语音包失败：${e.message ?: "未知错误"}")
            } finally {
                operating.set(false)
            }
        }.apply { isDaemon = true }.start()
    }

    // ---------- 播放拦截 ----------

    /**
     * shouldInterceptRequest 调用（后台线程）：拦截在线发音请求，命中本地
     * 文件喂 audio/mpeg，未命中返回 null 放行网络。Uri.getQueryParameter
     * 已做 URL 解码，文本逐字匹配 sha1 文件名。
     */
    fun intercept(uri: Uri?): WebResourceResponse? {
        // 拦截里任何异常都放行网络，绝不拖崩 WebView 播放链。
        return try {
            interceptInternal(uri)
        } catch (_: Exception) {
            null
        }
    }

    private fun interceptInternal(uri: Uri?): WebResourceResponse? {
        if (uri == null) return null
        val host = uri.host ?: return null
        val path = uri.path ?: return null
        val candidates: List<File> = when {
            host == "dict.youdao.com" && path.contains("dictvoice") -> {
                val text = uri.getQueryParameter("audio") ?: return null
                if (text.isEmpty()) return null
                val accent = if (uri.getQueryParameter("type") == "1") "UK" else "US"
                listOf(File(audioDir(), fileNameFor(accent, text)))
            }
            host == "fanyi.baidu.com" && path.contains("gettts") -> {
                val text = uri.getQueryParameter("text") ?: return null
                if (text.isEmpty()) return null
                listOf(
                    File(audioDir(), fileNameFor("US", text)),
                    File(audioDir(), fileNameFor("UK", text))
                )
            }
            else -> return null
        }
        for (file in candidates) {
            if (isValidMp3File(file)) {
                return try {
                    WebResourceResponse(
                        "audio/mpeg",
                        null,
                        200,
                        "OK",
                        mapOf(
                            "Content-Length" to file.length().toString(),
                            "Access-Control-Allow-Origin" to "*"
                        ),
                        FileInputStream(file)
                    )
                } catch (_: Exception) {
                    null
                }
            }
        }
        return null
    }
}
