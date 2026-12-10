# 专升本700词 · 网课配套背单词系统（零基础26天通关版）

# Zhuan Sheng Ben 700 Words — Online Course Vocabulary System (26-Day Zero-Basis Edition)

> 仓库名：**700** ｜ English name: **ZSB 700 Words**
>
> 在线使用：**https://erling060512-sudo.github.io/700/** （点击进入直接用）
>
> 安卓 APK：**[Releases 下载 ZSB700.apk](https://github.com/erling060512-sudo/700/releases/latest/download/ZSB700.apk)**（直链，点开就下；去 [Releases 页](https://github.com/erling060512-sudo/700/releases)也能下）
>
> 更新日志：**[CHANGELOG.md](CHANGELOG.md)**（每次改动都记在这里）
>
> 专升本网课配套的背单词系统，面向零基础考生，按《统招专升本高频词汇》编排，**700** 词、26 天通关。

## 数据说明

页面标题为 **700** 词，当前文件内嵌词条实测为 **813 条**：529 条 PDF 编号词（A-1 至 W-13，字母 A–W，无重复），另加 284 条 PDF 相关词（原只在派生文字里出现，如 abroad、board、broad）；每条含单词、音标、词性、中文释义、考纲短语和派生/辨析备注。2026-12-05 先按 PDF 原词表补齐 35 条（原 494 条），再把派生文字里的相关词收成独立词条；标题“700 词”仍是原 PDF 自称，PDF 实际也只有 529 条。

## 包含什么

- **1. 零基础背词法**：每天三段——课前 10 分钟听读混眼熟、课中盯住考纲加粗短语、午休/睡前测验；第一轮目标是“听到发音、看到英文，5 秒内反应出中文意思”，不强调抄写拼写。
- **2. 26 天打卡计划**：26 天任务表，覆盖 PDF 词表 A 至 W 全部章节，支持全部/未完成/已完成筛选，每日可直接进入背诵或测验。
- **3. 发音闪卡背诵**：按天、未掌握、已掌握筛选，支持搜索（单词、编号如 A-12、中文意思、短语）；遮中文盲测、美音/英音切换、顺序连读（只读单词 / 单词+短语）。
- **4. 反应力测验**：5 秒（推荐）/ 4 秒（提速）/ 不限时；可测全部词库、顽固生词本、高频易错词，或指定某一天的词。
- **5. 顽固生词本**：错题专项连读与 4 秒/5 秒反应测验，按错误次数或字母排序，答对可移出。

## 用法

1. 打开 `index.html`，按 26 天打卡计划每天完成当日任务。
2. 背诵用闪卡模块，听发音、遮中文自测；测验用反应力测验模块检验当日掌握度。
3. 记不住的词自动进入顽固生词本，单独连读和测验直到清零。

进度保存在浏览器本地（localStorage，key 为 `zsb700_progress_schema_v3`）。换设备或换浏览器时，用页面内的“备份/导入”导出 JSON 进度文件或复制一键存档码（`ZSB700_` 开头）迁移；导入支持智能合并（保留现有进度并叠加）或完全覆盖。

## 技术

- 单文件 HTML + Tailwind CDN，有道在线真人语音发音。
- 需要联网加载样式与发音接口。

## 安卓 APK 下载安装

App 是原生 WebView 壳 + 离线内置网页（当前内置 v1.58 网页），源码在 `android/`。

**下载：** 去 [Releases 页](https://github.com/erling060512-sudo/700/releases)下载 `ZSB700.apk`，或点直链 [releases/latest/download/ZSB700.apk](https://github.com/erling060512-sudo/700/releases/latest/download/ZSB700.apk) 直接下。每次构建的产物也在 Actions 的 `ZSB700-apk` 里（要登录 GitHub 才能下）。

**安装：** Android 7.0 以上就行；打开 APK → 允许“安装未知应用” → 安装。APK 是 debug 签名，可直接安装，不是应用商店版。图标沿用空间的日历图标（蓝顶白底、灰色数字 12，呼应 26 天打卡计划）。

**离线也能用：** 内置了 v1.58 网页，离线打开直接就是完整页面；样式走内置的 Tailwind 脚本，不会裸奔；发音离线时走页面已有的本地语音兜底，在线时走有道真人声。

**App 里两个按钮：**

- **检查更新**（在线时点）：分两种，都不用去应用商店。
  - 网页内容更新：从 GitHub 拉最新 `index.html`，下载后下次打开就是新版，不用重装 APK；更新前 App 会先把学习进度读出来，换页后补写回去，进度不丢。
  - APK 包体更新：从 Releases 拉最新 `ZSB700.apk`，下载后调起系统安装。
  - 没新版就提示已是最新。
- **更新日志**：显示各版本改了什么，在线拉最新的 `CHANGELOG.md`，离线显示内置的那份。

**更新走直链，不怕限流：** 查新版读仓库根目录的 `version.json`（Pages → raw → jsDelivr 三选一），下 APK 走 `releases/latest/download/ZSB700.apk` 直链，下网页走 raw 直链，都不走 GitHub API，拉多少次都不会报限流。

**进度存在哪：** 存在 App 本地（WebView 的 localStorage，key 与浏览器版相同，都是 `zsb700_progress_schema_v3`）。App 内进度与浏览器不互通，换设备用页面内的“备份/导入”导出 JSON 或复制存档码迁移；卸载或清除 App 数据会丢进度，先备份。

**更新办法：** 网页更新不用重装 APK，App 内点“检查更新”就行；APK 本身有新版时，去 Releases 下新的，或在 App 内更新。

## 作者

TaiYing
