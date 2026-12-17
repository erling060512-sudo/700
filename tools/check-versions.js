#!/usr/bin/env node
// 专升本700词 · 版本号一致性断言（Node 无依赖，v2.24 新增，青灵）
//
// 用法：node tools/check-versions.js
// 查什么（只读，不改任何文件）：
//   1. 网页三处一致：version.json webVersion = index.html 内嵌 WEB_VERSION
//      = CHANGELOG.md 顶部版本号（与 tools/check-web.js 同口径，这里单列
//      成流水线断言，build-apk 构建前也能跑，不必等网页检查那条线）
//   2. webSha256 与 index.html 实算一致（壳热更新按它校验，写错会拒更新）
//   3. build.gradle versionName/versionCode 与 version.json apk 字段的关系：
//      发布前 apk 字段允许落后于 build.gradle（包内版本号先升、Release
//      发布成功后才在 version.json 宣告，v2.20 起的既有口径），但不许
//      领先——version.json 宣告的包必须已经是构建得出来的；两者
//      versionCode 相等时 versionName 必须相等，反之亦然（同号不同名、
//      同名不同号都是配错）
//   4. apkDownloadUrl 的 tag 必须与 apkVersionName 一致、文件名与
//      apkFileName 一致（App 内更新直链，写错就下不到包；build-apk
//      workflow 里原有同款 python 校验，本脚本是它的超集）
//   5. apkSha256 字段可选（旧配置缺失时壳不校验、走原逻辑）；一旦出现
//      必须是 64 位小写十六进制。注意：脚本只能查格式，查不出哈希与
//      Release 附件是否对应——发布新 APK 时必须把 apkSha256 换成新包
//      的真实哈希（Release 附件 digest），漏换会被壳判校验失败、拒绝安装
// 全部通过退出码 0，任一失败退出码 1 并逐条打印。
"use strict";

const fs = require("fs");
const path = require("path");
const crypto = require("crypto");

const ROOT = path.join(__dirname, "..");
const indexPath = path.join(ROOT, "index.html");
const versionPath = path.join(ROOT, "version.json");
const changelogPath = path.join(ROOT, "CHANGELOG.md");
const gradlePath = path.join(ROOT, "android", "app", "build.gradle");

let passCount = 0;
const failures = [];
function check(name, cond, detail) {
  if (cond) {
    passCount++;
    console.log("  ✓ " + name);
  } else {
    failures.push(name + (detail ? "（" + detail + "）" : ""));
    console.log("  ✗ " + name + (detail ? "（" + detail + "）" : ""));
  }
}
function note(msg) {
  console.log("  · " + msg);
}
// "2.24" 式版本号比较：逐段比数字，返回 -1/0/1；格式不对返回 null
function compareVersion(a, b) {
  const pa = String(a).split(".");
  const pb = String(b).split(".");
  if (!pa.every((x) => /^\d+$/.test(x)) || !pb.every((x) => /^\d+$/.test(x))) return null;
  const len = Math.max(pa.length, pb.length);
  for (let i = 0; i < len; i++) {
    const d = Number(pa[i] || 0) - Number(pb[i] || 0);
    if (d !== 0) return d < 0 ? -1 : 1;
  }
  return 0;
}

const htmlBuf = fs.readFileSync(indexPath);
const html = htmlBuf.toString("utf8");
const changelog = fs.readFileSync(changelogPath, "utf8");
const gradle = fs.readFileSync(gradlePath, "utf8");

let version = null;
try {
  version = JSON.parse(fs.readFileSync(versionPath, "utf8"));
  check("version.json 是合法 JSON", true);
} catch (e) {
  check("version.json 是合法 JSON", false, e.message);
}

// 1. 网页三处一致
console.log("\n[1] 网页版本号三处一致");
const webVersionMatches = [...html.matchAll(/const WEB_VERSION = "([^"]+)"/g)];
check("index.html 内嵌 WEB_VERSION 恰一处", webVersionMatches.length === 1,
  "实际 " + webVersionMatches.length + " 处");
