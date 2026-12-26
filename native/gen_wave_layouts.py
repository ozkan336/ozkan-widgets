"""Gün dalgası widget'ının layout XML'lerini üretir. Çalıştır: python3 native/gen_wave_layouts.py

Üç kat: ışık (tam boy), dalga (alta yaslı, yüksekliği dp olarak WaveWidgetProvider'dan), sağa yaslı iki satır yazı.
Dalganın yüksekliği hücreye göre esnemez, yoksa nokta ve yazılar ezilir (Honor hücreyi yüksek bildiriyor).
"""
import os

from gen_sleep_layouts import HEAD, NS, RES, attrs, box, text


def words(size_line, line_h, size_hero, hero_h, top, side):
    """Sağa yaslı iki satır. Toplam yükseklik WaveWidgetProvider.HEAD ile aynı olmalı: top + line_h + hero_h."""
    kids = [text("wave_line", size_line, "wave_ink", h=f"{line_h}dp", gravity="end|center_vertical", value="Zirvedesin"),
            text("wave_hero", size_hero, "wave_ink", h=f"{hero_h}dp", gravity="end|center_vertical", min_sp=10, medium=True, value="1 sa 35 dk daha")]
    return box("vertical", kids, h="wrap_content", paddingTop=f"{top}dp", paddingStart=f"{side}dp", paddingEnd=f"{side}dp")


def image(id_, h, **k):
    return "<ImageView " + attrs(id=f"@+id/{id_}", layout_width="match_parent", layout_height=h, scaleType="fitXY", importantForAccessibility=k.pop("quiet", None), **k) + " />"


def root(children):
    body = "<FrameLayout " + attrs(id="@android:id/background", layout_width="match_parent", layout_height="match_parent", background="@drawable/wave_bg", clipToOutline="true") + ">\n" + "\n".join(children) + "\n</FrameLayout>"
    return HEAD + body.replace("<FrameLayout ", f"<FrameLayout {NS} ", 1) + "\n"


GLOW = image("wave_glow", "match_parent", quiet="no")
CHART = image("wave_chart", "90dp", layout_gravity="bottom", src="@drawable/wave_empty")
mini = box("vertical", [text("wave_line", 12, "wave_ink", weight="2", gravity="end|center_vertical", value="Zirvedesin"),
                        text("wave_hero", 22, "wave_ink", weight="3", gravity="end|center_vertical", min_sp=10, medium=True, value="1 sa 35 dk daha")],
           paddingTop="8dp", paddingBottom="8dp", paddingStart="12dp", paddingEnd="14dp")

LAYOUTS = {
    "wave_mini": root([GLOW, mini]),
    "wave_flat": root([GLOW, CHART, words(12, 14, 20, 23, 9, 16)]),
    "wave_square": root([GLOW, CHART, words(12, 15, 22, 27, 12, 14)]),
    "wave_wide": root([GLOW, CHART, words(13, 16, 27, 30, 12, 16)]),
    "wave_large": root([GLOW, CHART, words(16, 20, 38, 46, 18, 20)]),
}

# Widget listesindeki örnek ve veri yokken görünen boş dalga.
EMPTY = HEAD + f'''<vector {NS} android:width="350dp" android:height="100dp" android:viewportWidth="350" android:viewportHeight="100">
    <path android:fillColor="#5946527E" android:pathData="M0,72 C22,66 34,20 54,20 C80,20 128,60 154,60 C182,60 224,12 252,12 C284,12 296,66 350,78 L350,100 L0,100 Z" />
    <path android:strokeColor="#C08A5A" android:strokeWidth="4.4" android:pathData="M-4,72 C22,66 34,20 54,20 C80,20 128,60 154,60 C182,60 224,12 252,12 C284,12 296,66 354,78" />
</vector>
'''
BACK = HEAD + f'''<shape {NS} android:shape="rectangle">
    <solid android:color="@color/wave_ground" />
    <corners android:radius="@dimen/sleep_corner" />
</shape>
'''

if __name__ == "__main__":
    for name, xml in {**{f"layout/{k}.xml": v for k, v in LAYOUTS.items()}, "drawable/wave_empty.xml": EMPTY, "drawable/wave_bg.xml": BACK}.items():
        with open(os.path.join(RES, name), "w", encoding="utf-8") as f:
            f.write(xml)
    print("ok", ", ".join(LAYOUTS))
