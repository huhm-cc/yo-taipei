#!/usr/bin/env python3
"""
下載 Noto Sans KR（SIL OFL 1.1）並子集化，只給網頁版求助卡的韓文使用（主字型是俐方體 11 號）。
Android 版使用系統字型，不需要這些檔案，但 Compose 資源需要在建置時存在。

輸出：composeApp/src/commonMain/composeResources/font/
  noto_sans_tc_regular.otf / noto_sans_tc_medium.otf：常用繁中（Big5 常用字）＋專案內所有用到的字＋假名
  noto_sans_kr_regular.otf：只含求助卡用到的韓文
用法：pip install fonttools && python3 scripts/fetch-fonts.py
"""
import os
import pathlib
import re
import sys
import time
import urllib.request

from fontTools import subset
from fontTools.ttLib import TTFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "composeApp/src/commonMain/composeResources/font"
CACHE = pathlib.Path(os.environ.get("FONT_CACHE", "/tmp/yotaipei-fonts"))
BASE = "https://github.com/notofonts/noto-cjk/raw/main/Sans/SubsetOTF"
SOURCES = {
    "tc_regular": f"{BASE}/TC/NotoSansTC-Regular.otf",
    "tc_medium": f"{BASE}/TC/NotoSansTC-Medium.otf",
    "kr_regular": f"{BASE}/KR/NotoSansKR-Regular.otf",
}


def download(name: str, url: str) -> pathlib.Path:
    CACHE.mkdir(parents=True, exist_ok=True)
    path = CACHE / f"{name}.otf"
    if path.exists() and path.stat().st_size > 1_000_000:
        return path
    print(f"下載 {url}")
    # 下載站偶爾會忙線（503），多試幾次，並輪流用 jsDelivr 上的同一個檔案
    mirror = url.replace("https://github.com/notofonts/noto-cjk/raw/main/", "https://cdn.jsdelivr.net/gh/notofonts/noto-cjk@main/")
    for i in range(8):
        try:
            req = urllib.request.Request(url if i % 2 == 0 else mirror, headers={"User-Agent": "yotaipei-build"})
            with urllib.request.urlopen(req, timeout=180) as r:
                data = r.read()
            if len(data) <= 1_000_000:
                raise OSError(f"檔案太小（{len(data)} bytes）")
            path.write_bytes(data)
            return path
        except OSError as e:
            if i == 7:
                raise
            print(f"  失敗：{e}，稍後再試")
            time.sleep(5 * (i + 1))
    return path


def project_chars() -> set:
    chars = set()
    patterns = ["composeApp/src/**/*.kt", "backend/src/**/*.js", "database/seed.sql"]
    for pat in patterns:
        for p in ROOT.glob(pat):
            try:
                chars.update(p.read_text(encoding="utf-8"))
            except Exception:
                pass
    return chars


def big5_common() -> set:
    out = set()
    for cp in range(0x4E00, 0xA000):
        ch = chr(cp)
        try:
            b = ch.encode("big5")
        except UnicodeEncodeError:
            continue
        if len(b) == 2 and 0xA440 <= int.from_bytes(b, "big") <= 0xC67E:
            out.add(ch)
    return out


def ranges(*pairs) -> set:
    s = set()
    for a, b in pairs:
        s.update(chr(c) for c in range(a, b + 1))
    return s


def make_subset(src: pathlib.Path, dst: pathlib.Path, text: set):
    font = TTFont(str(src))
    cmap = font.getBestCmap()
    unicodes = sorted(ord(c) for c in text if ord(c) in cmap)
    opts = subset.Options()
    opts.layout_features = ["*"]
    opts.name_IDs = ["*"]
    opts.notdef_outline = True
    opts.hinting = False
    opts.desubroutinize = False
    sub = subset.Subsetter(opts)
    sub.populate(unicodes=unicodes)
    sub.subset(font)
    dst.parent.mkdir(parents=True, exist_ok=True)
    font.save(str(dst))
    print(f"{dst.name}: {len(unicodes)} 字, {dst.stat().st_size // 1024} KB")


def main():
    base = ranges((0x20, 0x7E), (0xA0, 0x17F), (0x2000, 0x206F), (0x2100, 0x21FF), (0x2460, 0x24FF),
                  (0x25A0, 0x25FF), (0x3000, 0x303F), (0x3040, 0x30FF), (0x3100, 0x312F), (0xFF00, 0xFFEF))
    guides = (ROOT / "backend/src/guides.js").read_text(encoding="utf-8")
    ko = set("".join(re.findall(r"ko: '([^']*)'", guides))) | set("한국어")
    make_subset(download("kr_regular", SOURCES["kr_regular"]), OUT / "noto_sans_kr_regular.otf", ranges((0x20, 0x7E)) | ko)


if __name__ == "__main__":
    sys.exit(main())
