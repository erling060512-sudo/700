package com.taiying.zsb700

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipInputStream

/**
 * 专升本700词 · 语音资源包（v2.00 壳端）。
 *
 * 格式规格见仓库外 work/voice-pack/FORMAT.md（手机/网页/空间通用）：
 *  - 存储：filesDir/voice-pack/audio/<sha1>.mp3 + manifest.json，
 *    sha1 = SHA-1 hex of UTF-8 bytes of "<accent>\n<text>"，accent ∈ {US, UK}。
 *  - 音源顺序（与打包一致）：有道对应口音（dictvoice type=2 美音 / type=1 英音）
 *    → 失败/无音频用百度（gettts 无口音区分，同一份音频供双口音，source 标 baidu）。
 *    百度补齐时把同一份字节写进双口音各自的 sha1 文件（两份物理拷贝），
 *    这样播放拦截按 sha1 直接命中、不必查 manifest 映射。
 *  - 验文件：大小 > 0 且 MP3 头合法（ID3 或帧同步 0xFFEx）。
 *
 * 页面经 ZSB700App 桥调用（见 MainActivity.AppBridge），进度/完成/失败经
 * window.__voicePackEvent(<json>) 回调；播放时 shouldInterceptRequest 拦截
 * 有道/百度音频请求，命中本地文件直接喂 WebResourceResponse，未命中放行网络，
 * 页面发音逻辑不动。
 *
 * 线程/生命周期口径：下载在进程级共享的后台线程池里跑（并发 ≤4 个文本），
 * Activity 切后台/销毁不中断、不崩——事件回调在 Activity 销毁后自动丢弃，
 * 文件照常落盘；进程被杀则靠“已有且校验通过跳过”断点续传。
 */
class VoicePackManager(context: Context) {

    // 只持有 applicationContext，不持有 Activity，避免后台下载拖住已销毁的页面。
    private val appContext: Context = context.applicationContext

    /** 事件出口：MainActivity 设置，销毁时清空；回调可能来自后台线程。 */
    @Volatile
    var eventSink: ((JSONObject) -> Unit)? = null

    companion object {
        private const val PACK_VERSION = "1.0"
        private const val FORMAT = "zsb700-voice-pack"
        private const val FORMAT_VERSION = 1
        private const val MAX_CONCURRENCY = 4
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0 Mobile Safari/537.36"

        // 进程级共享：Activity 重建后新 Manager 也能看到“正在下载”，防重复启动。
        private val downloading = AtomicBoolean(false)
        private val importing = AtomicBoolean(false)

        /** sha1 文件名：SHA-1 hex of UTF-8 "<accent>\n<text>"，与打包端逐字一致。 */
        fun fileNameFor(accent: String, text: String): String {
            val digest = MessageDigest.getInstance("SHA-1")
                .digest("$accent\n$text".toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) } + ".mp3"
        }

