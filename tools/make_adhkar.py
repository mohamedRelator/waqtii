#!/usr/bin/env python3
"""Converts an adhkar JSON file (e.g. rn0x/Adhkar-json adhkar.json) into adhkar.js for the app.
Texts are copied verbatim. Usage: make_adhkar.py adhkar.json adhkar.js"""
import json, sys
src, dst = sys.argv[1], sys.argv[2]
data = json.load(open(src, encoding="utf-8"))
if isinstance(data, dict):
    lists = [v for v in data.values() if isinstance(v, list)]
    assert lists, "no list of categories found"
    data = max(lists, key=len)
pick = lambda d, ks, default="": next((d[k] for k in ks if k in d and d[k] not in (None, "")), default)
out = []
for c in data:
    name = str(pick(c, ["category", "name", "title", "cat"])).strip()
    raw = pick(c, ["array", "items", "content", "adhkar", "list"], [])
    items = []
    for it in raw:
        if isinstance(it, str): it = {"text": it}
        text = str(pick(it, ["text", "content", "zekr", "zikr", "dhikr", "arabic"])).strip()
        if not text or text.lower() == "stop": continue
        try: cnt = max(1, int(float(pick(it, ["count", "repeat", "number", "times"], 1))))
        except (TypeError, ValueError): cnt = 1
        items.append({"text": text, "count": cnt})
    if name and items: out.append({"name": name, "items": items})
assert out, "no adhkar categories parsed"
with open(dst, "w", encoding="utf-8") as f:
    f.write("window.ADHKAR=" + json.dumps(out, ensure_ascii=False, separators=(",", ":")) + ";\n")
print("ok", len(out), "categories,", sum(len(c["items"]) for c in out), "items")
