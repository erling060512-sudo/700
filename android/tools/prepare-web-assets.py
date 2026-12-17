#!/usr/bin/env python3
"""构建前把网页资源组装进 APK 的 assets/。

为什么不在仓库里直接存这几份文件：
GitHub connector 传不了大文件（单次调用的参数上限约 128KB），
800KB 级的 index.html 推不上去，所以它不在 assets 里，
只在构建时现组装（构建产物，不进仓库，见 android/.gitignore）。

用法：
    python3 tools/prepare-web-assets.py        # 在 android/ 目录下运行

组装内容（全部来自本次检出的仓库原文件，保证跟推上去的提交完全一致）：
    ../../index.html    -> app/src/main/assets/index.html
    ../../CHANGELOG.md  -> app/src/main/assets/CHANGELOG.md
    ../../version.json  -> app/src/main/assets/version.txt（只写 webVersion 一行）

v2.25：不再下载/组装 tailwind.js。v2.10 起 Tailwind v3.4.17 预编译
静态 CSS 已内嵌在 index.html 里，页面不引用 cdn.tailwindcss.com，
构建时下载那份 407KB 的 Play CDN 脚本纯属白下、白占 APK 体积。
"""

import json
import sys
from pathlib import Path

ANDROID_DIR = Path(__file__).resolve().parent.parent
REPO_ROOT = ANDROID_DIR.parent
ASSETS_DIR = ANDROID_DIR / "app" / "src" / "main" / "assets"


def main() -> int:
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

    print("网页资源组装完毕。")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
