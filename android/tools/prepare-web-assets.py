#!/usr/bin/env python3
"""构建前把网页资源组装进 APK 的 assets/。

为什么不在仓库里直接存这几份文件：
GitHub connector 传不了大文件（单次调用的参数上限约 128KB），
569KB 的 index.html 和 407KB 的 tailwind.js 推不上去，
所以它们不在仓库里，只在构建时现组装（构建产物，不进仓库，见 android/.gitignore）。

用法：
    python3 tools/prepare-web-assets.py        # 在 android/ 目录下运行
    python3 tools/prepare-web-assets.py --offline   # 已有 tailwind.js 时跳过下载

组装内容（全部来自本次检出的仓库原文件，保证跟推上去的提交完全一致）：
    ../../index.html        -> app/src/main/assets/index.html
    ../../CHANGELOG.md      -> app/src/main/assets/CHANGELOG.md
    ../../version.json      -> app/src/main/assets/version.txt（只写 webVersion 一行）
    https://cdn.tailwindcss.com -> app/src/main/assets/tailwind.js
        （Tailwind Play CDN 脚本的本地副本；WebView 拦截 cdn.tailwindcss.com 的请求、
         用这份本地脚本返回，离线时页面样式照常。index.html 本身一字未改。
         只有这份要联网下载一次；本地已有就不再重复下。）
"""

import argparse
import json
import sys
import urllib.request
from pathlib import Path

ANDROID_DIR = Path(__file__).resolve().parent.parent
REPO_ROOT = ANDROID_DIR.parent
ASSETS_DIR = ANDROID_DIR / "app" / "src" / "main" / "assets"
TAILWIND_URL = "https://cdn.tailwindcss.com"


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--offline", action="store_true")
    args = ap.parse_args()

    index_src = REPO_ROOT / "index.html"
    changelog_src = REPO_ROOT / "CHANGELOG.md"
    version_src = REPO_ROOT / "version.json"
    for p in (index_src, changelog_src, version_src):
        if not p.exists():
            print(f"找不到：{p}（请确认是在仓库检出里构建）", file=sys.stderr)
            return 1

    ASSETS_DIR.mkdir(parents=True, exist_ok=True)

    index_bytes = index_src.read_bytes()
    if b"zsb700_progress_schema_v3" not in index_bytes:
        print("index.html 里没找到 zsb700_progress_schema_v3，拒绝组装", file=sys.stderr)
        return 1
    (ASSETS_DIR / "index.html").write_bytes(index_bytes)
    print(f"  assets/index.html（{len(index_bytes)} 字节，来自仓库根目录）")

    changelog_bytes = changelog_src.read_bytes()
    (ASSETS_DIR / "CHANGELOG.md").write_bytes(changelog_bytes)
    print(f"  assets/CHANGELOG.md（{len(changelog_bytes)} 字节，来自仓库根目录）")

    web_version = json.loads(version_src.read_text(encoding="utf-8"))["webVersion"]
    (ASSETS_DIR / "version.txt").write_text(f"{web_version}\n", encoding="utf-8")
    print(f"  assets/version.txt（内置网页版本：{web_version}，来自 version.json）")

    tailwind_dst = ASSETS_DIR / "tailwind.js"
    if tailwind_dst.exists():
        print(f"  assets/tailwind.js 已有（{tailwind_dst.stat().st_size} 字节），跳过下载")
    elif args.offline:
        print("  离线模式且没有 tailwind.js：样式会走在线 CDN，离线打开将没有 Tailwind 样式", file=sys.stderr)
        return 1
    else:
        req = urllib.request.Request(TAILWIND_URL, headers={"User-Agent": "ZSB700-Android-Build"})
        with urllib.request.urlopen(req, timeout=60) as resp:
            data = resp.read()
        if b"tailwind" not in data.lower() or len(data) < 100_000:
            print("下载的 tailwind.js 看起来不对，拒绝组装", file=sys.stderr)
            return 1
        tailwind_dst.write_bytes(data)
        print(f"  assets/tailwind.js（{len(data)} 字节，来自 {TAILWIND_URL}）")

    print("网页资源组装完毕。")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