        /** 与页面 encodeURIComponent 对齐的编码（空格 %20，不是 URLEncoder 的 +）。 */
        fun encodeURIComponent(s: String): String {
            val sb = StringBuilder()
            for (b in s.toByteArray(Charsets.UTF_8)) {
                val c = b.toInt() and 0xFF
                val ch = c.toChar()
                if ((ch in 'A'..'Z') || (ch in 'a'..'z') || (ch in '0'..'9') ||
                    ch == '-' || ch == '_' || ch == '.' || ch == '!' || ch == '~' ||
                    ch == '*' || ch == '\'' || ch == '(' || ch == ')'
                ) {
                    sb.append(ch)
                } else {
                    sb.append('%').append("%02X".format(c))
                }
            }
            return sb.toString()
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

    // ---------- 状态 ----------

    /** {installed, count, bytes, packVersion, downloading}，桥上以 JSON 字符串返回。 */
    fun statusJson(): String {
        var count = 0
        var bytes = 0L
        try {
            audioDir().listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".mp3") && f.length() > 0L) {
                    count++
                    bytes += f.length()
                }
            }
        } catch (_: Exception) {
        }
        return JSONObject()
            .put("installed", count > 0)
            .put("count", count)
            .put("bytes", bytes)
            .put("packVersion", readPackVersion() ?: JSONObject.NULL)
            .put("downloading", downloading.get())
            .toString()
    }

    // manifest 可能有 4284 条，不必整份解析；packVersion 在文件头几 KB 内。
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

    // 旧 manifest 里 file -> source，断点续传跳过已有文件时沿用原标注。
    private fun readExistingSources(): Map<String, String> {
        return try {
            val f = manifestFile()
            if (!f.isFile) return emptyMap()
            val entries = JSONObject(f.readText(Charsets.UTF_8)).optJSONArray("entries")
                ?: return emptyMap()
            val map = HashMap<String, String>()
            for (i in 0 until entries.length()) {
                val e = entries.optJSONObject(i) ?: continue
                val file = e.optString("file")
                val source = e.optString("source")
                if (file.isNotEmpty() && source.isNotEmpty()) {
                    map[file.substringAfterLast('/')] = source
                }
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    // ---------- 在线下载 ----------

    /**
     * inventoryJson 为文本数组 JSON（页面 collectVoicePackInventory() 产出），
     * 壳展开双口音逐个下载。已有且校验通过跳过（断点续传）；单个失败记 missing
     * 不中断整批；进度/完成/失败经 __voicePackEvent 回调。
     */
    fun startDownload(inventoryJson: String) {
        if (importing.get()) {
            emitError("语音包正在导入，请稍后再下载")
            return
        }
        if (!downloading.compareAndSet(false, true)) {
            emitError("语音包正在下载中")
            return
        }
        Thread {
            try {
                downloadAll(inventoryJson)
            } catch (e: Exception) {
                emitError("语音包下载失败：${e.message ?: "未知错误"}")
            } finally {
                downloading.set(false)
            }
        }.apply { isDaemon = true }.start()
    }

    private class EntryResult(
        val text: String,
        val accent: String,
        val fileName: String,
        val source: String?, // null = missing
        val size: Long
    )

    private fun downloadAll(inventoryJson: String) {
        val texts = LinkedHashSet<String>()
        try {
            val arr = JSONArray(inventoryJson)
            for (i in 0 until arr.length()) {
                val t = arr.optString(i)
                // 清单文本与页面 speakText 请求逐字一致，不做 trim/改写，只丢空串。
                if (t.isNotEmpty()) texts.add(t)
            }
        } catch (_: Exception) {
            emitError("语音清单格式不对，无法下载")
            return
        }
        if (texts.isEmpty()) {
            emitError("语音清单为空，无法下载")
            return
        }
        val audio = audioDir()
        if (!audio.isDirectory && !audio.mkdirs()) {
            emitError("无法创建语音包目录")
            return
        }
        val existingSources = readExistingSources()
        val total = texts.size * 2
        val done = AtomicInteger(0)
        val localBytes = AtomicLong(0)
        val results = java.util.Collections.synchronizedList(mutableListOf<EntryResult>())
        val lastProgressAt = AtomicLong(0)

        fun reportProgress(force: Boolean = false) {
            val now = System.currentTimeMillis()
            val prev = lastProgressAt.get()
            if (!force && now - prev < 400L) return
            if (!lastProgressAt.compareAndSet(prev, now) && !force) return
            emit(
                JSONObject()
                    .put("type", "progress")
                    .put("done", done.get())
                    .put("total", total)
                    .put("bytes", localBytes.get())
            )
        }

        reportProgress(force = true)
        val pool = Executors.newFixedThreadPool(MAX_CONCURRENCY)
        try {
            val futures = texts.map { text ->
                pool.submit<Unit> {
                    // 以文本为单位：双口音在同一任务里顺序下，百度兜底最多取一次。
                    var baiduBytes: ByteArray? = null
                    var baiduTried = false
                    for (accent in listOf("US", "UK")) {
                        val fileName = fileNameFor(accent, text)
                        val dest = File(audio, fileName)
                        if (isValidMp3File(dest)) {
                            // 断点续传：已有且校验通过直接跳过，source 沿用旧 manifest。
                            results.add(
                                EntryResult(
                                    text, accent, fileName,
                                    existingSources[fileName] ?: "local", dest.length()
                                )
                            )
                            localBytes.addAndGet(dest.length())
                        } else {
                            var bytes = fetchAudio(youdaoUrl(text, accent))
                            var source = "youdao"
                            if (bytes == null) {
                                if (!baiduTried) {
                                    baiduTried = true
                                    baiduBytes = fetchAudio(baiduUrl(text))
                                }
                                bytes = baiduBytes
                                source = "baidu"
                            }
                            if (bytes != null && writeAtomically(dest, bytes)) {
                                results.add(
                                    EntryResult(text, accent, fileName, source, bytes.size.toLong())
                                )
                                localBytes.addAndGet(bytes.size.toLong())
                            } else {
                                // 网络失败/无音频逐个记 missing，不中断整批、不放坏文件。
                                if (dest.exists() && !isValidMp3File(dest)) dest.delete()
                                results.add(EntryResult(text, accent, fileName, null, 0L))
                            }
                        }
                        done.incrementAndGet()
                        reportProgress()
                    }
                }
            }
            futures.forEach { it.get() }
        } finally {
            pool.shutdown()
        }

        // manifest 与包内同格式；条目按清单顺序（每条 US 后 UK）稳定输出。
        val order = HashMap<String, Int>()
        texts.forEachIndexed { idx, t -> order[t] = idx }
        val sorted = results.sortedWith(
            compareBy<EntryResult> { order[it.text] ?: Int.MAX_VALUE }
                .thenBy { if (it.accent == "US") 0 else 1 }
        )
        var youdaoCount = 0
        var baiduCount = 0
        var missingCount = 0
        var totalBytes = 0L
        val entriesJson = JSONArray()
        val missingJson = JSONArray()
        for (r in sorted) {
            if (r.source == null) {
                missingCount++
                missingJson.put(JSONObject().put("text", r.text).put("accent", r.accent))
            } else {
                when (r.source) {
                    "youdao" -> youdaoCount++
                    "baidu" -> baiduCount++
                }
                totalBytes += r.size
                entriesJson.put(
                    JSONObject()
                        .put("text", r.text)
                        .put("accent", r.accent)
                        .put("file", "audio/${r.fileName}")
                        .put("source", r.source)
                        .put("size", r.size)
                )
            }
        }
        val manifest = JSONObject()
            .put("format", FORMAT)
            .put("formatVersion", FORMAT_VERSION)
            .put("packVersion", PACK_VERSION)
            .put(
                "createdAt",
                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            )
            .put("appVersion", BuildConfig.VERSION_NAME)
            .put(
                "counts", JSONObject()
                    .put("total", total)
                    .put("youdao", youdaoCount)
                    .put("baidu", baiduCount)
                    .put("missing", missingCount)
            )
            .put("entries", entriesJson)
            .put("missing", missingJson)
        writeAtomically(manifestFile(), manifest.toString().toByteArray(Charsets.UTF_8))

        emit(
            JSONObject()
                .put("type", "done")
                .put("count", entriesJson.length())
                .put("bytes", totalBytes)
                .put("missing", missingCount)
                .put("total", total)
        )
    }

    private fun youdaoUrl(text: String, accent: String): String {
        val type = if (accent == "UK") 1 else 2
        return "https://dict.youdao.com/dictvoice?audio=${encodeURIComponent(text)}&type=$type"
    }

    private fun baiduUrl(text: String): String =
        "https://fanyi.baidu.com/gettts?lan=en&text=${encodeURIComponent(text)}&spd=3&source=web"

    // 单个音频：最多 2 次尝试（首次 + 1 次重试），校验 MP3 头后才算成功。
    private fun fetchAudio(urlStr: String): ByteArray? {
        repeat(2) { attempt ->
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 20000
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val bytes = conn.inputStream.use { it.readBytes() }
                        if (isValidMp3(bytes)) return bytes
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                // 落到重试/兜底，不抛给整批。
            }
            if (attempt == 0) {
                try {
                    Thread.sleep(600)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return null
                }
            }
        }
        return null
    }

    // 先写临时文件再改名，半截文件不会被拦截误喂、也不会被续传误判为已有。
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

    // ---------- 导入资源包（SAF 选 zip） ----------

    /**
     * 校验 manifest.json 的 format 后解包到私有目录。先解到暂存目录，
     * 全部成功才替换现有 voice-pack，失败/取消不破坏已下载的包。
     * 防 zip 路径穿越：只接受 manifest.json 与 audio/<40位hex>.mp3，
     * 且解出路径必须落在暂存目录内。
     */
    fun importFromUri(uri: Uri) {
        if (downloading.get()) {
            emitError("语音包正在下载中，请下完再导入")
            return
        }
        if (!importing.compareAndSet(false, true)) {
            emitError("语音包正在导入中")
            return
        }
        Thread {
            try {
                doImport(uri)
            } catch (e: Exception) {
                emitError("语音包导入失败：${e.message ?: "未知错误"}")
            } finally {
                importing.set(false)
            }
        }.apply { isDaemon = true }.start()
    }

    private fun doImport(uri: Uri) {
        val resolver = appContext.contentResolver
        // 第一遍只找 manifest.json 并校验 format，不对就整包拒绝、不动现有文件。
        var manifestText: String? = null
        val first = resolver.openInputStream(uri)
            ?: run {
                emitError("打不开所选文件")
                return
            }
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
            emitError("这不是专升本700词语音资源包（manifest 校验不过）")
            return
        }

        val staging = File(appContext.filesDir, "voice-pack-importing")
        staging.deleteRecursively()
        val stagingAudio = File(staging, "audio")
        if (!stagingAudio.mkdirs()) {
            emitError("无法创建导入目录")
            return
        }
        val stagingCanonical = staging.canonicalPath
        val audioEntryName = Regex("""audio/[0-9a-f]{40}\.mp3""")
        var count = 0
        var bytes = 0L
        var skipped = 0
        try {
            val second = resolver.openInputStream(uri)
                ?: run {
                    emitError("打不开所选文件")
                    staging.deleteRecursively()
                    return
                }
            ZipInputStream(second).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && audioEntryName.matches(name)) {
                        val dest = File(staging, name)
                        // 路径穿越防线：解出路径必须在暂存目录内。
                        if (dest.canonicalPath.startsWith(stagingCanonical + File.separator)) {
                            val data = zip.readBytes()
                            if (isValidMp3(data) && writeAtomically(dest, data)) {
                                count++
                                bytes += data.size.toLong()
                            } else {
                                skipped++
                            }
                        } else {
                            skipped++
                        }
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (e: Exception) {
            staging.deleteRecursively()
            emitError("语音包导入失败：${e.message ?: "解包出错"}")
            return
        }
        if (count == 0) {
            staging.deleteRecursively()
            emitError("资源包里没有可用的音频文件")
            return
        }
        // manifest 最后写入暂存目录，再整体替换现有包。
        writeAtomically(
            File(staging, "manifest.json"),
            manifestText!!.toByteArray(Charsets.UTF_8)
        )
        val target = packDir()
        target.deleteRecursively()
        if (!staging.renameTo(target)) {
            // 改名失败兜底：逐文件拷贝过去。
            try {
                staging.copyRecursively(target, overwrite = true)
                staging.deleteRecursively()
            } catch (e: Exception) {
                emitError("语音包导入失败：${e.message ?: "写入出错"}")
                return
            }
        }
        emit(
            JSONObject()
                .put("type", "done")
                .put("count", count)
                .put("bytes", bytes)
                .put("missing", skipped)
                .put("imported", true)
        )
    }

    /** SAF 里用户取消选择时回调页面，别让页面一直等。 */
    fun importCancelled() {
        emitError("已取消导入")
    }

    // ---------- 删除 ----------

    fun deletePack() {
        if (downloading.get() || importing.get()) {
            emitError("语音包正在下载/导入中，先等它结束再删除")
            return
        }
        Thread {
            try {
                packDir().deleteRecursively()
                File(appContext.filesDir, "voice-pack-importing").deleteRecursively()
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
            }
        }.apply { isDaemon = true }.start()
    }

    // ---------- 播放拦截 ----------

    /**
     * shouldInterceptRequest 调用（后台线程）：拦截有道 dictvoice
     * （audio 参数=文本，type 2=US/1=UK）与百度 gettts（text 参数，
     * 先 US 后 UK 找文件）。命中本地文件喂 audio/mpeg，未命中返回 null 放行网络。
     * Uri.getQueryParameter 已做 URL 解码，与页面 encodeURIComponent 对应，
     * 文本逐字匹配 sha1 文件名。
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
