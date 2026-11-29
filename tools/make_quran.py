#!/usr/bin/env python3
"""Converts Tanzil's quran-uthmani.txt (sura|aya|text) into quran.js for the app.
Verse text is copied verbatim; only surah names (metadata) are added. Usage: make_quran.py quran-uthmani.txt quran.js"""
import json, sys
NAMES = "الفاتحة,البقرة,آل عمران,النساء,المائدة,الأنعام,الأعراف,الأنفال,التوبة,يونس,هود,يوسف,الرعد,إبراهيم,الحجر,النحل,الإسراء,الكهف,مريم,طه,الأنبياء,الحج,المؤمنون,النور,الفرقان,الشعراء,النمل,القصص,العنكبوت,الروم,لقمان,السجدة,الأحزاب,سبأ,فاطر,يس,الصافات,ص,الزمر,غافر,فصلت,الشورى,الزخرف,الدخان,الجاثية,الأحقاف,محمد,الفتح,الحجرات,ق,الذاريات,الطور,النجم,القمر,الرحمن,الواقعة,الحديد,المجادلة,الحشر,الممتحنة,الصف,الجمعة,المنافقون,التغابن,الطلاق,التحريم,الملك,القلم,الحاقة,المعارج,نوح,الجن,المزمل,المدثر,القيامة,الإنسان,المرسلات,النبأ,النازعات,عبس,التكوير,الانفطار,المطففين,الانشقاق,البروج,الطارق,الأعلى,الغاشية,الفجر,البلد,الشمس,الليل,الضحى,الشرح,التين,العلق,القدر,البينة,الزلزلة,العاديات,القارعة,التكاثر,العصر,الهمزة,الفيل,قريش,الماعون,الكوثر,الكافرون,النصر,المسد,الإخلاص,الفلق,الناس".split(",")
COUNTS = [7,286,200,176,120,165,206,75,129,109,123,111,43,52,99,128,111,110,98,135,112,78,118,64,77,227,93,88,69,60,34,30,73,54,45,83,182,88,75,85,54,53,89,59,37,35,38,29,18,45,60,49,62,55,78,96,29,22,24,13,14,11,11,18,12,12,30,52,52,44,28,28,20,56,40,31,50,40,46,42,29,19,36,25,22,17,19,26,30,20,15,21,11,8,8,19,5,8,8,11,11,8,3,9,5,4,7,3,6,3,5,4,5,6]
src, dst = sys.argv[1], sys.argv[2]
sur = {}
for line in open(src, encoding="utf-8"):
    line = line.rstrip("\r\n")
    if not line or line.startswith("#"): continue
    s, a, t = line.split("|", 2)
    s, a = int(s), int(a)
    assert a == len(sur.setdefault(s, [])) + 1, (s, a)
    sur[s].append(t)
assert len(NAMES) == 114 and sorted(sur) == list(range(1, 115)), "surah list"
for i in range(114):
    assert len(sur[i + 1]) == COUNTS[i], ("verse count mismatch", i + 1, len(sur[i + 1]), COUNTS[i])
assert sum(len(v) for v in sur.values()) == 6236
data = [[NAMES[i], sur[i + 1]] for i in range(114)]
with open(dst, "w", encoding="utf-8") as f:
    f.write("/* Quran text: Tanzil Project (tanzil.net), Uthmani v1.1, CC BY 3.0. Verbatim, unmodified. */\n")
    f.write("window.QURAN=" + json.dumps(data, ensure_ascii=False, separators=(",", ":")) + ";\n")
print("ok", len(data), sum(len(v) for v in sur.values()))