const embedded = webVersionMatches.length ? webVersionMatches[0][1] : null;
const changelogTop = changelog.match(/^## v(\d+\.\d+) —/m);
check("CHANGELOG 顶部有版本号条目", !!changelogTop);
if (version && embedded && changelogTop) {
  check("三处版本号一致（WEB_VERSION / version.json / CHANGELOG 顶部 = v" + embedded + "）",
    version.webVersion === embedded && changelogTop[1] === embedded,
    "WEB_VERSION=" + embedded + " version.json=" + version.webVersion +
    " CHANGELOG=" + changelogTop[1]);
}

// 2. 网页指纹
console.log("\n[2] 网页指纹");
if (version) {
  const sha = crypto.createHash("sha256").update(htmlBuf).digest("hex");
  check("webSha256 与 index.html 实算一致", version.webSha256 === sha,
    "配置 " + version.webSha256 + " 实算 " + sha);
}

// 3. build.gradle 与 apk 字段关系
console.log("\n[3] build.gradle 与 version.json apk 字段");
const gradleNameMatches = [...gradle.matchAll(/^\s*versionName\s+"([^"]+)"/gm)];
const gradleCodeMatches = [...gradle.matchAll(/^\s*versionCode\s+(\d+)\s*$/gm)];
check("build.gradle versionName 恰一处", gradleNameMatches.length === 1,
  "实际 " + gradleNameMatches.length + " 处");
check("build.gradle versionCode 恰一处", gradleCodeMatches.length === 1,
  "实际 " + gradleCodeMatches.length + " 处");
const gradleName = gradleNameMatches.length ? gradleNameMatches[0][1] : null;
const gradleCode = gradleCodeMatches.length ? Number(gradleCodeMatches[0][1]) : null;
if (gradleName) {
  check("build.gradle versionName 格式为数字版本号", compareVersion(gradleName, gradleName) === 0,
    gradleName);
}
if (version) {
  check("apk 字段齐全（apkVersionName/apkVersionCode/apkDownloadUrl/apkFileName）",
    typeof version.apkVersionName === "string" && version.apkVersionName.length > 0 &&
    Number.isInteger(version.apkVersionCode) && version.apkVersionCode > 0 &&
    typeof version.apkDownloadUrl === "string" && version.apkDownloadUrl.length > 0 &&
    typeof version.apkFileName === "string" && version.apkFileName.length > 0);
}
if (version && gradleName && gradleCode !== null &&
    typeof version.apkVersionName === "string" && Number.isInteger(version.apkVersionCode)) {
  const nameCmp = compareVersion(version.apkVersionName, gradleName);
  check("apkVersionName 格式为数字版本号", nameCmp !== null, version.apkVersionName);
  if (nameCmp !== null) {
    // 发布前允许落后（包内先升、宣告后补），不许领先于构建得出的版本
    check("apk 字段不领先于 build.gradle（可落后待发布，不可超前宣告）",
      version.apkVersionCode <= gradleCode && nameCmp <= 0,
      "version.json apk=" + version.apkVersionName + "/" + version.apkVersionCode +
      " build.gradle=" + gradleName + "/" + gradleCode);
    check("versionCode 相等时 versionName 相等（同号不同名是配错）",
      version.apkVersionCode !== gradleCode || version.apkVersionName === gradleName,
      "version.json apk=" + version.apkVersionName + "/" + version.apkVersionCode +
      " build.gradle=" + gradleName + "/" + gradleCode);
    check("versionName 相等时 versionCode 相等（同名不同号是配错）",
      version.apkVersionName !== gradleName || version.apkVersionCode === gradleCode,
      "version.json apk=" + version.apkVersionName + "/" + version.apkVersionCode +
      " build.gradle=" + gradleName + "/" + gradleCode);
    if (version.apkVersionCode < gradleCode) {
      note("APK " + gradleName + "/" + gradleCode + " 已在 build.gradle 就绪、" +
        "version.json 仍宣告 " + version.apkVersionName + "/" + version.apkVersionCode +
        "（待 Release 发布成功后宣告，属既有口径）");
    } else {
      note("version.json 宣告的 APK 与 build.gradle 一致（" + gradleName + "/" + gradleCode + "）");
    }
  }
}

// 4. 下载直链 tag / 文件名
console.log("\n[4] APK 下载直链");
if (version && typeof version.apkVersionName === "string") {
  const want = "https://github.com/erling060512-sudo/700/releases/download/apk-v" +
    version.apkVersionName + "/" + (version.apkFileName || "ZSB700.apk");
  check("apkDownloadUrl 的 tag 与 apkVersionName 一致、文件名与 apkFileName 一致",
    version.apkDownloadUrl === want,
    "期望 " + want + " 实际 " + version.apkDownloadUrl);
}

// 5. apkSha256 格式（可选字段）
console.log("\n[5] APK 指纹字段");
if (version) {
  if (version.apkSha256 === undefined || version.apkSha256 === "") {
    note("version.json 未带 apkSha256：壳下载 APK 后不校验指纹、走原逻辑" +
      "（发布新 APK 时应补上新包真实哈希）");
    check("apkSha256 缺失时按可选口径放行", true);
  } else {
    check("apkSha256 为 64 位小写十六进制",
      typeof version.apkSha256 === "string" && /^[0-9a-f]{64}$/.test(version.apkSha256),
      String(version.apkSha256));
    note("apkSha256 须与 apkDownloadUrl 指向的 Release 附件哈希对应" +
      "（脚本只查格式；发布新 APK 时必须同步换成新包哈希）");
  }
}

console.log("\n结果：" + passCount + " 项通过，" + failures.length + " 项失败");
if (failures.length) {
  failures.forEach((f) => console.log("  失败：" + f));
  process.exit(1);
}
console.log("全部通过 ✓");
