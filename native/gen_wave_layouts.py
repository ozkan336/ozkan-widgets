"""Gün dalgası widget'ının layout XML'lerini üretir. Çalıştır: python3 native/gen_wave_layouts.py

Kural gen_sleep_layouts.py ile aynı: hiçbir yazı wrap_content yüksekliğe güvenmez. Dalga resmi fitXY'dir,
Honor launcher'ı hücreyi olduğundan yüksek bildirse de kesilmez. Paylar WaveWidgetProvider.box ile aynı olmalı.
"""
import os

from gen_sleep_layouts import HEAD, NS, RES, attrs, box, gap, root, size, text


def line(max_sp=14, **k):
    return text("wave_line", max_sp, "sleep_soft", value="Düşüyorsun", **k)


def hero(max_sp, **k):
    return text("wave_hero", max_sp, "sleep_ink", bold=True, min_sp=10, value="Dibe 1 sa 50 dk", **k)


def chart(w="match_parent", h="0dp", weight="1"):
    return "<ImageView " + attrs(id="@+id/wave_chart", **size(w, h, weight), scaleType="fitXY", src="@drawable/wave_empty") + " />"


def row(i):
    return box("horizontal", [text(f"wave_row_{i}", 15, "sleep_ink", w="0dp", h="match_parent", weight="1", medium=True),
                              text(f"wave_time_{i}", 15, "sleep_ink", w="0dp", h="match_parent", weight="1", gravity="end|center_vertical")], h="0dp", weight="1")


LAYOUTS = {
    # 2x1
    "wave_mini": root("vertical", [line(13, weight="2"), hero(22, weight="3")], 14, 8),
    # 4x1
    "wave_flat": root("horizontal", [box("vertical", [line(13, weight="2"), hero(26, weight="3")], w="0dp", weight="1"), gap("12dp", "match_parent"),
                                     chart("0dp", "match_parent")], 16, 8),
    # 2x2
    "wave_square": root("vertical", [line(h="18dp"), hero(24, h="30dp"), gap(h="6dp"), chart()], 14, 12),
    # 4x2
    "wave_wide": root("vertical", [line(h="18dp"), hero(26, h="32dp"), gap(h="6dp"), chart()], 16, 12),
    # 4x4
    "wave_large": root("vertical", [line(15, h="20dp"), hero(34, h="40dp"), gap(h="10dp"), chart(), gap(h="10dp"),
                                    box("vertical", [row(i) for i in range(6)], h="0dp", weight="1")], 20, 18),
}

# Widget listesindeki örnek ve veri yokken görünen boş dalga.
EMPTY = HEAD + f'''<vector {NS} android:width="300dp" android:height="80dp" android:viewportWidth="300" android:viewportHeight="80">
    <path android:strokeColor="@color/sleep_soft" android:strokeWidth="3" android:strokeLineCap="round" android:pathData="M6,68 C30,68 38,10 66,10 C94,10 102,42 128,42 C154,42 162,16 188,16 C226,16 236,68 294,72" />
    <path android:fillColor="@color/sleep_accent" android:pathData="M95,25 m-6,0 a6,6 0 1,0 12,0 a6,6 0 1,0 -12,0" />
</vector>
'''

if __name__ == "__main__":
    for name, xml in {**{f"layout/{k}.xml": v for k, v in LAYOUTS.items()}, "drawable/wave_empty.xml": EMPTY}.items():
        with open(os.path.join(RES, name), "w", encoding="utf-8") as f:
            f.write(xml)
    print("ok", ", ".join(LAYOUTS))
