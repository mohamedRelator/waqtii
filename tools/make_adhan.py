#!/usr/bin/env python3
"""Builds the muezzin list: copies audio files from <src_dir> (e.g. adhan/) into <assets>/adhan/N.ext
and writes <assets>/adhan.js. The muezzin's name is taken from the file name.
Usage: make_adhan.py adhan app/src/main/assets"""
import json, os, shutil, sys
src, assets = sys.argv[1], sys.argv[2]
EXT = (".mp3", ".m4a", ".ogg", ".aac", ".wav")
out, dst = [], os.path.join(assets, "adhan")
files = sorted(f for f in os.listdir(src) if f.lower().endswith(EXT)) if os.path.isdir(src) else []
if files: os.makedirs(dst, exist_ok=True)
for i, f in enumerate(files, 1):
    stem = os.path.splitext(f)[0].replace("_", " ").replace("-", " ").strip()
    ext = os.path.splitext(f)[1].lower()
    shutil.copyfile(os.path.join(src, f), os.path.join(dst, "a%02d%s" % (i, ext)))
    out.append({"n": stem, "f": "adhan/a%02d%s" % (i, ext)})
os.makedirs(assets, exist_ok=True)
with open(os.path.join(assets, "adhan.js"), "w", encoding="utf-8") as fh:
    fh.write("window.ADHANS=" + json.dumps(out, ensure_ascii=False, separators=(",", ":")) + ";\n")
print("muezzins:", len(out))
