# 专升本700词 · 安卓 APK（android/）

原生 WebView 壳 + 离线内置网页 + 应用内更新。入口在
`app/src/main/java/com/taiying/zsb700/MainActivity.kt`，注释里写了完整设计。

## 结构

- `app/src/main/assets/` —— 构建时由 `tools/prepare-web-assets.py` 组装（构建产物，不进仓库）：
  `index.html`（取自仓库根目录最新版，离线打开就加载它；样式是 Tailwind v3.4.17
  预编译静态 CSS 内嵌在页面里，不再组装/下载 tailwind.js）、
  `version.txt`（内置网页的版本号，来自 `version.json` 的 `webVersion`）、
  `CHANGELOG.md`（内置更新日志，离线时“更新日志”按钮显示它）。
  组装用的是本次检出的仓库原文件，所以 APK 里的网页跟推上去的提交完全一致。
  根目录那份 `index.html` 改了、发了新版网页后，下次构建自动带上新的，不用手动拷。
- `tools/generate-icons.py` —— 构建前从仓库根目录 `app-icon.webp.b64` 生成 launcher icon（空间的日历图标）。
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` —— 自适应图标壳，前景是日历图、背景是浅蓝灰（`colors.xml` 里的 `ic_launcher_background`）。

## 构建与发布（GitHub Actions 为准，本地可编 debug）

正式 APK 由 GitHub Actions 构建发布（`.github/workflows/build-apk.yml`）：
push 到 main 改了 `android/` 等路径只构建不发 Release；push tag `apk-v*`
或手动触发勾选 `publish_release` 才发 Release。固定签名（v1.64 起同一把
钥匙）：加密 keystore 在 `android/signing/keystore.enc.b64`，密码只走
Actions secret `ZSB700_KEYSTORE_PASSWORD`，不进仓库明文。

本地构建（调试用，无签名环境变量时只出 debug 包）：

前提（只第一次要）：装 JDK 17（`sudo apt-get install -y openjdk-17-jdk`）和
Android SDK（cmdline-tools，装 platform-tools、platforms;android-34、
build-tools;34.0.0），设好 `ANDROID_HOME`（指向 SDK 目录，如 `~/Android/sdk`）。

```bash
pip install pillow   # 只第一次要，生成图标用
cd android
gradle :app:assembleDebug   # 本地装的 Gradle 8.7；仓库里只有 wrapper 配置，没有 gradlew 脚本
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

Gradle 8.7 + JDK 17 + AGP 8.5.2，minSdk 24（Android 7.0）、targetSdk 34。
`gradle/wrapper/gradle-wrapper.properties` 已备好，CI 里用 `gradle/actions/setup-gradle` 直接装 Gradle 8.7，不依赖 wrapper jar。

## 发版（APK 新版）

顺序不能反（v1.65 教训：先宣告后发包，App 会反复下载旧包）：

1. 壳代码改动时 `app/build.gradle` 里 `versionCode +1`、`versionName` 改成
   新版本号；`CHANGELOG.md` 按格式加条目（署名按规矩来）。此时
   `version.json` 的 apk 字段先不动，App 不会提前提示新 APK。
2. push tag `apk-v<versionName>`（或手动触发 workflow 勾选
   `publish_release`），Actions 用固定签名构建并发布 Release，附件名固定
   `ZSB700.apk`（不要改名，直链靠它）。
3. Release 的 `ZSB700.apk` 真实存在后，再把 `version.json` 的
   `apkVersionName` / `apkVersionCode` / `apkDownloadUrl` 升到新版，并把
   `apkSha256` 换成新包的真实哈希（Release 附件 digest）——漏换新壳会把
   正版包判校验失败、删包拒绝安装。直链是具体 tag 的
   `https://github.com/erling060512-sudo/700/releases/download/apk-v<版本>/ZSB700.apk`，
   不走 latest/download。
4. 推送前本地跑 `node tools/check-web.js` 与 `node tools/check-versions.js`。

注意：`index.html` 太大，GitHub connector 的单次调用传不上去，所以它不直接
进 assets，构建时 `prepare-web-assets.py` 从仓库根目录原文件现组装；
本地构建前确认检出是最新的，否则打进去的是旧版网页。

## 网页内容更新（不用重装 APK）

只改网页（`index.html` / `CHANGELOG.md`）时，不用动 APK：

1. `index.html` 内嵌 `WEB_VERSION`、`CHANGELOG.md` 顶部条目、
   `version.json` 的 `webVersion` 三处同升新版本号，并重算
   `version.json` 的 `webSha256`（新版 `index.html` 的 SHA-256）。
2. 本地跑 `node tools/check-web.js` 与 `node tools/check-versions.js` 全绿再推。
3. 推到 main 后，App 里点“检查更新”就会提示下载新版网页（地址白名单 +
   指纹校验 + 原子替换 + 上一版回退），下次打开就是新版。
4. 下次发 APK 时构建自动把最新 `index.html` 组装进 `assets/`、
   `version.txt` 取 `version.json` 的 `webVersion`，不用手动拷。

## 更新接口（直链，不走 GitHub API）

App 端查更新、拉包、拉日志全走静态文件直链，不怕拉多了被限流：

- 查新版：`version.json`，Pages → raw → jsDelivr 三选一
  - `https://erling060512-sudo.github.io/700/version.json`
  - `https://raw.githubusercontent.com/erling060512-sudo/700/main/version.json`
  - `https://cdn.jsdelivr.net/gh/erling060512-sudo/700@main/version.json`
- 下 APK：`version.json` 的 `apkDownloadUrl`（具体 tag 直链
  `https://github.com/erling060512-sudo/700/releases/download/apk-v<版本>/ZSB700.apk`，
  GitHub 直链 + gh-proxy 镜像探测选快，下载完按 `apkSha256` 校验）
- 语音资源包：`version.json` 的 `voicePack.url`（整包 zip，SHA-256 校验后导入）
- 下网页：`https://raw.githubusercontent.com/erling060512-sudo/700/main/index.html`
- 更新日志：`https://raw.githubusercontent.com/erling060512-sudo/700/main/CHANGELOG.md`

App 代码里不要出现 GitHub API 的地址。

## 图标

图标沿用空间的日历图标（蓝顶白底、灰色数字 12，呼应 26 天打卡计划）。
来源文件是空间的 `icon.webp`，仓库里以 base64 文本存在根目录 `app-icon.webp.b64`
（push 传不了二进制，所以不直接存 .webp/.png，构建时 `generate-icons.py` 现解现转）。
要换图标：替换 `app-icon.webp.b64`（`base64 -w 76 新图标.webp > app-icon.webp.b64`），重新构建即可。
