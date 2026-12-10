package com.taiying.zsb700

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 专升本700词 · 安卓壳（v1.61）。
 *
 * 全屏沉浸：没有原生顶栏，WebView 从屏幕最顶铺到最底（edge-to-edge，
 * 状态栏/导航栏透明，不留黑边）；启动页盖在上面（日历图标 + 应用名 + 加载转圈），
 * 首屏画出来就淡入，不白屏。启动页底色跟随系统深色/浅色，跟网页底色对得上。
 * v1.61 教训：CSS 里的 px 是 dp（密度无关），物理像素不能直接当 CSS px 用——
 * v1.60 就是这么把顶栏顶出一条 420 物理像素的白带、把“展开菜单”按钮顶到屏幕
 * 中间的；状态栏/导航栏高度先除以 density 再注入。顶栏的内边距也不能加在
 * #main-header 自己身上（它自己的底色是白色，内边距那块会露白），要加在里面
 * 那个蓝色渐变的第一层 div 上，蓝底从屏幕最顶一直铺下来。
 *
 * 检查更新 / 更新日志 / 关于：不在原生栏里，运行时注入到网页自己的顶栏里
 * （跟“备份/导入”按钮一个样式），网页顶栏收起来它们就跟着收起来；
 * 注入不上时右下角会出现一个“菜单”按钮当兜底，功能不丢。
 *
 *
 * 离线优先：内置 assets/index.html（v1.58 网页），离线打开直接用。
 * 样式不依赖在线 Tailwind CDN：WebView 拦截 cdn.tailwindcss.com 的请求，
 * 用 assets/tailwind.js（同一份 Play CDN 脚本）本地返回，index.html 本身一字未改。
 * 发音离线时走页面已有的本地语音兜底，在线时走有道真人声（页面自己的发音链）。
 *
 * 应用内更新（全部走静态文件直链，不走 GitHub API，不怕限流）：
 *  - 查新版：GET version.json（Pages → raw → jsDelivr 三选一）。
 *  - 网页内容更新：拉 raw index.html，校验通过后存到 App 内部存储，下次打开就是新版，不用重装 APK。
 *  - APK 包体更新：Releases 直链 https://github.com/erling060512-sudo/700/releases/latest/download/ZSB700.apk，
 *    应用内下载后调起系统安装（Android 8+ 走“允许安装未知应用”授权）。
 *  - 更新日志：拉 raw CHANGELOG.md，离线时显示内置的 assets/CHANGELOG.md。
 *
 * 学习进度存在 WebView 的 localStorage 里，key 与浏览器版相同（zsb700_progress_schema_v3），
 * 网页更新前后用“更新前备份、更新后补写”的办法保住进度；卸载或清除 App 数据会丢进度，先用页面内备份导出。
 */
class MainActivity : AppCompatActivity() {

