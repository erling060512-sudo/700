package com.taiying.zsb700

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.Outline
import android.view.ViewOutlineProvider
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
import android.widget.LinearLayout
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
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.net.HttpURLConnection
import java.net.URL

/**
 * 专升本700词 · 安卓壳（v1.61）。
 *
 * 全屏沉浸：没有原生顶栏，WebView 从屏幕最顶铺到最底（edge-to-edge）。
 * v1.78 真全屏：系统状态栏（时间/电量）与导航栏直接藏起（边缘上滑可临时
 * 唤出，松手自动再藏），不再是以前的透明栏、图标仍显示；刘海短边模式在主题
 * 里（themes.xml windowLayoutInDisplayCutoutMode=shortEdges），网页顶栏蓝底
 * 从屏幕最顶一直铺下来、顶住刘海区。启动页盖在上面（日历图标 + 应用名 + 加载转圈），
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
 * 离线优先：内置 assets/index.html（构建时取仓库根目录最新版），离线打开直接用。
 * 样式不依赖在线 Tailwind CDN：v2.10 起 Tailwind v3.4.17 预编译静态 CSS
 * 直接内嵌在 index.html 里，v2.25 起删掉旧的 cdn.tailwindcss.com 拦截与
 * assets/tailwind.js（页面早已不引用 CDN，拦截永远不会命中）。
 * 发音离线时走页面已有的本地语音兜底，在线时走有道真人声（页面自己的发音链）。
 *
 * 应用内更新（全部走静态文件直链，不走 GitHub API，不怕限流）：
 *  - 查新版：GET version.json（Pages → raw → jsDelivr 三选一）。
 *  - 网页内容更新：拉 raw index.html，校验通过后存到 App 内部存储，下次打开就是新版，不用重装 APK。
 *    v2.20 热更新安全：下载地址只接受本仓库 raw 直链白名单（重定向逐跳核对），
 *    下载后按 version.json 的 webSha256 校验指纹（旧配置缺该字段时只走白名单，
 *    不让老用户更新断掉），先写临时文件校验通过再原子替换，替换前把旧网页
 *    备份为上一版，启动时当前网页损坏自动回退上一版（再不行回内置页）。
 *  - v2.21 导航拦截 + WebView 设置收窄：只有本应用页面（内置 assets 页、
 *    热更新页、about:blank、页面自己生成的 blob:）能在 WebView 内打开，
 *    http/https 外链一律跳系统浏览器、其它 scheme 直接拦下，外部网站因此
 *    进不了 WebView、也调不到 ZSB700Bridge / ZSB700App 原生桥接；同时关掉
 *    universal file access 与 file 页读其它 file 的权限，混合内容从全开
 *    收窄到兼容模式（见 onCreate 里 settings 处的逐项理由）。
 *  - APK 包体更新：Releases 直链 https://github.com/erling060512-sudo/700/releases/download/apk-v<版本>/ZSB700.apk
 *    （version.json 里写具体 tag 的直链，不再走 latest/download 多跳一次重定向），
 *    系统 DownloadManager 下载（切后台、锁屏、来电话照样下；主链 GitHub 直链 +
 *    备用 gh-proxy.com 镜像，3 秒探测选快的那条、15 秒无新字节自动切换），
 *    下载完成回 App 后自动调起系统安装（Android 8+ 走“允许安装未知应用”授权）。
 *    v2.24 APK 指纹：version.json 带 apkSha256 时，下载完、调起安装前按
 *    SHA-256 校验（与语音包同口径，直链与镜像两路都校验），不符删包报错、
 *    不安装；旧配置缺该字段时只走原有逻辑，不让老用户更新断掉。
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
        private const val PREF_WEB_VERSION_PREV = "web_version_prev"
        // v2.20 热更新安全：网页与更新日志只接受本仓库 raw 直链，
        // version.json 被改或配错时不合规地址一律拒绝下载、保留现有网页。
        private const val ALLOWED_RAW_PREFIX =
            "https://raw.githubusercontent.com/erling060512-sudo/700/"
        private const val PREF_DISMISSED_UPDATE = "dismissed_update"
        private const val PREF_APK_DOWNLOAD_ID = "apk_download_id"
        private const val PREF_APK_DOWNLOAD_FILE = "apk_download_file"
        // v2.24：期望的 APK SHA-256 跟下载记录一起存，App 被系统回收后
        // 回来在 onResume 里续上安装时照样校验，不因进程死过就跳过。
        private const val PREF_APK_SHA256 = "apk_download_sha256"
        private const val REQ_INSTALL_UNKNOWN_SOURCES = 1001
    }

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingInstallFile: File? = null
    private var pendingRestore = false
    private var backupProgress: String? = null
    private var backupTheme: String? = null
    private var cancelDownload = false
    private var apkDownloadId: Long = -1L
    private var apkDownloadPollHandler: Handler? = null
    // v2.24 APK 指纹校验：本次更新期望的 SHA-256（空 = 旧配置没给，不校验）；
    // verified* 记已校验通过的文件，installApk 最后一道闸凭它不重复算哈希，
    // “允许安装未知应用”授权返回后重进 installApk 也不会重复校验同一文件。
    private var pendingApkSha256: String = ""
    private var verifiedApkPath: String? = null
    private var verifiedApkSha256: String = ""
    private var splashHidden = false
    private var headerInjectAttempts = 0
    private var updateCheckRunning = false
    // v2.00 语音资源包：原生下载/导入/删除 + 播放拦截，逻辑在 VoicePack.kt。
    private lateinit var voicePack: VoicePackManager

    // 导入语音资源包：SAF 选 .zip（页面经 ZSB700App.importVoicePack() 触发）。
    private val voicePackImportLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
            if (uri != null) {
                voicePack.importFromUri(uri)
            } else {
                voicePack.importCancelled()
            }
        }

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

    // v1.78：系统栏藏起后，弹窗/切后台/键盘等原因可能让系统重新显示，
    // 拿到窗口焦点就再藏一次，否则全屏只在启动那一下有效。
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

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
            // v1.78 真全屏：状态栏（时间/电量）与导航栏直接藏起——之前只把
            // 栏设透明，系统图标仍画在网页顶栏上方。边缘上滑可临时唤出系统栏，
            // 松手自动再藏；弹窗/切后台后系统栏可能重现，见 hideSystemBars。
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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
            // v2.21 设置收窄，逐项理由：
            // allowFileAccess 必须保留：热更新页是 filesDir 里的 file:// 文件，
            // 关掉它热更新页就加载不了（只有 file:///android_asset 内置页
            // 不受此开关影响）；导航拦截已把能打开的 file 路径收窄到内置页
            // 与热更新目录，保留这个开关不等于能读任意文件。
            allowFileAccess = true
            // 备份导入走 <input type=file> + 系统文件选择器，保留 content 访问，
            // 免得选好的备份文件读不进来；本批不动这一项。
            allowContentAccess = true
            // 关掉 file 页读其它 file:// 的权限：页面是单文件，本地不 fetch
            // 任何 file 子资源（语音包走 shouldInterceptRequest 喂本地文件、
            // 不经 file URL），关掉不影响发音与存档。
            allowFileAccessFromFileURLs = false
            // 关掉 universal access：以前 file 页能绕过同源策略读任意来源；
            // 现在页面 fetch 的 version.json / CHANGELOG 都是 https 且服务端
            // 带 Access-Control-Allow-Origin: *，有道/百度发音是 <audio>
            // 媒体加载、样式已预编译内嵌，都不依赖 universal access，
            // 关掉后照常工作，但页面再也读不到任意跨源内容。
            allowUniversalAccessFromFileURLs = false
            // 混合内容从全开收窄到兼容模式，不用 NEVER_ALLOW：页面自己的
            // 发音/样式/fetch 全是 https（有道 dict.youdao.com、百度
            // fanyi.baidu.com 都是 https，没有 http 降级路写在页面里），
            // 但发音服务端若重定向到 http 音频，NEVER_ALLOW 会把音频拦掉、
            // 发音直接坏；兼容模式拦 http 的脚本/iframe/fetch 等可执行
            // 混合内容，仍放行音频/图片这类可选拦截内容，发音降级路不断。
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            // 顺序连读要自动出声，不能等用户手势
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        // v2.00 语音资源包管理器；进度/完成/失败经 window.__voicePackEvent 回调页面。
        // 回调可能来自后台下载线程，先切主线程；Activity 已销毁就丢弃（下载照常落盘）。
        voicePack = VoicePackManager(this)
        voicePack.eventSink = { event ->
            runOnUiThread {
                if (!isDestroyed && !isFinishing) {
                    try {
                        val json = event.toString()
                            .replace("\u2028", "\\u2028")
                            .replace("\u2029", "\\u2029")
                        webView.evaluateJavascript(
                            "try{window.__voicePackEvent&&window.__voicePackEvent($json)}catch(e){}",
                            null
                        )
                    } catch (_: Exception) {
                    }
                }
            }
        }
        webView.addJavascriptInterface(BackupBridge(), "ZSB700Bridge")
        // v1.60：注入到网页顶栏的那三个按钮（检查更新 / 更新日志 / 关于）走这个桥接调原生逻辑
        webView.addJavascriptInterface(AppBridge(), "ZSB700App")
        webView.webViewClient = object : WebViewClient() {
            // v2.21 导航拦截：只有本应用页面能留在 WebView 里——内置
            // assets 页、热更新目录里的页、about:blank、页面自己生成的
            // blob:（备份导出 a[download] 的兜底路径，blob 的来源就是
            // 本页面本身）。http/https 外链跳系统浏览器打开，不在
            // WebView 内加载，外部网站因此调不到 ZSB700Bridge /
            // ZSB700App 原生桥接（桥接只暴露给当前 WebView 里的页面）；
            // 没有用户手势的外跳（脚本偷偷 location 到站外）直接拦下，
            // 不弹浏览器打扰人；子框架（iframe）外跳同样只拦不弹。
            // intent:/javascript: 等其它 scheme 一律拦下。
            // 注意：这里只管页面导航，发音音频、fetch
            // 等子资源请求不走 shouldOverrideUrlLoading，走下面的
            // shouldInterceptRequest / 网络，发音链不受影响。
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return true
                when (uri.scheme?.lowercase()) {
                    "file" -> {
                        val path = uri.path ?: return true
                        val hotUpdateDir =
                            File(filesDir, "zsb700").absolutePath + "/"
                        val ownPage = path.startsWith("/android_asset/") ||
                            path.startsWith("/android_res/") ||
                            path.startsWith(hotUpdateDir)
                        if (ownPage) return false
                        if (request.isForMainFrame) {
                            toast("已拦截非本应用页面")
                        }
                        return true
                    }
                    "about", "blob" -> return false
                    "http", "https" -> {
                        if (request.isForMainFrame && request.hasGesture()) {
                            try {
                                startActivity(
                                    Intent(Intent.ACTION_VIEW, uri).apply {
                                        addCategory(Intent.CATEGORY_BROWSABLE)
                                    }
                                )
                            } catch (_: Exception) {
                                toast("打不开系统浏览器")
                            }
                        }
                        return true
                    }
                    else -> {
                        if (request.isForMainFrame) {
                            toast("已拦截外部链接")
                        }
                        return true
                    }
                }
            }

            // 子资源拦截：只剩语音资源包本地喂文件（样式已预编译内嵌，
            // v2.25 删掉旧 Tailwind CDN 拦截，页面不引用 CDN、永不命中）
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                // v2.00 语音资源包：在线发音请求命中本地包就喂本地文件，
                // 未命中返回 null 放行网络，页面发音逻辑不动。
                voicePack.intercept(request?.url)?.let { return it }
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

        // v2.07 返回键：先问网页有没有浮层开着（备份/资源包/单词弹卡等
        // 网页弹窗），关掉一层就不退出；没浮层才走 WebView 历史/退出。
        // 原生弹窗（检查更新/更新日志/关于）由系统先关，不进这里。
        // backHandling 防连按返回时多次 evaluate 叠层关过头。
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            private var backHandling = false
            override fun handleOnBackPressed() {
                if (backHandling) return
                backHandling = true
                val fallback = {
                    backHandling = false
                    if (webView.canGoBack()) webView.goBack() else {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
                try {
                    webView.evaluateJavascript(
                        "(function(){try{return !!(window.__zsb700CloseTopOverlay&&window.__zsb700CloseTopOverlay());}catch(e){return false;}})()"
                    ) { result ->
                        if (result == "true") backHandling = false else fallback()
                    }
                } catch (e: Exception) {
                    fallback()
                }
            }
        })

        loadWeb()
        // v1.63 双层更新：启动后自动查一次（网页热更新 + 包体更新合并一个弹窗）；
        // 离线/失败/已是最新都静默，不打扰；点过“以后再说”的同一版本不再自动弹。
        webView.postDelayed({ checkForUpdates(manual = false) }, 3000)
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

    // v2.20：上一版网页备份，当前网页损坏时启动自动回退到它。
    private fun previousWebFile(): File = File(File(filesDir, "zsb700"), "index.html.prev")

    private fun isAllowedRawUrl(url: String): Boolean = url.startsWith(ALLOWED_RAW_PREFIX)

    // 网页完整性口径与下载校验一致：必需关键词都在、且有 </html> 收尾
    // （截断的残缺页通常先丢收尾或关键词）。
    private fun isValidWebHtml(text: String): Boolean =
        text.contains(KEY_PROGRESS) && text.contains("专升本700词") &&
            text.contains("</html>")

    private fun isValidWebFile(file: File): Boolean = try {
        file.length() > 0 && isValidWebHtml(String(file.readBytes(), Charsets.UTF_8))
    } catch (_: Exception) {
        false
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    // v2.24 APK 指纹：与语音包（VoicePack.sha256Of）同口径，64KB 缓冲
    // 流式算 SHA-256，不把整包读进内存；算不出来（文件被删/读失败）返回 null。
    private fun sha256OfFile(file: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (n > 0) digest.update(buf, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    } catch (_: Exception) {
        null
    }

    // expected 为空 = 旧配置没给 apkSha256，走现有逻辑不校验（同 webSha256
    // 过渡口径，不让老用户更新断掉）；一旦给了就严格比对，算不出来也算不符。
    // 文件 IO，调用方负责放后台线程。
    private fun apkSha256Matches(file: File, expectedSha256: String): Boolean =
        expectedSha256.isEmpty() || sha256OfFile(file) == expectedSha256

    // 先把内容完整写进同目录临时文件并落盘（fsync），校验通过后再
    // replaceAtomically 替换目标；写一半断电只会留下临时文件，
    // 现有网页原样不动，不留残缺页。
    private fun writeTempFile(tmp: File, bytes: ByteArray): Boolean = try {
        tmp.parentFile?.mkdirs()
        FileOutputStream(tmp).use { out ->
            out.write(bytes)
            out.flush()
            out.fd.sync()
        }
        true
    } catch (_: Exception) {
        try { tmp.delete() } catch (_: Exception) {}
        false
    }

    // 同目录 rename 替换（同一文件系统，rename 本身原子）；
    // 极少数设备 rename 不覆盖已有文件时才退到删旧再改名，
    // 那时上一版备份还在，启动校验仍能回退。
    private fun replaceAtomically(tmp: File, target: File): Boolean {
        if (tmp.renameTo(target)) return true
        return try {
            if (target.exists() && !target.delete()) {
                false
            } else {
                tmp.renameTo(target)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun loadWeb() {
        val updated = updatedWebFile()
        if (!updated.exists()) {
            webView.loadUrl("file:///android_asset/index.html")
            return
        }
        if (isValidWebFile(updated)) {
            webView.loadUrl("file://" + updated.absolutePath)
            return
        }
        // v2.20：当前网页损坏（缺必需关键词/被截断）→ 自动回退上一版；
        // 上一版文件保留不动，反复损坏仍可恢复。版本号一并退回上一版，
        // 这样下次检查更新还能重新拉到新版，不会误以为已是最新。
        val prev = previousWebFile()
        if (prev.exists() && isValidWebFile(prev)) {
            try {
                val bytes = prev.readBytes()
                val tmp = File(prev.parentFile, "index.html.rollback.tmp")
                if (writeTempFile(tmp, bytes) && isValidWebFile(tmp) &&
                    replaceAtomically(tmp, updated)
                ) {
                    val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
                    val prevVersion = prefs.getString(PREF_WEB_VERSION_PREV, null)
                    val editor = prefs.edit()
                    if (prevVersion != null) {
                        editor.putString(PREF_WEB_VERSION, prevVersion)
                    } else {
                        editor.remove(PREF_WEB_VERSION)
                    }
                    editor.commit()
                    toast("检测到网页文件损坏，已回退到上一版")
                    webView.loadUrl("file://" + updated.absolutePath)
                    return
                }
                try { tmp.delete() } catch (_: Exception) {}
            } catch (_: Exception) {
            }
        }
        // 上一版也不可用：删掉损坏文件、清掉热更新版本号，回内置页，
        // 不把用户关在残缺页里。
        try { updated.delete() } catch (_: Exception) {}
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .remove(PREF_WEB_VERSION).commit()
        toast("检测到网页文件损坏，已恢复内置版")
        webView.loadUrl("file:///android_asset/index.html")
    }

    // ---------- v1.60：启动页 / 全屏 / 融入网页顶栏 ----------

    private fun isNightMode(): Boolean {
        return (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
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

    // 注入网页顶栏的 JS：①v1.78 真全屏后系统栏已藏起，状态栏/导航栏高度按 0
    // 告诉页面，不再留内边距（再按旧高度留，顶栏上方会多一截蓝底空条、底部多一
    // 截空白；v1.61 的教训是内边距要加在蓝色渐变那层、不是 #main-header 自己身上，
    // 现在高度是 0，这条也不用加了）；②在“备份/导入”按钮旁边
    // 加三个同款按钮（检查更新 / 更新日志 / 关于），它们长在 #main-header 的 DOM 里，
    // 顶栏收起来就跟着收起来。返回 true 表示三个按钮已装好。
    // v1.63 的岛内边距规则已随岛删除（v1.77）；v1.78 系统栏藏起后高度按 0 注入，
    // 注入样式里不再有状态栏/导航栏内边距规则。
    // v1.61 两处修正：①高度用 dp（上面两个 *Dp()），不用物理像素；②内边距不加在
    // #main-header 自己身上——它自己的底色是白色（bg-white），内边距那块会露白，
    // 就是录屏里那条白带；改加到它里面第一层 div（蓝色渐变那层）上，蓝底从屏幕
    // 最顶一直铺下来，内容刚好落在状态栏下面。悬浮按钮和底部内边距也一起改成 dp，
    // 不然“展开菜单”按钮会被顶到屏幕中间、悬浮条浮得老高。
    private val appUiJs: String
        get() = """
            (function(){
              try {
                var navDp = 0; // v1.78 真全屏：系统栏已藏起，高度按 0 注入
                var root = document.documentElement;
                root.style.setProperty('--zsb700-statusbar', '0px');
                root.style.setProperty('--zsb700-navbar', navDp + 'px');
                var st = document.getElementById('zsb700-app-style');
                if (!st) {
                  st = document.createElement('style');
                  st.id = 'zsb700-app-style';
                  // v1.78：系统栏已藏起，不再给顶栏/悬浮按钮/底部留系统栏内边距。
                    st.textContent = '#expand-header-fab{top:0.75rem !important}'
                    + '#toast-box{top:1rem}'
                    + 'main{padding-bottom:1.75rem !important}';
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
        // v1.78 真全屏：导航栏已藏起，不再加导航栏高度，不然按钮浮得老高。
        params.bottomMargin =
            (24 * resources.displayMetrics.density).toInt()
        btn.layoutParams = params
        btn.visibility = View.VISIBLE
        btn.setOnClickListener { v ->
            // v1.67：兜底菜单本身是原生项，网页的中央震动处理器够不着，
            // 点菜单按钮和每个菜单项都补一震（标准 16ms 单次）。
            nativeVibrate(16)
            PopupMenu(this, v).apply {
                menu.add(getString(R.string.check_update)).setOnMenuItemClickListener {
                    nativeVibrate(16); checkForUpdates(); true
                }
                menu.add(getString(R.string.changelog)).setOnMenuItemClickListener {
                    nativeVibrate(16); showChangelog(); true
                }
                menu.add(getString(R.string.about)).setOnMenuItemClickListener {
                    nativeVibrate(16); showAboutDialog(); true
                }
                show()
            }
        }
    }

    // 注入到网页顶栏的三个按钮调原生逻辑（JS 桥接跑在后台线程，先切回主线程）。
    // ---------- 原生单次震动脉冲（v1.65，对齐小说阅读器 v1.0.11） ----------
    // Android WebView 的 navigator.vibrate 即使声明 VIBRATE 权限也常静默无-op，
    // 网页在壳内改走这里。API 31+ 走 VibratorManager + VibrationAttributes
    //（USAGE_TOUCH，跟随系统触感强度），旧版走 Vibrator。单次脉冲、绝不连震。
    private fun nativeVibrate(ms: Int) {
        try {
            val dur = ms.coerceIn(1, 200)
            val vib: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
                val vm = getSystemService(VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(VIBRATOR_SERVICE) as? Vibrator
            }
            if (vib == null || !vib.hasVibrator()) return
            val effect = VibrationEffect.createOneShot(dur.toLong(), VibrationEffect.DEFAULT_AMPLITUDE)
            if (Build.VERSION.SDK_INT >= 31) {
                val attrs = android.os.VibrationAttributes.Builder()
                    .setUsage(android.os.VibrationAttributes.USAGE_TOUCH).build()
                vib.vibrate(effect, attrs)
            } else {
                vib.vibrate(effect)
            }
        } catch (_: Exception) {
        }
    }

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

        // v1.65 震动桥：网页经 ZSB700App.vibrate(ms) 走原生单次脉冲；
        // 时长由网页决定（标准 16ms），钳制 1-200ms，绝不连震。
        @JavascriptInterface
        fun vibrate(ms: Int) {
            nativeVibrate(ms)
        }

        // ---------- v2.00 语音资源包桥 ----------
        // 页面检测到这些方法存在才显示在线下载入口；进度/完成/失败经
        // window.__voicePackEvent(<json>) 回调（见 VoicePack.kt 规格）。

        @JavascriptInterface
        fun voicePackStatus(): String = voicePack.statusJson()

        @JavascriptInterface
        fun downloadVoicePack(payloadJson: String) {
            voicePack.startDownload(payloadJson)
        }

        @JavascriptInterface
        fun importVoicePack() {
            runOnUiThread {
                if (!canShowDialog()) return@runOnUiThread
                try {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(
                            Intent.EXTRA_MIME_TYPES,
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/octet-stream"
                            )
                        )
                    }
                    voicePackImportLauncher.launch(intent)
                } catch (e: Exception) {
                    toast("打不开文件选择器：${e.message}")
                }
            }
        }

        @JavascriptInterface
        fun deleteVoicePack() {
            voicePack.deletePack()
        }
    }

    // ---------- v1.63 玻璃风格弹窗（与网页玻璃岛同风格） ----------
    //
    // 检查更新 / 更新日志 / 关于共用：高不透明磨砂玻璃底 + 大圆角 + 白色描边 +
    // 顶部高光感，按钮胶囊化；深色跟随系统（isNightMode）换深蓝玻璃。
    // v1.65 泰英澄清：保留液态玻璃观感（渐变、高光、描边、圆角），但底要够实、
    // 看不清下面页面内容——浅色约 96-98% 不透明浅蓝、深色同理深蓝，
    // 再加 0.55 遮罩，视觉上是“实心磨砂玻璃”，不是透明玻璃、也不是纯色板。
    // 原生弹窗没有 backdrop-filter，用高不透明渐变 + 描边模拟液态玻璃质感。
    private class GlassButton(
        val label: String,
        val primary: Boolean,
        val action: (AlertDialog) -> Unit
    )

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun glassTitleColor(): Int =
        if (isNightMode()) Color.parseColor("#EAF3FF") else Color.parseColor("#0B2A52")

    private fun glassBodyColor(): Int =
        if (isNightMode()) Color.parseColor("#DBEAFE") else Color.parseColor("#1D4066")

    // 正文里的次要文字（更新日志里的日期、署名脚注）：比正文再弱一档。
    private fun glassMutedColor(): Int =
        if (isNightMode()) Color.parseColor("#94A3B8") else Color.parseColor("#64748B")

    private fun glassBackground(): GradientDrawable {
        val colors = if (isNightMode()) {
            intArrayOf(
                Color.parseColor("#F21E3A6E"),
                Color.parseColor("#F00F2346"),
                Color.parseColor("#EE17325F")
            )
        } else {
            intArrayOf(
                Color.parseColor("#F9FFFFFF"),
                Color.parseColor("#F7DBEAFE"),
                Color.parseColor("#F5BFDBFE")
            )
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            cornerRadius = dp(28).toFloat()
            setStroke(
                dp(1),
                if (isNightMode()) Color.parseColor("#7393C5FD")
                else Color.parseColor("#F2FFFFFF")
            )
        }
    }

    private fun capsuleBackground(primary: Boolean): GradientDrawable {
        val colors = when {
            primary -> intArrayOf(
                Color.parseColor("#3B82F6"), Color.parseColor("#2563EB")
            )
            isNightMode() -> intArrayOf(
                Color.parseColor("#CC1E408C"), Color.parseColor("#CC1E408C")
            )
            else -> intArrayOf(
                Color.parseColor("#F0DBEAFE"), Color.parseColor("#F0DBEAFE")
            )
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            cornerRadius = dp(999).toFloat()
            setStroke(
                dp(1),
                if (isNightMode()) Color.parseColor("#5993C5FD")
                else Color.parseColor("#D9FFFFFF")
            )
        }
    }

    private fun glassMessage(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 14.5f
        setTextColor(glassBodyColor())
        setLineSpacing(0f, 1.4f)
    }

    // 统一玻璃弹窗：标题 + 内容 View + 纵排胶囊按钮（主按钮实蓝、次按钮浅蓝）。
    // 弹不出（Activity 已退出）返回 null，调用处按需 Toast 兜底，跟 showDialogSafely 同规矩。
    private fun showGlassDialog(
        title: String,
        content: View,
        buttons: List<GlassButton>,
        cancelable: Boolean = true
    ): AlertDialog? {
        if (!canShowDialog()) return null
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glassBackground()
            setPadding(dp(22), dp(20), dp(22), dp(18))
        }
        root.addView(TextView(this).apply {
            text = title
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(glassTitleColor())
        })
        root.addView(
            content,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        )
        val dialog = AlertDialog.Builder(this)
            .setView(root)
            .setCancelable(cancelable)
            .create()
        buttons.forEachIndexed { i, gb ->
            val btn = Button(this).apply {
                text = gb.label
                isAllCaps = false
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(
                    if (gb.primary) Color.WHITE
                    else if (isNightMode()) Color.parseColor("#EAF3FF")
                    else Color.parseColor("#17457E")
                )
                background = capsuleBackground(gb.primary)
                stateListAnimator = null
                setOnClickListener { nativeVibrate(16); gb.action(dialog) }
            }
            root.addView(
                btn,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(46)
                ).apply { topMargin = dp(if (i == 0) 16 else 8) }
            )
        }
        return try {
            dialog.show()
            dialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setDimAmount(0.55f)
                val attrs = attributes
                attrs.width = (resources.displayMetrics.widthPixels * 0.92).toInt()
                attributes = attrs
            }
            dialog
        } catch (_: Exception) {
            null
        }
    }

    // v1.67：关于弹窗按更新日志卡片同一套视觉整理——标题行加粗、版本号
    // 单独一行、正文行距 1.4；文字内容一个字没动，功能不动。
    private fun showAboutDialog() {
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(TextView(this).apply {
            text = "专升本700词 · 网课配套背单词系统"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(glassTitleColor())
            setLineSpacing(0f, 1.4f)
        })
        content.addView(TextView(this).apply {
            text = "网页 v${currentWebVersion()} · APK v${BuildConfig.VERSION_NAME}"
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(glassBodyColor())
            setLineSpacing(0f, 1.4f)
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) })
        content.addView(glassMessage(
            "700 词 · 26 天通关，面向零基础考生。\n" +
                "作者：TaiYing\n" +
                "项目：github.com/erling060512-sudo/700\n" +
                "学习进度存在本机，卸载或清除数据前请先用页面内备份导出。"
        ), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })
        showGlassDialog(
            getString(R.string.about),
            content,
            listOf(GlassButton("好的", true) { it.dismiss() })
        )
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

    // v2.20 热更新下载：只接受白名单地址，重定向逐跳核对——
    // 初始地址合规、被重定向到站外同样拒绝，不跟随。
    private fun fetchBytesAllowed(urlStr: String): ByteArray? {
        var current = urlStr
        repeat(5) {
            if (!isAllowedRawUrl(current)) return null
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 30000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "ZSB700-Android/${BuildConfig.VERSION_NAME}")
                requestMethod = "GET"
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrEmpty()) return null
                current = URL(URL(current), location).toString()
                return@repeat
            }
            if (code !in 200..299) return null
            return conn.inputStream.use { it.readBytes() }
        }
        return null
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

    // v1.63 双层更新（对齐小说阅读器：网页热更新 + 包体更新）：
    // 手动点“检查更新”与启动自动检查走同一条链路、合并成一个玻璃弹窗，
    // 分清两层状态：🌐 网页内容（热更新，拉新版 index.html 直接应用、不用重装、
    // 进度不动）与 📦 APK 包体（直链下载 ZSB700.apk 调起系统安装，同签名覆盖装）。
    // 自动检查（manual=false）离线/失败/已是最新一律静默；点过“以后再说”的
    // 同一版本不再自动弹，手动检查照常显示。
    private fun checkForUpdates() = checkForUpdates(manual = true)

    private fun checkForUpdates(manual: Boolean) {
        if (updateCheckRunning) {
            if (manual) toast("正在检查更新…")
            return
        }
        updateCheckRunning = true
        if (manual) toast("正在检查更新…")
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
            // v1.74：包没发出来就不显示 APK 更新——version.json 里的版本号
            // 不是“包已存在”的证据。v1.73 就是教训：apkDownloadUrl 改成
            // 具体 tag 直链后，Release 没发出来时直链是 404，App 却照常
            // 显示“有新版 APK”、一点下载就失败（主链和 gh-proxy 镜像
            // 都是 404，2026-12-11 实测）。所以 APK 更新只认探测结果：
            // 先 HEAD 主链，404/超时再 HEAD 镜像，两条都通不过就当包
            // 还没发布，更新里不显示 APK 更新、也不给下载按钮；网页热
            // 更新不受影响（raw index.html 推上 main 就有）。
            val apkCodeEarly = version?.optInt("apkVersionCode", BuildConfig.VERSION_CODE) ?: BuildConfig.VERSION_CODE
            val apkAvailable: Boolean = if (version == null || apkCodeEarly <= BuildConfig.VERSION_CODE) {
                false
            } else {
                val primaryUrl = version.optString("apkDownloadUrl", "")
                if (primaryUrl.isEmpty()) {
                    false
                } else if (probeUrlMs(primaryUrl) >= 0) {
                    true
                } else {
                    val mirrorUrl = apkMirrorUrl(primaryUrl)
                    mirrorUrl != null && probeUrlMs(mirrorUrl) >= 0
                }
            }
            // 先拷到不可变量里再进闭包：runOnUiThread 不是内联函数，
            // 闭包里直接对可变的 var 做判空后 smart cast，Kotlin 编译不过。
            val currentVersion = version
            val apkPublished = apkAvailable
            runOnUiThread {
                updateCheckRunning = false
                if (currentVersion == null) {
                    if (manual) toast("检查失败：请联网后再试")
                    return@runOnUiThread
                }
                val webVersion = currentVersion.optString("webVersion", currentWebVersion())
                val apkCode = currentVersion.optInt("apkVersionCode", BuildConfig.VERSION_CODE)
                val apkName = currentVersion.optString("apkVersionName", BuildConfig.VERSION_NAME)
                val webNewer = compareVersion(webVersion, currentWebVersion()) > 0
                // v1.74：APK 有新版且包真实存在（探测通过）才算可更新；
                // 版本号比本地新、但包还没发布时，apkNewer 为真、apkUpdatable 为假。
                val apkNewer = apkCode > BuildConfig.VERSION_CODE
                val apkUpdatable = apkNewer && apkPublished
                // 两层状态分开写清：各自当前版 → 新版 / 已是最新
                val content = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                }
                // v1.67：两层状态行之间留 8dp 间距，与更新日志卡片内行距同一套视觉；
                // 文案、按钮、流程一个字没动。
                fun statusRow(text: String, topGapDp: Int = 0) {
                    content.addView(glassMessage(text).apply {
                        textSize = 15f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(glassTitleColor())
                    }, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { if (topGapDp > 0) topMargin = dp(topGapDp) })
                }
                // v1.84：上面这行网页内容只写一次——v1.83 之前这里同一行
                // statusRow 被复制粘贴写了两遍（两处文案一字不差），弹窗里
                // “网页内容：v1.82（已是最新）”就重复出现两行；删掉重复
                // 的第二遍，弹窗只剩网页内容一行 + APK 包体一行，共两行。
                statusRow(
                    if (webNewer) "🌐 网页内容：v${currentWebVersion()} → v$webVersion（有新版，热更新不用重装）"
                    else "🌐 网页内容：v${currentWebVersion()}（已是最新）"
                )
                // v1.74：包还没发布时不写“有新版”，写明还没发布、稍后再试，
                // 不给用户“能下”的错觉。
                statusRow(
                    when {
                        apkUpdatable -> "📦 APK 包体：v${BuildConfig.VERSION_NAME} → v$apkName（有新版，下载后系统安装）"
                        apkNewer -> "📦 APK 包体：v${BuildConfig.VERSION_NAME} → v$apkName（新版 APK 还没发布，稍后再试）"
                        else -> "📦 APK 包体：v${BuildConfig.VERSION_NAME}（已是最新）"
                    },
                    topGapDp = 8
                )
                if (!webNewer && !apkUpdatable) {
                    if (manual) {
                        // v1.74：网页已是最新、APK 版本号虽新但包还没发布时，
                        // 不报“已是最新版”（会误导），如实说 APK 还没发布。
                        val title = if (apkNewer) "新版 APK 还没发布" else "已是最新版"
                        val shown = showGlassDialog(
                            title, content,
                            listOf(GlassButton("好的", true) { it.dismiss() })
                        )
                        if (shown == null) toast(title)
                    }
                    return@runOnUiThread
                }
                // v1.74：未发布的 APK 版本号不进 dismissKey，不然自动检查
                // 会把“包还没发布”当成用户点过“以后再说”而一直静默。
                val dismissKey = "$webVersion|${if (apkUpdatable) apkCode else BuildConfig.VERSION_CODE}"
                if (!manual &&
                    getSharedPreferences(PREFS, MODE_PRIVATE)
                        .getString(PREF_DISMISSED_UPDATE, null) == dismissKey
                ) {
                    return@runOnUiThread
                }
                val notes = currentVersion.optString("releaseNotes", "")
                if (notes.isNotEmpty()) {
                    content.addView(
                        glassMessage(notes),
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(12) }
                    )
                }
                val buttons = mutableListOf<GlassButton>()
                if (webNewer) {
                    buttons.add(GlassButton("🌐 热更新网页内容", true) {
                        it.dismiss(); startWebUpdate(currentVersion)
                    })
                }
                if (apkUpdatable) {
                    buttons.add(GlassButton("📦 下载并安装新版 APK", !webNewer) {
                        it.dismiss(); startApkUpdate(currentVersion)
                    })
                }
                buttons.add(GlassButton("以后再说", false) {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                        .putString(PREF_DISMISSED_UPDATE, dismissKey).apply()
                    it.dismiss()
                })
                if (showGlassDialog("发现新版", content, buttons) == null && manual) {
                    toast("发现新版，请稍后在 App 内更新")
                }
            }
        }.start()
    }

    // ---------- 网页内容更新：拉 raw index.html，保住进度再换 ----------

    private fun startWebUpdate(version: JSONObject) {
        // v1.65：若包体同时有新版，热更新完再查一次，把 APK 更新按钮补回来，
        // 不然用户点了热更新就丢了包体更新，要等下次手动检查才出现。
        val apkNewer = version.optInt("apkVersionCode", BuildConfig.VERSION_CODE) > BuildConfig.VERSION_CODE
        val webVersion = version.optString("webVersion", "")
        val url = version.optString("webDownloadUrl", "")
        val changelogUrl = version.optString("changelogUrl", "")
        // v2.20 网页指纹：version.json 的 webSha256 是当前 index.html 的
        // SHA-256，下载后必须对上才落盘。旧配置没有这个字段时为空，
        // 过渡口径是只走下面的地址白名单 + 关键词校验、照常更新，
        // 不能让老用户更新断掉；字段一旦出现就严格校验，格式不对也拒绝。
        val expectedSha256 = version.optString("webSha256", "").trim().lowercase()
        if (webVersion.isEmpty() || url.isEmpty()) {
            toast("更新信息不完整，请稍后再试")
            return
        }
        // v2.20 地址白名单：webDownloadUrl 与 changelogUrl（若配置了）
        // 都只接受本仓库 raw 直链，不合规拒绝下载、保留现有网页。
        if (!isAllowedRawUrl(url) ||
            (changelogUrl.isNotEmpty() && !isAllowedRawUrl(changelogUrl))
        ) {
            toast("更新地址不合规，已拒绝下载，保留现有网页")
            return
        }
        if (expectedSha256.isNotEmpty() &&
            !expectedSha256.matches(Regex("[0-9a-f]{64}"))
        ) {
            toast("更新校验信息不合规，已拒绝下载，保留现有网页")
            return
        }
        toast("正在下载网页新版 v$webVersion…")
        Thread {
            val bytes = try {
                fetchBytesAllowed(url)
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
                if (!isValidWebHtml(text)) {
                    toast("下载的文件校验没通过（不是 700 词页面），未更新")
                    return@runOnUiThread
                }
                // v2.20 指纹校验：配置带 webSha256 就必须对上，
                // 对不上拒绝落盘、保留现有网页。
                if (expectedSha256.isNotEmpty() && sha256Hex(bytes) != expectedSha256) {
                    toast("下载的网页指纹校验没通过，未更新，保留现有网页")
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
                    applyWebUpdate(bytes, webVersion, apkNewer, expectedSha256)
                }
            }
        }.start()
    }

    // v2.20 原子写入 + 上一版备份：先写临时文件、读回校验（关键词 +
    // 指纹）通过，再把旧网页备份为上一版，最后 rename 原子替换；
    // 版本号在替换成功后才记录。任一步失败都保留现有网页不动。
    private fun applyWebUpdate(
        bytes: ByteArray,
        webVersion: String,
        recheckApk: Boolean = false,
        expectedSha256: String = ""
    ) {
        val file = updatedWebFile()
        val dir = file.parentFile
        val tmp = File(dir, "index.html.tmp")
        try {
            dir?.mkdirs()
            if (!isValidWebHtml(String(bytes, Charsets.UTF_8)) ||
                (expectedSha256.isNotEmpty() && sha256Hex(bytes) != expectedSha256)
            ) {
                toast("下载的网页校验没通过，未更新，保留现有网页")
                return
            }
            if (!writeTempFile(tmp, bytes)) {
                toast("保存新版网页失败，保留现有网页")
                return
            }
            val tmpBytes = tmp.readBytes()
            if (!isValidWebHtml(String(tmpBytes, Charsets.UTF_8)) ||
                (expectedSha256.isNotEmpty() && sha256Hex(tmpBytes) != expectedSha256)
            ) {
                try { tmp.delete() } catch (_: Exception) {}
                toast("保存的新版网页校验没通过，未更新，保留现有网页")
                return
            }
            // 替换前备份旧网页为上一版：已有热更新文件就备份它，
            // 还没有就备份内置页，启动损坏时都有得回退。
            val oldVersion = currentWebVersion()
            val oldBytes = try {
                if (file.exists()) file.readBytes()
                else assets.open("index.html").use { it.readBytes() }
            } catch (_: Exception) {
                null
            }
            var backedUp = false
            if (oldBytes != null && isValidWebHtml(String(oldBytes, Charsets.UTF_8))) {
                val prevTmp = File(dir, "index.html.prev.tmp")
                backedUp = writeTempFile(prevTmp, oldBytes) &&
                    replaceAtomically(prevTmp, previousWebFile())
                if (!backedUp) {
                    // 旧网页完好却备份失败：宁可这次不更新，也不丢回退路。
                    try { prevTmp.delete() } catch (_: Exception) {}
                    try { tmp.delete() } catch (_: Exception) {}
                    toast("备份上一版网页失败，未更新，保留现有网页")
                    return
                }
            }
            if (!replaceAtomically(tmp, file)) {
                try { tmp.delete() } catch (_: Exception) {}
                toast("保存新版网页失败，保留现有网页")
                return
            }
            // 替换成功后才记录版本号（上一版版本号同批记录，供回退时退回）。
            val editor = getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(PREF_WEB_VERSION, webVersion)
            if (backedUp) editor.putString(PREF_WEB_VERSION_PREV, oldVersion)
            editor.commit()
            pendingRestore = true
            loadWeb()
            if (recheckApk) {
                // 新页载入后再查一次包体，补回 APK 更新入口（只查一次，不循环）
                webView.postDelayed({ checkForUpdates(manual = true) }, 1500)
            }
            toast("网页已更新到 v$webVersion，正在载入新版…")
        } catch (e: Exception) {
            try { tmp.delete() } catch (_: Exception) {}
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

    // ---------- APK 包体更新：系统 DownloadManager 下载，调起安装 ----------
    // v1.73：下载慢根因——① GitHub Releases 的 CDN 在国内常被限速/不稳，
    // 单线程 HttpURLConnection + 8KB 缓冲把问题放大；②旧下载跑在 App
    // 自己的前台线程里，切后台/锁屏/系统回收时会断。
    // 修法：改走系统 DownloadManager（系统服务，切后台、锁屏、来电话都
    // 照样下；断点续传、多连接都由系统管），App 内弹窗进度 + 系统通知
    // 双通道；下载完成回 App 后自动调起安装。
    // 选源（国内国外都支持，不硬编码地区）：先对主链和镜像各做一次
    // 3 秒连通性探测（HEAD，取响应最快的那条当首选），探测都失败就按
    // 主链→镜像的顺序试；下载中 15 秒没有新字节就自动切另一条源；
    // 主备都失败才报下载失败。主链是 GitHub 直链（国外快），备用是
    // gh-proxy.com 镜像（国内快，2026-12-11 实测：完整 2.94MB 包与直
    // 链字节一致；ghproxy.cn 同期只有 3.4KB/s、mirror.ghproxy.com 不通，
    // 不用这两家）。

    // 备用镜像：把 GitHub 直链整个拼在 gh-proxy.com 后面即可。
    private fun apkMirrorUrl(primaryUrl: String): String? {
        if (!primaryUrl.startsWith("https://github.com/")) return null
        return "https://gh-proxy.com/$primaryUrl"
    }

    // 3 秒连通性探测：返回耗时毫秒，失败返回 -1。只测连通，不下载正文。
    private fun probeUrlMs(urlStr: String): Long {
        val start = System.currentTimeMillis()
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ZSB700-Android/${BuildConfig.VERSION_NAME}")
                requestMethod = "HEAD"
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..399) System.currentTimeMillis() - start else -1L
        } catch (_: Exception) {
            -1L
        }
    }

    private fun startApkUpdate(version: JSONObject) {
        val apkName = version.optString("apkVersionName", "")
        val apkFile = version.optString("apkFileName", "ZSB700.apk")
        val primaryUrl = version.optString("apkDownloadUrl", "")
        if (apkName.isEmpty() || primaryUrl.isEmpty()) {
            toast("更新信息不完整，请稍后再试")
            return
        }
        // v2.24 APK 指纹：version.json 的 apkSha256 是 apkDownloadUrl 指向的
        // 那个已发布包的 SHA-256。字段可选——缺失时不校验、只走现有逻辑；
        // 一旦出现就严格校验，格式不对直接拒绝下载（同 webSha256 口径），
        // 免得下完才发现配置写错。发布新 APK 时必须把该字段换成新包哈希。
        val expectedSha256 = version.optString("apkSha256", "").trim().lowercase()
        if (expectedSha256.isNotEmpty() &&
            !expectedSha256.matches(Regex("[0-9a-f]{64}"))
        ) {
            toast("更新信息校验码格式不对，请稍后再试")
            return
        }
        pendingApkSha256 = expectedSha256
        verifiedApkPath = null
        verifiedApkSha256 = ""
        val mirrorUrl = apkMirrorUrl(primaryUrl)
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = true
        }
        cancelDownload = false
        // v1.63：下载进度也走玻璃弹窗，与检查更新同风格
        val dialog = showGlassDialog(
            "正在下载 APK v$apkName",
            progressBar,
            listOf(GlassButton("取消", false) {
                cancelDownload = true
                cancelApkDownload()
                it.dismiss()
            }),
            cancelable = false
        )
        // 选源探测放后台线程做，别卡主线程；探完再按顺序下。
        Thread {
            val candidates = mutableListOf<String>()
            val primaryMs = probeUrlMs(primaryUrl)
            val mirrorMs = if (mirrorUrl != null) probeUrlMs(mirrorUrl) else -1L
            when {
                primaryMs >= 0 && mirrorMs >= 0 -> {
                    if (mirrorMs < primaryMs) {
                        mirrorUrl?.let { candidates.add(it) }
                        candidates.add(primaryUrl)
                    } else {
                        candidates.add(primaryUrl)
                        mirrorUrl?.let { candidates.add(it) }
                    }
                }
                primaryMs >= 0 -> {
                    candidates.add(primaryUrl)
                    mirrorUrl?.let { candidates.add(it) }
                }
                mirrorMs >= 0 -> {
                    mirrorUrl?.let { candidates.add(it) }
                    candidates.add(primaryUrl)
                }
                // v1.74：主链和镜像都探测不到（404/超时）时，包就是还
                // 没发布——直接报“还没发布”，别把两个 404 源都塞进
                // DownloadManager 走一遍、最后才报含糊的“下载失败”。
                else -> {
                    runOnUiThread {
                        try { dialog?.dismiss() } catch (_: Exception) {}
                        toast("新版 APK 还没发布，请稍后再试")
                    }
                    return@Thread
                }
            }
            runOnUiThread {
                if (cancelDownload) return@runOnUiThread
                tryApkDownload(candidates, 0, apkName, apkFile, expectedSha256, progressBar, dialog)
            }
        }.start()
    }

    // 取消系统下载：正在下的那条删掉，轮询也停掉。
    private fun cancelApkDownload() {
        try {
            apkDownloadPollHandler?.removeCallbacksAndMessages(null)
            if (apkDownloadId >= 0) {
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).remove(apkDownloadId)
                apkDownloadId = -1L
            }
        } catch (_: Exception) {
        }
    }

    // 用系统 DownloadManager 下第 index 条源；失败/15 秒无新字节就切下一条。
    private fun tryApkDownload(
        urls: List<String>,
        index: Int,
        apkName: String,
        apkFile: String,
        expectedSha256: String,
        progressBar: ProgressBar,
        dialog: AlertDialog?
    ) {
        if (cancelDownload) return
        if (index >= urls.size) {
            runOnUiThread {
                try { dialog?.dismiss() } catch (_: Exception) {}
                toast("下载失败：主链与备用镜像都下载失败，请稍后再试")
            }
            return
        }
        val url = urls[index]
        val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (dir == null) {
            runOnUiThread { toast("拿不到下载目录") }
            return
        }
        dir.mkdirs()
        val file = File(dir, apkFile)
        if (file.exists()) file.delete()
        val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = try {
            val req = DownloadManager.Request(Uri.parse(url))
                .setTitle("专升本700词 v$apkName")
                .setDescription("正在下载安装包，完成后自动提示安装")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(file))
            dm.enqueue(req)
        } catch (e: Exception) {
            -1L
        }
        if (downloadId < 0) {
            // 系统下载器不可用（个别机型阉割）：切下一条源；都没了就走旧的
            // HttpURLConnection 直下当最后兜底（64KB 缓冲）。
            if (index + 1 < urls.size) {
                tryApkDownload(urls, index + 1, apkName, apkFile, expectedSha256, progressBar, dialog)
            } else {
                downloadApkLegacy(url, apkFile, expectedSha256, progressBar, dialog)
            }
            return
        }
        apkDownloadId = downloadId
        // 记下来：下载中途 App 被系统回收/用户切走，回来在 onResume 里
        // 查这条下载的状态，完成了就自动调起安装，不用重新下。
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putLong(PREF_APK_DOWNLOAD_ID, downloadId)
            .putString(PREF_APK_DOWNLOAD_FILE, file.absolutePath)
            .putString(PREF_APK_SHA256, expectedSha256)
            .apply()
        val handler = Handler(Looper.getMainLooper())
        apkDownloadPollHandler = handler
        var lastBytes = -1L
        var lastProgressAt = System.currentTimeMillis()
        val poll = object : Runnable {
            override fun run() {
                if (cancelDownload) {
                    clearPendingApkDownload()
                    return
                }
                val cursor = try {
                    dm.query(DownloadManager.Query().setFilterById(downloadId))
                } catch (_: Exception) { null }
                if (cursor == null) {
                    tryApkDownload(urls, index + 1, apkName, apkFile, expectedSha256, progressBar, dialog)
                    return
                }
                cursor.use {
                    if (!it.moveToFirst()) {
                        tryApkDownload(urls, index + 1, apkName, apkFile, expectedSha256, progressBar, dialog)
                        return
                    }
                    val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val done = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            apkDownloadId = -1L
                            if (file.exists() && file.length() >= 1_000_000) {
                                // v2.24：调起安装前先校验指纹（后台线程算，
                                // 不卡主线程）。直链与 gh-proxy 镜像两路下载
                                // 都走这里校验；不符删包，有下一条源就切源
                                // 重下（镜像被篡改/下坏时直链还能救），
                                // 两路都不符才报错，坏包绝不调起安装。
                                progressBar.isIndeterminate = true
                                Thread {
                                    val ok = apkSha256Matches(file, expectedSha256)
                                    runOnUiThread {
                                        if (cancelDownload) {
                                            clearPendingApkDownload()
                                            file.delete()
                                            return@runOnUiThread
                                        }
                                        if (ok) {
                                            clearPendingApkDownload()
                                            verifiedApkPath = file.absolutePath
                                            verifiedApkSha256 = expectedSha256
                                            try { dialog?.dismiss() } catch (_: Exception) {}
                                            installApk(file)
                                        } else {
                                            file.delete()
                                            if (index + 1 < urls.size) {
                                                toast("当前源安装包校验失败，正在切换备用源…")
                                                tryApkDownload(urls, index + 1, apkName, apkFile, expectedSha256, progressBar, dialog)
                                            } else {
                                                clearPendingApkDownload()
                                                try { dialog?.dismiss() } catch (_: Exception) {}
                                                toast("安装包校验失败，已删除坏文件，请稍后再试")
                                            }
                                        }
                                    }
                                }.start()
                            } else {
                                file.delete()
                                tryApkDownload(urls, index + 1, apkName, apkFile, expectedSha256, progressBar, dialog)
                            }
                        }
                        DownloadManager.STATUS_FAILED -> {
                            apkDownloadId = -1L
                            file.delete()
                            if (index + 1 < urls.size) {
                                toast("当前源下载失败，正在切换备用源…")
                                tryApkDownload(urls, index + 1, apkName, apkFile, expectedSha256, progressBar, dialog)
                            } else {
                                try { dialog?.dismiss() } catch (_: Exception) {}
                                toast("下载失败：主链与备用镜像都下载失败，请稍后再试")
                            }
                        }
                        else -> {
                            // 真实进度：系统通知 + 弹窗进度双通道，别让进度条卡住不动。
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                progressBar.isIndeterminate = false
                                progressBar.progress = pct
                            }
                            if (done != lastBytes) {
                                lastBytes = done
                                lastProgressAt = System.currentTimeMillis()
                            } else if (System.currentTimeMillis() - lastProgressAt > 15_000) {
                                // 15 秒没有新字节：这条源太慢/卡住，切下一条。
                                dm.remove(downloadId)
                                apkDownloadId = -1L
                                file.delete()
                                if (index + 1 < urls.size) {
                                    toast("下载太慢，正在切换备用源…")
                                    tryApkDownload(urls, index + 1, apkName, apkFile, expectedSha256, progressBar, dialog)
                                } else {
                                    try { dialog?.dismiss() } catch (_: Exception) {}
                                    toast("下载失败：主链与备用镜像都下载失败，请稍后再试")
                                }
                                return
                            }
                            handler.postDelayed(this, 250)
                        }
                    }
                }
            }
        }
        handler.post(poll)
    }

    private fun clearPendingApkDownload() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .remove(PREF_APK_DOWNLOAD_ID)
            .remove(PREF_APK_DOWNLOAD_FILE)
            .remove(PREF_APK_SHA256)
            .apply()
    }

    // 回 App 时查挂起的 APK 下载：系统下载器在后台下完了就自动调起安装，
    // 切后台/锁屏/来电话都不中断、不用重新下。
    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val id = prefs.getLong(PREF_APK_DOWNLOAD_ID, -1L)
        val path = prefs.getString(PREF_APK_DOWNLOAD_FILE, null) ?: return
        if (id < 0) return
        // v2.24：期望哈希跟下载记录一起存的，进程被回收过也照样校验；
        // 旧版本记下的挂起下载没有这个字段，读到空串 = 不校验、走原逻辑。
        val expectedSha256 = prefs.getString(PREF_APK_SHA256, "") ?: ""
        val file = File(path)
        try {
            val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            dm.query(DownloadManager.Query().setFilterById(id)).use {
                if (it.moveToFirst()) {
                    val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    if (status == DownloadManager.STATUS_SUCCESSFUL &&
                        file.exists() && file.length() >= 1_000_000
                    ) {
                        // 先清记录再异步校验：校验期间再 onResume 不会重复
                        // 调起安装；期望哈希已读进局部变量，不受清记录影响。
                        clearPendingApkDownload()
                        pendingApkSha256 = expectedSha256
                        Thread {
                            val ok = apkSha256Matches(file, expectedSha256)
                            runOnUiThread {
                                if (ok) {
                                    verifiedApkPath = file.absolutePath
                                    verifiedApkSha256 = expectedSha256
                                    installApk(file)
                                } else {
                                    file.delete()
                                    toast("安装包校验失败，已删除坏文件，请重新下载")
                                }
                            }
                        }.start()
                    } else if (status == DownloadManager.STATUS_FAILED) {
                        clearPendingApkDownload()
                    }
                } else {
                    clearPendingApkDownload()
                }
            }
        } catch (_: Exception) {
        }
    }

    // 最后兜底：系统下载器不可用时，用旧的 HttpURLConnection 直下（64KB 缓冲）。
    private fun downloadApkLegacy(
        url: String,
        apkFile: String,
        expectedSha256: String,
        progressBar: ProgressBar,
        dialog: AlertDialog?
    ) {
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
                            val buf = ByteArray(65536)
                            while (true) {
                                if (cancelDownload) { error = "已取消下载"; break }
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
                    // v2.24：旧直下兜底同口径校验（本就在后台线程，直接算）；
                    // 不符走下面的 error 分支删包报错、不安装。
                    val downloadedFile = file
                    if (error == null && downloadedFile != null &&
                        !apkSha256Matches(downloadedFile, expectedSha256)
                    ) {
                        error = "安装包校验失败，已删除坏文件，请稍后再试"
                    }
                }
            } catch (e: Exception) {
                error = "下载失败：${e.message}"
            }
            val downloaded = file
            val downloadError = error
            runOnUiThread {
                try { dialog?.dismiss() } catch (_: Exception) {}
                if (downloadError != null) {
                    downloaded?.delete()
                    toast(downloadError)
                } else if (downloaded != null) {
                    verifiedApkPath = downloaded.absolutePath
                    verifiedApkSha256 = expectedSha256
                    installApk(downloaded)
                }
            }
        }.start()
    }

    private fun installApk(file: File) {
        // v2.24 最后一道闸：三条下载完成路径（DownloadManager、旧直下、
        // onResume 挂起续装）都已校验并记下 verified* 才进来，不重复算；
        // 万一有路径没校验过（或文件/期望哈希对不上已校验记录），这里
        // 后台补校验，通过才继续，不符删包报错、绝不调起系统安装。
        val expectedSha256 = pendingApkSha256
        if (expectedSha256.isNotEmpty() &&
            !(verifiedApkPath == file.absolutePath && verifiedApkSha256 == expectedSha256)
        ) {
            Thread {
                val ok = apkSha256Matches(file, expectedSha256)
                runOnUiThread {
                    if (ok) {
                        verifiedApkPath = file.absolutePath
                        verifiedApkSha256 = expectedSha256
                        installApk(file)
                    } else {
                        file.delete()
                        clearPendingApkDownload()
                        toast("安装包校验失败，已删除坏文件，请重新下载")
                    }
                }
            }.start()
            return
        }
        // v2.07 版本闸：调起安装前解析下载包的包名与 versionCode，
        // 必须是本应用且比当前已装版本新才装。镜像/CDN 缓存串到旧包、
        // 或直链指向还没换新的附件时，这里拦下删包报错，绝不装旧版。
        val archiveInfo = try {
            @Suppress("DEPRECATION")
            packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        } catch (_: Exception) {
            null
        }
        val archiveCode = if (archiveInfo == null) -1L
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archiveInfo.longVersionCode
        else @Suppress("DEPRECATION") archiveInfo.versionCode.toLong()
        if (archiveInfo == null || archiveInfo.packageName != packageName ||
            archiveCode <= BuildConfig.VERSION_CODE
        ) {
            file.delete()
            clearPendingApkDownload()
            toast("下载到的不是新版安装包，已删除，请稍后再试")
            return
        }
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

    // v1.67：更新日志按 markdown 渲染成排版卡片，不再直接显示 CHANGELOG.md 源码。
    // 根因：v1.63 起卡片直接 setText(原文），##、**、- 全露在界面上
    // （泰英 2026-12-11 真机截图）。修法：解析后渲染，源码符号绝不进界面；
    // CHANGELOG.md 本身格式不动。渲染规则：
    //  - 按 "## vX.Y — 日期" 切条目；卡片头：版本号 17sp 加粗深色 + 日期 12sp 弱化灰色；
    //  - 每条开头的 **标题（署名，…改；…提出）**：标题留正文加粗，括号里的署名/
    //    提出者备注抽出来，弱化成卡片底部 11sp 小字脚注，不占正文；
    //  - 正文 **粗体** → 加粗、行内 `代码` → 小胶囊（圆角浅底）、"- " 行 → 圆点列表、
    //    空行分段、行距 1.4；没配对的 ** 或 ` 按原文照显，不丢字。
    // 懒加载不变：先 3 条、下拉逐批、底部“已显示 X / 共 Y 条”。
    private class ChangelogEntry(val version: String, val date: String, val body: String)

    private fun parseChangelogEntries(body: String): List<ChangelogEntry> {
        val parts = body.split(Regex("(?m)^(?=## )"))
            .map { it.trim() }
            .filter { it.startsWith("## ") }
        if (parts.isEmpty()) return listOf(ChangelogEntry("", "", body.trim()))
        val headerRe = Regex("""^##\s+(v[\d.]+)\s*[—–-]\s*(\d{4}-\d{2}-\d{2})""")
        return parts.map { part ->
            val firstLineEnd = part.indexOf('\n').let { if (it < 0) part.length else it }
            val firstLine = part.substring(0, firstLineEnd)
            val m = headerRe.find(firstLine)
            val version = m?.groupValues?.getOrNull(1)
                ?: firstLine.removePrefix("## ").trim()
            val date = m?.groupValues?.getOrNull(2) ?: ""
            val rest = if (firstLineEnd < part.length) part.substring(firstLineEnd + 1).trim() else ""
            ChangelogEntry(version, date, rest)
        }
    }

    // 行内 markdown：**粗体**、 `代码`（小胶囊）；其余字符照原样。
    // 粗体配对不许跨反引号：正文里若拿符号举例（如“双星号粗体”写成字面
    // 星号），误配对会把几句话整段加粗还漏掉反引号——这种配对直接跳过、
    // 按原文照显。CHANGELOG 里合法的粗体从不含反引号，合法的代码从不含星号。
    private fun renderChangelogInline(text: String): SpannableStringBuilder {
        val out = SpannableStringBuilder()
        var i = 0
        while (i < text.length) {
            if (text.startsWith("**", i)) {
                var end = text.indexOf("**", i + 2)
                while (end > i + 2 && text.substring(i + 2, end).contains('`')) {
                    end = text.indexOf("**", end + 2)
                }
                if (end > i + 2) {
                    val start = out.length
                    out.append(text.substring(i + 2, end))
                    out.setSpan(StyleSpan(Typeface.BOLD), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end + 2
                    continue
                }
                out.append("**")
                i += 2
                continue
            }
            if (text[i] == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    val start = out.length
                    out.append(text.substring(i + 1, end))
                    out.setSpan(ChangelogCodeSpan(), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end + 1
                    continue
                }
                out.append('`')
                i++
                continue
            }
            out.append(text[i])
            i++
        }
        return out
    }

    // 行内 `代码` 的小胶囊：圆角浅底 + 深色字，按文字宽画圆角矩形。
    private inner class ChangelogCodeSpan : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
            return (paint.measureText(text, start, end) + dp(14)).toInt()
        }

        override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
            val textW = paint.measureText(text, start, end)
            val pad = dp(7).toFloat()
            val rect = RectF(x, (top + dp(2)).toFloat(), x + textW + pad * 2, (bottom - dp(2)).toFloat())
            val oldColor = paint.color
            val oldStyle = paint.style
            paint.color = if (isNightMode()) Color.parseColor("#33240F") else Color.parseColor("#E3EBF7")
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(rect, dp(7).toFloat(), dp(7).toFloat(), paint)
            paint.color = if (isNightMode()) Color.parseColor("#FCD34D") else Color.parseColor("#17457E")
            canvas.drawText(text, start, end, x + pad, y.toFloat(), paint)
            paint.color = oldColor
            paint.style = oldStyle
        }
    }

    // 一条版本一张玻璃小卡：头行（版本号 + 日期）+ 正文段落/圆点列表 + 署名脚注。
    private fun changelogEntryCard(entry: ChangelogEntry): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(if (isNightMode()) Color.parseColor("#D92563EB") else Color.parseColor("#E6FFFFFF"))
                setStroke(dp(1), if (isNightMode()) Color.parseColor("#4093C5FD") else Color.parseColor("#BFFFFFFF"))
            }
        }
        // 头行：版本号大号加粗深色 + 日期小字弱化灰色
        if (entry.version.isNotEmpty()) {
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            head.addView(TextView(this).apply {
                text = entry.version
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(glassTitleColor())
            })
            if (entry.date.isNotEmpty()) {
                head.addView(TextView(this).apply {
                    text = entry.date
                    textSize = 12f
                    setTextColor(glassMutedColor())
                    setPadding(dp(8), dp(3), 0, 0)
                })
            }
            card.addView(head)
        }
        // 正文：先拆开头的 **标题（署名…）**——标题留正文加粗，括号里的署名/
        // 提出者备注抽成底部小字脚注；再按空行分段、"- " 行变圆点列表。
        var rest = entry.body.trim()
        if (rest.startsWith("- ")) rest = rest.substring(2).trim()
        var footnote: String? = null
        var lead: String? = null
        if (rest.startsWith("**")) {
            val end = rest.indexOf("**", 2)
            if (end > 2) {
                lead = rest.substring(2, end)
                rest = rest.substring(end + 2).trim()
            }
        }
        if (lead != null) {
            val open = lead.indexOf('（')
            val close = if (open >= 0) lead.indexOf('）', open) else -1
            if (open >= 0 && close > open) {
                val note = lead.substring(open + 1, close)
                if (note.contains("改") || note.contains("提出") || note.contains("青灵") || note.contains("泰英")) {
                    footnote = note
                    lead = (lead.substring(0, open) + lead.substring(close + 1)).trim()
                }
            }
        }
        var bodyTopGap = if (entry.version.isNotEmpty()) 8 else 0
        fun addBody(content: CharSequence) {
            val tv = TextView(this).apply {
                text = content
                textSize = 13.5f
                setTextColor(glassBodyColor())
                setLineSpacing(0f, 1.4f)
            }
            card.addView(tv, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { if (bodyTopGap > 0) topMargin = dp(bodyTopGap) })
            bodyTopGap = 6
        }
        fun addBullet(content: CharSequence) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(TextView(this).apply {
                text = "•"
                textSize = 13.5f
                setTextColor(glassBodyColor())
                setLineSpacing(0f, 1.4f)
                setPadding(0, 0, dp(8), 0)
            })
            row.addView(TextView(this).apply {
                text = content
                textSize = 13.5f
                setTextColor(glassBodyColor())
                setLineSpacing(0f, 1.4f)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { if (bodyTopGap > 0) topMargin = dp(bodyTopGap) })
            bodyTopGap = 6
        }
        if (!lead.isNullOrEmpty()) addBody(renderChangelogInline("**$lead**"))
        val para = StringBuilder()
        fun flushPara() {
            if (para.isNotEmpty()) {
                addBody(renderChangelogInline(para.toString().trim()))
                para.setLength(0)
            }
        }
        for (raw in rest.split('\n')) {
            val line = raw.trim()
            if (line.isEmpty()) { flushPara(); continue }
            if (line.startsWith("- ")) {
                flushPara()
                addBullet(renderChangelogInline(line.substring(2).trim()))
            } else {
                if (para.isNotEmpty()) para.append(' ')
                para.append(line)
            }
        }
        flushPara()
        if (footnote != null) {
            val ft = TextView(this).apply {
                text = footnote
                textSize = 11f
                setTextColor(glassMutedColor())
                setLineSpacing(0f, 1.3f)
            }
            card.addView(ft, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) })
        }
        return card
    }

    // v1.63 重写：①懒加载——CHANGELOG 按版本条目（## vX.Y）切分，打开只渲染
    // 最近 3 条，往下拉接近底部再逐批加 3 条，需要多少加载多少，不一次全渲染
    // （日志只会越来越长）；底部常驻“已显示 X / 共 Y 条”，关掉重开回到最近 3 条。
    // ②玻璃风格弹窗（showGlassDialog），每条版本一张浅蓝小卡，标题行加粗放大。
    // 拉取链路不变：点开立刻弹窗先显示加载中，在线拉 raw、失败走内置。
    private fun showChangelog() {
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val loading = glassMessage("正在加载更新日志…")
        list.addView(loading)
        val scroll = ScrollView(this).apply {
            addView(list)
            // v1.87：滑动区域四角同圆——之前 ScrollView 没有背景也不裁剪子 View，
            // 列表比视口长时，底部可视边缘是被截断的卡片直边（矩形），只有顶部
            // 首张卡片的圆角看得见；给滑动区一个 18dp 圆角 outline 并裁剪，
            // 上下四角同圆（只裁剪、不加背景、不改卡片样式、不改懒加载）。
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(18).toFloat())
                }
            }
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                minOf(dp(560), (resources.displayMetrics.heightPixels * 0.62).toInt())
            )
        }
        val footer = TextView(this).apply {
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTextColor(glassBodyColor())
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroll)
            addView(
                footer,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            )
        }
        val dialog = showGlassDialog(
            "更新日志", content,
            listOf(GlassButton("关闭", true) { it.dismiss() })
        ) ?: run {
            toast("更新日志打开失败")
            return
        }
        Thread {
            var online = false
            var text = try {
                // v2.20：更新日志同样只走白名单地址（此处为内置直链，
                // 核对不过就当离线、显示内置那份）。
                if (isAllowedRawUrl(CHANGELOG_URL)) {
                    fetchText(
                        CHANGELOG_URL,
                        connectTimeoutMs = 5000,
                        readTimeoutMs = 8000
                    )?.also { online = true }
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
            if (text == null) {
                text = try {
                    assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
                } catch (_: Exception) {
                    null
                }
            }
            val body = text
            val showOffline = !online
            runOnUiThread {
                if (!canShowDialog() || !dialog.isShowing) return@runOnUiThread
                try {
                    list.removeView(loading)
                    if (body == null) {
                        list.addView(glassMessage("更新日志加载失败，请联网后再试。"))
                        footer.text = ""
                        return@runOnUiThread
                    }
                    // 按版本标题切条目，条目内容不截断；标题前的说明文字不算一条
                    val shownEntries = parseChangelogEntries(body)
                    var shownCount = 0
                    fun renderNextBatch() {
                        val end = minOf(shownCount + 3, shownEntries.size)
                        while (shownCount < end) {
                            val card = changelogEntryCard(shownEntries[shownCount])
                            list.addView(
                                card,
                                LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT
                                ).apply { if (shownCount > 0) topMargin = dp(10) }
                            )
                            shownCount++
                        }
                        footer.text = if (shownCount >= shownEntries.size) {
                            "已显示全部 ${shownEntries.size} 条"
                        } else {
                            "已显示 $shownCount / 共 ${shownEntries.size} 条 · 继续往下拉加载更多"
                        }
                    }
                    renderNextBatch()
                    scroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
                        val child = scroll.getChildAt(0) ?: return@setOnScrollChangeListener
                        val nearBottom =
                            scrollY + scroll.height >= child.height - dp(240)
                        if (nearBottom && shownCount < shownEntries.size) {
                            renderNextBatch()
                        }
                    }
                    if (showOffline) {
                        // 标题在玻璃弹窗根布局第一个子 View
                        val root = content.parent as? LinearLayout
                        (root?.getChildAt(0) as? TextView)?.text = "更新日志（内置版，离线）"
                    }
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
    // v1.63 起所有弹窗都走 showGlassDialog（内部先过这一关），弹不出返回 null，
    // 调用处改用 Toast 告诉用户。
    private fun canShowDialog(): Boolean = !isFinishing && !isDestroyed

    override fun onDestroy() {
        // 语音包下载在后台继续落盘，只断开页面回调，别往已销毁的 WebView 发 JS。
        if (::voicePack.isInitialized) voicePack.eventSink = null
        super.onDestroy()
    }
}
