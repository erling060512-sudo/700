# 专升本700词 · 网课配套背单词系统（零基础26天通关版）

# Zhuan Sheng Ben 700 Words — Online Course Vocabulary System (26-Day Zero-Basis Edition)

> 仓库名：**700** ｜ English name: **ZSB 700 Words**
>
> 在线使用：**https://erling060512-sudo.github.io/700/** （点击进入直接用）
>
> 安卓 APK：**[Releases 下载 ZSB700.apk](https://github.com/erling060512-sudo/700/releases/download/apk-v2.01/ZSB700.apk)**（当前已发布 v2.01 直链，点开就下；去 [Releases 页](https://github.com/erling060512-sudo/700/releases)也能下）
>
> 更新日志：**[CHANGELOG.md](CHANGELOG.md)**（每次改动都记在这里）
>
> 专升本网课配套的背单词系统，面向零基础考生，按《统招专升本高频词汇》编排，**700** 词、26 天通关。

## 数据说明

页面标题为 **700** 词，当前文件内嵌词条实测为 **813 条**：529 条 PDF 编号词（A-1 至 W-13，字母 A–W，无重复），另加 284 条 PDF 相关词（原只在派生文字里出现，如 abroad、board、broad）；每条含单词、音标、词性、中文释义、考纲短语和派生/辨析备注。2026-12-05 先按 PDF 原词表补齐 35 条（原 494 条），再把派生文字里的相关词收成独立词条；标题“700 词”仍是原 PDF 自称，PDF 实际也只有 529 条。

## 包含什么

- **1. 零基础背词法**：每天三段——课前 10 分钟听读混眼熟、课中盯住考纲加粗短语、午休/睡前测验；第一轮目标是“听到发音、看到英文，5 秒内反应出中文意思”，不强调抄写拼写。
- **2. 26 天打卡计划**：26 天任务表，覆盖 PDF 词表 A 至 W 全部章节，支持全部/未完成/已完成筛选，每日可直接进入背诵或测验。
- **3. 发音闪卡背诵**：按天、未掌握、已掌握筛选，支持搜索（单词、编号如 A-12、中文意思、短语）；遮中文盲测、美音/英音切换、顺序连读（读 1 遍 / 读 3 遍）。
- **4. 反应力测验**：英选中 / 中选英两种模式；5 秒（推荐）/ 4 秒（提速）/ 不限时；可测全部词库、错题本主栏、已攻克错题、高频错词、每日错题，或指定某一天的词，可多选合并。
- **5. 错题本**：主栏（未攻克）/ 已掌握两栏，错题专项连读与反应测验，按错误次数或字母排序，答对可移出。

## 用法

1. 打开 `index.html`，按 26 天打卡计划每天完成当日任务。
2. 背诵用闪卡模块，听发音、遮中文自测；测验用反应力测验模块检验当日掌握度。
3. 记不住的词自动进入错题本主栏，单独连读和测验直到清零。

进度保存在浏览器本地（localStorage，key 为 `zsb700_progress_schema_v3`）。换设备或换浏览器时，用页面内的“备份/导入”导出 JSON 进度文件或复制一键存档码（`ZSB700_` 开头）迁移；导入支持智能合并（保留现有进度并叠加）或完全覆盖。

## 技术

- 单文件 HTML（`index.html`），无构建步骤，打开即用；进度存浏览器/App 本地。
- 样式是 Tailwind v3.4.17 **预编译静态 CSS 内嵌**在页面里（v2.10 起），不依赖
  Tailwind CDN 或任何外网样式，离线打开样式照常。生成配置与方法见下方「样式预编译」。
- 发音：本地语音资源包优先（装了就离线播），在线时有道真人声优先、百度合成
  与本地机器声兜底。语音资源包在 App/页面内下载导入（整包 zip，SHA-256 校验，
  当前 v1.1、约 75MB），装好后发音不依赖网络。
- 自动检查：`node tools/check-web.js`（脚本语法、词库结构、存档旧格式兼容、
  版本号三处一致、网页指纹）与 `node tools/check-versions.js`（版本号一致性断言），
  改网页/版本后推送前本地先跑。

## 样式预编译

内嵌 CSS 在 `index.html` 的 `<style id="tw-static">` 里。改了类名、需要新工具类时
重新生成（版本锁 3.4.17，换大版本会变样）：

```bash
npx -y tailwindcss@3.4.17 -i tailwind-input.css -o /tmp/tw-out.css --minify
```

配置是仓库根目录的 `tailwind.config.js`（content 指向 `index.html`，无自定义主题/
插件），输入是 `tailwind-input.css`。生成后把输出整段替换 `<style id="tw-static">`
的内容，再跑上面两个检查脚本。新写的工具类若不在内嵌 CSS 里不会生效——要么重新
生成，要么写自定义 CSS。

## 版本口径

- 网页与 APK 是两条版本线：网页更新走热更新（不用重装 APK），一般更新只升网页版；
  只有安卓壳代码变了才打新 APK。
- 当前网页 **v2.25**；已发布 APK **v2.01**（`version.json` 的 apk 字段），
  壳代码已升到 **v2.06**（含 v2.20–v2.25 的壳改动），待 Release 发布成功后
  才在 `version.json` 宣告——宣告前 App 不会提示新 APK，现有 App 先热更新网页。
- `version.json` 是更新配置：`webVersion`/`webSha256`（网页版与指纹）、
  `apkVersionName`/`apkVersionCode`/`apkDownloadUrl`/`apkSha256`（已发布 APK
  与其真实指纹）、`voicePack`（语音资源包地址/版本/指纹）。

## 安卓 APK 下载安装

App 是原生 WebView 壳 + 离线内置网页（构建时取仓库根目录最新 `index.html` 内置），源码在 `android/`。全屏沉浸模式：没有单独的原生顶栏，打开先是启动页（日历图标 + 专升本700词 + 加载转圈），首屏画出来就淡入，不白屏；顶栏贴到屏幕最顶，真全屏隐藏系统状态栏/导航栏（边缘上滑可临时唤出）。

**下载：** 去 [Releases 页](https://github.com/erling060512-sudo/700/releases)下载 `ZSB700.apk`。APK 由 GitHub Actions 构建发布（`.github/workflows/build-apk.yml`，push tag `apk-v*` 或手动勾选发布），固定签名（v1.64 起同一把钥匙，加密 keystore 在 `android/signing/`，密码只走 Actions secret），应用内更新可覆盖安装，不用卸载。

**安装：** Android 7.0 以上就行；打开 APK → 允许“安装未知应用” → 安装。固定发布签名，不是应用商店版；v1.63 及更早是每版不同的临时签名，从那些版本升级要先备份存档、卸载旧版再装，之后覆盖安装即可。图标是日历图标（蓝顶白底、灰色数字 12，呼应 26 天打卡计划）。

**离线也能用：** 内置网页离线打开直接就是完整页面；样式预编译内嵌，不依赖外网；发音装了语音资源包就离线播，没装时在线走有道真人声、离线走本地机器声兜底。

**App 里三个入口（都在网页自己的顶栏里，跟“备份/导入”按钮一个样式，顶栏收起来就跟着收起来）：**

- **检查更新**（在线时点）：分两种，都不用去应用商店。
  - 网页内容更新（热更新）：从 GitHub 拉最新 `index.html`，地址只认本仓库 raw 直链白名单、下载后按 `version.json` 的 `webSha256` 校验指纹、原子替换并保留上一版可回退，下次打开就是新版，不用重装 APK，进度不丢。
  - APK 包体更新：按 `version.json` 的直链（GitHub 直链 + gh-proxy 镜像探测选快）下载 `ZSB700.apk`，下载完按 `apkSha256` 校验指纹才调起系统安装。
  - 没新版就提示已是最新。
- **更新日志**：显示各版本改了什么，在线拉最新的 `CHANGELOG.md`，离线显示内置的那份。
- **关于**：显示网页和 APK 的版本号、作者和项目地址。

**更新走直链，不怕限流：** 查新版读仓库根目录的 `version.json`（Pages → raw → jsDelivr 三选一），下 APK 走 `version.json` 里具体 tag 的直链（`releases/download/apk-v<版本>/ZSB700.apk`，不再走 latest/download），下网页走 raw 直链，都不走 GitHub API，拉多少次都不会报限流。

**进度存在哪：** 存在 App 本地（WebView 的 localStorage，key 与浏览器版相同，都是 `zsb700_progress_schema_v3`）。App 内进度与浏览器不互通，换设备用页面内的“备份/导入”导出 JSON 或复制存档码迁移；卸载或清除 App 数据会丢进度，先备份。

**更新办法：** 网页更新不用重装 APK，App 内点“检查更新”就行；APK 本身有新版时，去 Releases 下新的，或在 App 内更新。

## 作者

TaiYing