    companion object {
        // 查新版：静态文件直链，不走 GitHub API（会限流 403）。
        private val VERSION_JSON_URLS = listOf(
            "https://erling060512-sudo.github.io/700/version.json",
            "https://raw.githubusercontent.com/erling060512-sudo/700/main/version.json",
            "https://cdn.jsdelivr.net/gh/erling060512-sudo/700@main/version.json"
        )
        private const val CHANGELOG_URL =
            "https://raw.githubusercontent.com/erling060512-sudo/700/main/CHANGELOG.md"
        private const val KEY_PROGRESS = "zsb700_progress_schema_v3"
        private const val KEY_THEME = "zsb700_theme"
        private const val PREFS = "zsb700_app"
        private const val PREF_WEB_VERSION = "web_version"
        private const val REQ_INSTALL_UNKNOWN_SOURCES = 1001
    }

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingInstallFile: File? = null
    private var pendingRestore = false
    private var backupProgress: String? = null
    private var backupTheme: String? = null
    private var cancelDownload = false
    private var splashHidden = false
    private var headerInjectAttempts = 0

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val cb = filePathCallback
            filePathCallback = null
            if (result.resultCode == Activity.RESULT_OK) {
                val uri = result.data?.data
                cb?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
            } else {
                cb?.onReceiveValue(null)
            }
        }

    private val installPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                packageManager.canRequestPackageInstalls()
            ) {
                pendingInstallFile?.let { installApk(it) }
            } else {
                toast("未允许安装未知应用，本次不安装")
            }
            pendingInstallFile = null
        }

    // 页面里备份导出用 Blob + a[download]，WebView 的 DownloadManager 接不住 blob:，
    // 所以在页面里留一个钩子：createObjectURL 时把 Blob 对象存下来，点下载时直接读它、
    // 经 ZSB700Bridge 交给原生保存。index.html 本身一字未改，只是运行时注入这段桥接。
    private val bridgeJs = """
        (function(){
          if (window.__zsb700BridgeInstalled) return;
          window.__zsb700BridgeInstalled = true;
          try {
            var origCreate = URL.createObjectURL.bind(URL);
            URL.createObjectURL = function(blob){
              try { window.__zsb700LastBlob = blob; } catch(e){}
              return origCreate(blob);
            };
            var origClick = HTMLAnchorElement.prototype.click;
            HTMLAnchorElement.prototype.click = function(){
              var a = this;
              try {
                var href = a.getAttribute('href') || '';
                var dl = a.getAttribute('download');
                if (dl && href.indexOf('blob:') === 0 && window.__zsb700LastBlob) {
                  var blob = window.__zsb700LastBlob;
                  var fr = new FileReader();
                  fr.onload = function(){ try { ZSB700Bridge.saveFile(fr.result, dl); } catch(e){} };
                  fr.onerror = function(){ origClick.call(a); };
                  fr.readAsDataURL(blob);
                  return;
                }
              } catch(e){}
              return origClick.call(a);
            };
          } catch(e){}
        })();
    """.trimIndent()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // v1.60 全屏沉浸：WebView 从屏幕最顶铺到最底，状态栏/导航栏透明、不留黑边；
        // 网页顶部的蓝色渐变会透到状态栏下面，状态栏图标用白色才看得清。
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            // 导航栏下面是网页底色：浅色底用深色手势条、深色底用浅色手势条
            isAppearanceLightNavigationBars = !isNightMode()
        }
        setContentView(R.layout.activity_main)
        webView = findViewById(R.id.webview)
        // v1.61：启动页淡出到首屏画出来之间，有一瞬露出的是 WebView 自身的底色，
        // 默认是白色；先把它设成跟网页底色一样的颜色，过渡不闪白。
        webView.setBackgroundColor(
            resources.getColor(R.color.page_background, theme)
        )

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            // 内置页与更新后的页都是 file://，要允许它们拉在线的发音与样式
            allowFileAccessFromFileURLs = true
            allowUniversalAccessFromFileURLs = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            // 顺序连读要自动出声，不能等用户手势
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        webView.addJavascriptInterface(BackupBridge(), "ZSB700Bridge")
        // v1.60：注入到网页顶栏的那三个按钮（检查更新 / 更新日志 / 关于）走这个桥接调原生逻辑
        webView.addJavascriptInterface(AppBridge(), "ZSB700App")
        webView.webViewClient = object : WebViewClient() {
            // 离线样式：Tailwind Play CDN 脚本走内置的同一份，页面本身不用改
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null
                if (url.startsWith("https://cdn.tailwindcss.com")) {
                    return try {
                        WebResourceResponse(
                            "application/javascript",
                            "UTF-8",
                            assets.open("tailwind.js")
                        )
                    } catch (e: Exception) {
                        null
                    }
                }
                return null
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                super.onPageCommitVisible(view, url)
                // v1.61：启动页不等 onPageFinished——页面 813 张卡全量渲染 + 发音预加载
                // 会拖住 load 事件好几秒（发音预加载的音频是 load 事件要等的子资源，
                // 在国内慢网下尤其久），启动页就一直盖着，人只能干等。首屏画出来
                // 就淡入、把顶栏按钮也装上，预加载在后面继续跑，不挡人看页面。
                // onPageFinished 还是会再跑一次当兜底（注入本身是幂等的）。
                if (url != null && url.startsWith("file://")) {
                    view?.evaluateJavascript(bridgeJs, null)
                    headerInjectAttempts = 0
                    injectAppUi()
                    hideSplash()
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (url != null && url.startsWith("file://")) {
                    view?.evaluateJavascript(bridgeJs, null)
                    injectAppUi()
                    hideSplash()
                    if (pendingRestore) {
                        pendingRestore = false
                        restoreProgressIfMissing()
                    }
                }
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            // 备份导入：页面里的 <input type=file> 选文件
            override fun onShowFileChooser(
                view: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                fileChooserLauncher.launch(Intent.createChooser(intent, "选择备份文件"))
                return true
            }
        }
        // 普通 http(s) 下载（如页面里以后有外链文件）走系统下载器
        webView.setDownloadListener { url, _, contentDisposition, mimetype, _ ->
            try {
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
                val req = android.app.DownloadManager.Request(Uri.parse(url))
                    .setTitle(fileName)
                    .setNotificationVisibility(
                        android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    )
                    .setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS,
                        "ZSB700/$fileName"
                    )
                (getSystemService(DOWNLOAD_SERVICE) as android.app.DownloadManager).enqueue(req)
                toast("开始下载：$fileName")
            } catch (e: Exception) {
                toast("下载失败：${e.message}")
            }
        }

        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        loadWeb()
        // 兜底：万一首屏回调一直不来，3 秒后也把启动页收掉，别把用户关在启动页外面。
        // v1.61 从 5 秒改成 3 秒：正常情况首屏回调早就收了启动页，这里只是防卡死。
        webView.postDelayed({ hideSplash() }, 3000)
    }

    // ---------- 网页加载 ----------

    private fun bundledWebVersion(): String {
        return try {
            assets.open("version.txt").bufferedReader().use { it.readText().trim() }
        } catch (e: Exception) {
            "1.58"
        }
    }

    private fun currentWebVersion(): String {
        return getSharedPreferences(PREFS, MODE_PRIVATE)
            .getString(PREF_WEB_VERSION, null) ?: bundledWebVersion()
    }

    private fun updatedWebFile(): File = File(File(filesDir, "zsb700"), "index.html")

    private fun loadWeb() {
        val updated = updatedWebFile()
        if (updated.exists()) {
            webView.loadUrl("file://" + updated.absolutePath)
        } else {
            webView.loadUrl("file:///android_asset/index.html")
        }
    }

    // ---------- v1.60：启动页 / 全屏 / 融入网页顶栏 ----------

    private fun isNightMode(): Boolean {
        return (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    private fun navigationBarHeight(): Int {
        val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    // v1.61：上面两个量出来的是物理像素，CSS 里的 px 却是 dp（密度无关）——
    // 物理像素直接当 CSS px 用，在这台 vivo（约 2.75 倍密度）上会被放大近 3 倍。
    // v1.60 的白条就是这么来的：状态栏约 150 物理像素被当成 150 CSS px 注入，
    // 渲染出来约 420 物理像素。先除以 density 再注入，下面兜底菜单的原生边距
    // 用的才是物理像素，那边不改。
    private fun statusBarHeightDp(): Int {
        return (statusBarHeight() / resources.displayMetrics.density).toInt()
    }

    private fun navigationBarHeightDp(): Int {
        return (navigationBarHeight() / resources.displayMetrics.density).toInt()
    }

    // 启动页：网页加载完淡出；5 秒兜底在 onCreate 里，回调不来也不会卡住。
    private fun hideSplash() {
        if (splashHidden) return
        splashHidden = true
        val splash = findViewById<View>(R.id.splash_view)
        splash.animate().alpha(0f).setDuration(300).withEndAction {
            splash.visibility = View.GONE
        }.start()
    }

    // 注入网页顶栏的 JS：①把状态栏/导航栏高度告诉页面，顶栏、悬浮按钮和底部内容
    // 按这个留内边距（不留黑边，内容只是不被系统栏盖住）；②在“备份/导入”按钮旁边
    // 加三个同款按钮（检查更新 / 更新日志 / 关于），它们长在 #main-header 的 DOM 里，
    // 顶栏收起来就跟着收起来。返回 true 表示三个按钮已装好。
    // v1.61 两处修正：①高度用 dp（上面两个 *Dp()），不用物理像素；②内边距不加在
    // #main-header 自己身上——它自己的底色是白色（bg-white），内边距那块会露白，
    // 就是录屏里那条白带；改加到它里面第一层 div（蓝色渐变那层）上，蓝底从屏幕
    // 最顶一直铺下来，内容刚好落在状态栏下面。悬浮按钮和底部内边距也一起改成 dp，
    // 不然“展开菜单”按钮会被顶到屏幕中间、悬浮条浮得老高。
    private val appUiJs: String
        get() = """
            (function(){
              try {
                var navDp = ${navigationBarHeightDp()};
                var root = document.documentElement;
                root.style.setProperty('--zsb700-statusbar', '${statusBarHeightDp()}px');
                root.style.setProperty('--zsb700-navbar', navDp + 'px');
                var st = document.getElementById('zsb700-app-style');
                if (!st) {
                  st = document.createElement('style');
                  st.id = 'zsb700-app-style';
                  st.textContent = '#main-header>div:first-child{padding-top:var(--zsb700-statusbar,0px)}'
                    + '#expand-header-fab{top:calc(0.75rem + var(--zsb700-statusbar,0px)) !important}'
                    + '#toast-box{top:calc(1rem + var(--zsb700-statusbar,0px))}'
                    + 'main{padding-bottom:calc(1.75rem + var(--zsb700-navbar,0px)) !important}';
                  document.head.appendChild(st);
                }
                ['quiz-next-bottom-bar','bank-confirm-pill','batch-floating-bar'].forEach(function(id){
                  var el = document.getElementById(id);
                  if (el) el.style.bottom = 'calc(1rem + ' + navDp + 'px)';
                });
                if (window.__zsb700HeaderInstalled) return true;
                var anchor = document.querySelector('button[onclick="openBackupModal()"]');
                var header = document.getElementById('main-header');
                if (!anchor || !header || !anchor.parentElement) return false;
                var row = anchor.parentElement;
                function mkBtn(label, action){
                  var b = document.createElement('button');
                  b.type = 'button';
                  b.className = anchor.className;
                  var s = document.createElement('span');
                  s.textContent = label;
                  b.appendChild(s);
                  b.addEventListener('click', function(){
                    try { window.ZSB700App[action](); } catch(e){}
                  });
                  return b;
                }
                row.appendChild(mkBtn('🔄 检查更新', 'checkUpdate'));
                row.appendChild(mkBtn('📋 更新日志', 'showChangelog'));
                row.appendChild(mkBtn('ℹ️ 关于', 'showAbout'));
                window.__zsb700HeaderInstalled = true;
                return true;
              } catch(e){ return false; }
            })();
        """.trimIndent()

    // 顶栏刚出来时可能还没渲染好，失败就隔一会儿再试，最多 3 次；
    // 3 次都装不上就亮出右下角“菜单”按钮当兜底，功能不丢。
    private fun injectAppUi() {
        headerInjectAttempts++
        webView.evaluateJavascript(appUiJs) { result ->
            if (result == "true") {
                findViewById<View>(R.id.btn_app_menu).visibility = View.GONE
            } else if (headerInjectAttempts < 3) {
                webView.postDelayed(
                    { injectAppUi() },
                    if (headerInjectAttempts == 1) 800L else 2000L
                )
            } else {
                showFallbackMenuButton()
            }
        }
    }

    private fun showFallbackMenuButton() {
        val btn = findViewById<Button>(R.id.btn_app_menu)
        val params = btn.layoutParams as ViewGroup.MarginLayoutParams
        params.bottomMargin =
            (24 * resources.displayMetrics.density).toInt() + navigationBarHeight()
        btn.layoutParams = params
        btn.visibility = View.VISIBLE
        btn.setOnClickListener { v ->
            PopupMenu(this, v).apply {
                menu.add(getString(R.string.check_update)).setOnMenuItemClickListener {
                    checkForUpdates(); true
                }
                menu.add(getString(R.string.changelog)).setOnMenuItemClickListener {
                    showChangelog(); true
                }
                menu.add(getString(R.string.about)).setOnMenuItemClickListener {
                    showAboutDialog(); true
                }
                show()
            }
        }
    }

    // 注入到网页顶栏的三个按钮调原生逻辑（JS 桥接跑在后台线程，先切回主线程）。
    inner class AppBridge {
        @JavascriptInterface
        fun checkUpdate() {
            runOnUiThread { checkForUpdates() }
        }

        @JavascriptInterface
        fun showChangelog() {
            runOnUiThread { this@MainActivity.showChangelog() }
        }

        @JavascriptInterface
        fun showAbout() {
            runOnUiThread { showAboutDialog() }
        }
    }

    private fun showAboutDialog() {
        val msg = "专升本700词 · 网课配套背单词系统\n" +
            "网页 v${currentWebVersion()} · APK v${BuildConfig.VERSION_NAME}\n\n" +
            "700 词 · 26 天通关，面向零基础考生。\n" +
            "作者：TaiYing\n" +
            "项目：github.com/erling060512-sudo/700\n" +
            "学习进度存在本机，卸载或清除数据前请先用页面内备份导出。"
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.about))
            .setMessage(msg)
            .setPositiveButton("好的", null)
            .let { showDialogSafely(it) }
    }


    // ---------- 备份桥接：页面导出 JSON 时原生保存 ----------

    inner class BackupBridge {
        @JavascriptInterface
        fun saveFile(dataUrl: String, fileName: String) {
            val comma = dataUrl.indexOf(',')
            if (comma < 0) {
                runOnUiThread { toast("导出失败：数据格式不对") }
                return
            }
            val bytes = try {
                Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
            } catch (e: Exception) {
                runOnUiThread { toast("导出失败：解码出错") }
                return
            }
            val where = saveBackupFile(fileName, bytes)
            runOnUiThread {
                if (where != null) toast("备份已保存到：$where") else toast("备份保存失败")
            }
        }
    }

    private fun saveBackupFile(fileName: String, bytes: ByteArray): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(MediaStore.Downloads.RELATIVE_PATH, "Download/ZSB700")
                }
                val uri = contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values
                ) ?: return null
                contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
                "下载/ZSB700/$fileName"
            } else {
                val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: return null
                dir.mkdirs()
                val out = File(dir, fileName)
                FileOutputStream(out).use { it.write(bytes) }
                out.absolutePath
            }
        } catch (e: Exception) {
            null
        }
    }

    // ---------- 更新：查新版（直链 version.json） ----------

    private fun fetchText(
        urlStr: String,
        connectTimeoutMs: Int = 8000,
        readTimeoutMs: Int = 15000
    ): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ZSB700-Android/${BuildConfig.VERSION_NAME}")
            requestMethod = "GET"
        }
        if (conn.responseCode !in 200..299) return null
        return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun fetchBytes(urlStr: String): ByteArray? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 30000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ZSB700-Android/${BuildConfig.VERSION_NAME}")
            requestMethod = "GET"
        }
        if (conn.responseCode !in 200..299) return null
        return conn.inputStream.use { it.readBytes() }
    }

    private fun compareVersion(a: String, b: String): Int {
        val pa = a.trim().trimStart('v').split(".")
        val pb = b.trim().trimStart('v').split(".")
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrNull(i)?.filter { it.isDigit() }?.toIntOrNull() ?: 0
            val y = pb.getOrNull(i)?.filter { it.isDigit() }?.toIntOrNull() ?: 0
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    private fun checkForUpdates() {
        toast("正在检查更新…")
        Thread {
            var version: JSONObject? = null
            for (url in VERSION_JSON_URLS) {
                try {
                    val text = fetchText(url) ?: continue
                    version = JSONObject(text)
                    break
                } catch (_: Exception) {
                }
            }
            // 先拷到不可变量里再进闭包：runOnUiThread 不是内联函数，
            // 闭包里直接对可变的 var 做判空后 smart cast，Kotlin 编译不过。
            val currentVersion = version
            runOnUiThread {
                if (currentVersion == null) {
                    toast("检查失败：请联网后再试")
                    return@runOnUiThread
                }
                val webVersion = currentVersion.optString("webVersion", currentWebVersion())
                val apkCode = currentVersion.optInt("apkVersionCode", BuildConfig.VERSION_CODE)
                val apkName = currentVersion.optString("apkVersionName", BuildConfig.VERSION_NAME)
                val webNewer = compareVersion(webVersion, currentWebVersion()) > 0
                val apkNewer = apkCode > BuildConfig.VERSION_CODE
                if (!webNewer && !apkNewer) {
                    // v1.61：弹窗走 showDialogSafely——后台取完版本才弹窗，用户可能已经
                    // 退出了，直接 show() 会闪退（跟更新日志一个毛病）；弹不出就 Toast 告诉一声。
                    if (!showDialogSafely(
                            AlertDialog.Builder(this)
                                .setTitle("已是最新版")
                                .setMessage("网页内容：v${currentWebVersion()}\nAPK：v${BuildConfig.VERSION_NAME}")
                                .setPositiveButton("好的", null)
                        )
                    ) {
                        toast("已是最新版")
                    }
                    return@runOnUiThread
                }
                val msg = StringBuilder()
                if (webNewer) {
                    msg.append("网页内容：v${currentWebVersion()} → v$webVersion\n")
                    msg.append("下载后下次打开就是新版，不用重装 APK。\n")
                }
                if (apkNewer) {
                    msg.append("APK 包体：v${BuildConfig.VERSION_NAME} → v$apkName\n")
                    msg.append("下载后调起系统安装。\n")
                }
                val notes = currentVersion.optString("releaseNotes", "")
                if (notes.isNotEmpty()) msg.append("\n$notes")
                val builder = AlertDialog.Builder(this)
                    .setTitle("发现新版")
                    .setMessage(msg.toString().trim())
                if (webNewer) {
                    builder.setPositiveButton("更新网页内容") { _, _ ->
                        startWebUpdate(currentVersion)
                    }
                }
                if (apkNewer) {
                    if (webNewer) {
                        builder.setNeutralButton("更新 APK") { _, _ ->
                            startApkUpdate(currentVersion)
                        }
                    } else {
                        builder.setPositiveButton("更新 APK") { _, _ ->
                            startApkUpdate(currentVersion)
                        }
                    }
                }
                builder.setNegativeButton("以后再说", null)
                if (!showDialogSafely(builder)) {
                    toast("发现新版，请稍后在 App 内更新")
                }
            }
        }.start()
    }

    // ---------- 网页内容更新：拉 raw index.html，保住进度再换 ----------

    private fun startWebUpdate(version: JSONObject) {
        val webVersion = version.optString("webVersion", "")
        val url = version.optString("webDownloadUrl", "")
        if (webVersion.isEmpty() || url.isEmpty()) {
            toast("更新信息不完整，请稍后再试")
            return
        }
        toast("正在下载网页新版 v$webVersion…")
        Thread {
            val bytes = try {
                fetchBytes(url)
            } catch (_: Exception) {
                null
            }
            runOnUiThread {
                if (bytes == null || bytes.isEmpty()) {
                    toast("下载失败：请联网后再试")
                    return@runOnUiThread
                }
                val text = try {
                    String(bytes, Charsets.UTF_8)
                } catch (_: Exception) {
                    toast("下载的文件不是有效文本")
                    return@runOnUiThread
                }
                if (!text.contains(KEY_PROGRESS) || !text.contains("专升本700词")) {
                    toast("下载的文件校验没通过（不是 700 词页面），未更新")
                    return@runOnUiThread
                }
                // 先把当前进度读出来，换页后要是新页里没有就补写回去
                webView.evaluateJavascript(
                    "(function(){try{return JSON.stringify({p:localStorage.getItem('$KEY_PROGRESS'),t:localStorage.getItem('$KEY_THEME')});}catch(e){return 'null';}})()"
                ) { value ->
                    try {
                        if (value != null && value != "null") {
                            val decoded = JSONTokener(value).nextValue() as? String
                            val obj = decoded?.let { JSONObject(it) }
                            backupProgress = obj?.optString("p")?.takeIf { it.isNotEmpty() }
                            backupTheme = obj?.optString("t")?.takeIf { it.isNotEmpty() }
                        }
                    } catch (_: Exception) {
                    }
                    applyWebUpdate(bytes, webVersion)
                }
            }
        }.start()
    }

    private fun applyWebUpdate(bytes: ByteArray, webVersion: String) {
        try {
            val file = updatedWebFile()
            file.parentFile?.mkdirs()
            FileOutputStream(file).use { it.write(bytes) }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(PREF_WEB_VERSION, webVersion).apply()
            pendingRestore = true
            loadWeb()
            toast("网页已更新到 v$webVersion，下次打开就是新版")
        } catch (e: Exception) {
            toast("保存新版网页失败：${e.message}")
        }
    }

    private fun restoreProgressIfMissing() {
        val p = backupProgress
        val t = backupTheme
        backupProgress = null
        backupTheme = null
        if (p == null && t == null) return
        val js = StringBuilder("(function(){try{")
        if (p != null) {
            js.append(
                "if(!localStorage.getItem('$KEY_PROGRESS'))" +
                    "localStorage.setItem('$KEY_PROGRESS',${JSONObject.quote(p)});"
            )
        }
        if (t != null) {
            js.append(
                "if(!localStorage.getItem('$KEY_THEME'))" +
                    "localStorage.setItem('$KEY_THEME',${JSONObject.quote(t)});"
            )
        }
        js.append("}catch(e){}})();")
        webView.evaluateJavascript(js.toString(), null)
    }

    // ---------- APK 包体更新：Releases 直链下载，调起安装 ----------

    private fun startApkUpdate(version: JSONObject) {
        val apkName = version.optString("apkVersionName", "")
        val apkFile = version.optString("apkFileName", "ZSB700.apk")
        val url = version.optString("apkDownloadUrl", "")
        if (apkName.isEmpty() || url.isEmpty()) {
            toast("更新信息不完整，请稍后再试")
            return
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = true
        }
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
            addView(
                progressBar,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        cancelDownload = false
        val dialog = AlertDialog.Builder(this)
            .setTitle("正在下载 APK v$apkName")
            .setView(container)
            .setNegativeButton("取消") { _, _ -> cancelDownload = true }
            .setCancelable(false)
            .show()
        Thread {
            var file: File? = null
            var error: String? = null
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 60000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "ZSB700-Android/${BuildConfig.VERSION_NAME}")
                    requestMethod = "GET"
                }
                if (conn.responseCode !in 200..299) {
                    error = "下载失败（HTTP ${conn.responseCode}）"
                } else {
                    val total = conn.contentLength
                    val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: throw IllegalStateException("拿不到下载目录")
                    dir.mkdirs()
                    file = File(dir, apkFile)
                    var done = 0L
                    conn.inputStream.use { input ->
                        FileOutputStream(file).use { output ->
                            val buf = ByteArray(8192)
                            while (true) {
                                if (cancelDownload) {
                                    error = "已取消下载"
                                    break
                                }
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                done += n
                                if (total > 0) {
                                    val pct = (done * 100 / total).toInt()
                                    runOnUiThread {
                                        progressBar.isIndeterminate = false
                                        progressBar.progress = pct
                                    }
                                }
                            }
                        }
                    }
                    if (error == null && file != null && file.length() < 1_000_000) {
                        error = "下载的文件太小，可能不是完整 APK"
                    }
                }
            } catch (e: Exception) {
                error = "下载失败：${e.message}"
            }
            val downloaded = file
            // 同上：error 是可变的 var，闭包里判空后不能 smart cast，先拷到不可变量里。
            val downloadError = error
            runOnUiThread {
                // v1.61：下载完用户可能已经关了弹窗、退出了 App，dismiss 也包一层，
                // 别在这一步闪退。
                try {
                    dialog.dismiss()
                } catch (_: Exception) {
                }
                if (downloadError != null) {
                    downloaded?.delete()
                    toast(downloadError)
                } else if (downloaded != null) {
                    installApk(downloaded)
                }
            }
        }.start()
    }

    private fun installApk(file: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            pendingInstallFile = file
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")
            )
            installPermissionLauncher.launch(intent)
            toast("请先允许“安装未知应用”，返回后会自动继续安装")
            return
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    // ---------- 更新日志：拉 raw CHANGELOG.md，离线显示内置那份 ----------
    //
    // v1.61 重写，修“点更新日志闪退”：以前是后台拉完日志才弹窗，raw.githubusercontent
    // 在国内常要等好几秒甚至 8 秒以上，用户等半天切走后、弹窗正好撞上 Activity 已退出，
    // show() 抛 BadTokenException 直接闪退。现在点一下立刻弹窗（这时 Activity 一定
    // 还活着），先显示“正在加载…”，拉完再把文字填进去；拉失败就显示内置那份。
    // 另外两点：①拉日志的超时改短（5 秒连不上、8 秒读不完就走内置，不干等）；
    // ②对话框里的长文本只显示最近 3 万字（最新版本在最上面，都在里面），68KB 全文
    // 塞进一个弹窗又重又卡，旧记录本来也很少翻；③不做成可选中的文本了（以前
    // setTextIsSelectable(true) 让弹窗里的 TextView 多一套选择/光标逻辑，没必要）。
    private fun showChangelog() {
        val textView = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setPadding(32, 16, 32, 16)
        }
        textView.text = "正在加载更新日志…"
        val scroll = ScrollView(this).apply { addView(textView) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("更新日志")
            .setView(scroll)
            .setPositiveButton("关闭", null)
            .create()
        if (!canShowDialog()) return
        try {
            dialog.show()
        } catch (_: Exception) {
            toast("更新日志打开失败")
            return
        }
        Thread {
            var online = false
            var text = try {
                fetchText(
                    CHANGELOG_URL,
                    connectTimeoutMs = 5000,
                    readTimeoutMs = 8000
                )?.also { online = true }
            } catch (_: Exception) {
                null
            }
            if (text == null) {
                text = try {
                    assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
                } catch (_: Exception) {
                    "更新日志加载失败，请联网后再试。"
                }
            }
            val body: String = text ?: "更新日志加载失败，请联网后再试。"
            val shown = body.take(30000) +
                if (body.length > 30000) "\n\n（只显示最近的记录，完整日志见项目 CHANGELOG.md）" else ""
            val showOffline = !online
            runOnUiThread {
                // 用户可能已经关了弹窗、甚至退出了 App，填文字前再确认一次。
                if (!canShowDialog() || !dialog.isShowing) return@runOnUiThread
                try {
                    textView.text = shown
                    dialog.setTitle(if (showOffline) "更新日志（内置版，离线）" else "更新日志")
                } catch (_: Exception) {
                }
            }
        }.start()
    }

    // v1.61：Toast 和弹窗只能在主线程碰。JS 桥接（ZSB700App / ZSB700Bridge）
    // 跑在 WebView 的后台线程上，虽然调用处都包了 runOnUiThread，但只要有一处
    // 漏包、Toast 就会在后台线程上抛“Can't create handler inside thread that
    // has not called Looper.prepare()”直接闪退；所以 toast() 自己先保证切回主线程，
    // 不管谁调都安全。
    private fun toast(msg: String) {
        runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
    }

    // v1.61：弹窗前先确认 Activity 还活着。后台取完数据再弹窗时（比如更新日志
    // 在线拉 CHANGELOG.md，国内网络慢要等好几秒），用户可能已经按返回退出了，
    // 这时再 show() 会抛 BadTokenException 直接闪退——“更新日志闪退”就是这么来的。
    // 所有弹窗都走 showDialogSafely，弹不出就回 false，调用处改用 Toast 告诉用户。
    private fun canShowDialog(): Boolean = !isFinishing && !isDestroyed

    private fun showDialogSafely(builder: AlertDialog.Builder): Boolean {
        if (!canShowDialog()) return false
        return try {
            builder.show()
            true
        } catch (_: Exception) {
            false
        }
    }
}
