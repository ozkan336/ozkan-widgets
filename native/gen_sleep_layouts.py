"""Uyku borcu widget'ının layout ve bar XML'lerini üretir. Çalıştır: python3 native/gen_sleep_layouts.py

Kural: hiçbir yazı wrap_content yüksekliğe güvenmez. Her satırın yüksekliği sabit ya da
ağırlıklıdır, yazı autoSize ile o kutuya sığar. Böylece hücre gerçekte kaç dp olursa olsun
(Honor launcher'ı yüksekliği yanlış bildiriyor) hiçbir şey kesilmez.
"""
import os

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "android", "res")
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'
HEAD = '<?xml version="1.0" encoding="utf-8"?>\n'


def attrs(**kw):
    return " ".join(f'android:{k}="{v}"' for k, v in kw.items() if v is not None)


def size(w, h, weight=None):
    return dict(layout_width=w, layout_height=h, layout_weight=weight)


def text(id_, max_sp, color, w="match_parent", h="0dp", weight=None, bold=False, medium=False,
         min_sp=8, gravity="start|center_vertical", value=None, **extra):
    return "<TextView " + attrs(
        id=f"@+id/{id_}", **size(w, h, weight), gravity=gravity, includeFontPadding="false", maxLines="1",
        autoSizeTextType="uniform", autoSizeMinTextSize=f"{min_sp}sp", autoSizeMaxTextSize=f"{max_sp}sp",
        autoSizeStepGranularity="0.5sp", textColor=f"@color/{color}", text=value,
        fontFamily="sans-serif-medium" if medium else None, textStyle="bold" if bold else None, **extra) + " />"


def box(orientation, children, w="match_parent", h="match_parent", weight=None, **extra):
    return "<LinearLayout " + attrs(**size(w, h, weight), orientation=orientation, baselineAligned="false", **extra) + ">\n" + "\n".join(children) + "\n</LinearLayout>"


def gap(w="1dp", h="1dp", weight=None):
    return "<FrameLayout " + attrs(**size(w, h, weight)) + " />"


def refresh():
    return "<ImageView " + attrs(id="@+id/sleep_refresh", layout_width="32dp", layout_height="32dp", background="@drawable/sleep_bg_circle",
                                 contentDescription="Yenile", padding="7dp", src="@drawable/ic_sleep_refresh") + " />"


def header(with_refresh=True):
    label = text("sleep_label", 15, "sleep_soft", w="0dp", h="match_parent", weight="1", value="Uyku borcu")
    if not with_refresh:
        return text("sleep_label", 15, "sleep_soft", h="20dp", value="Uyku borcu")
    return box("horizontal", [label, refresh()], h="32dp", gravity="center_vertical")


def hero(**kw):
    return text("sleep_hero", 48, "sleep_ink", bold=True, min_sp=12, **kw)


NEED_AT = 26  # ihtiyaç çizgisi yukarıdan yüzde kaçta (SleepStore.CHART_TOP ile aynı: 1/(1-0.26))


def chart(w="match_parent", h="0dp", weight="1", scale=False):
    bars = []
    for i in range(14):
        bars.append("<ImageView " + attrs(id=f"@+id/sleep_bar_{i}", layout_width="0dp", layout_height="match_parent", layout_weight="1",
                                          layout_marginStart="1dp", layout_marginEnd="1dp", scaleType="fitXY", importantForAccessibility="no",
                                          src="@drawable/sleep_bar_none") + " />")
    line = box("vertical", [gap("match_parent", "0dp", NEED_AT), "<ImageView " + attrs(layout_width="match_parent", layout_height="1.5dp", importantForAccessibility="no", src="@color/sleep_line") + " />",
                            gap("match_parent", "0dp", 100 - NEED_AT)])
    plot = "<FrameLayout " + attrs(id="@+id/sleep_chart", **size("0dp", "match_parent", "1")) + ">\n" + box("horizontal", bars) + "\n" + line + "\n</FrameLayout>"
    kids = [plot]
    if scale:
        kids.append(box("vertical", [gap("match_parent", "0dp", NEED_AT - 14), text("sleep_need_tag", 13, "sleep_soft", h="0dp", weight="28", gravity="end|center_vertical"),
                                     gap("match_parent", "0dp", 100 - NEED_AT - 14)], w="42dp"))
    return box("horizontal", kids, w=w, h=h, weight=weight)


def days():
    return box("horizontal", [box("horizontal", [text(f"sleep_day_{i}", 13, "sleep_soft", w="0dp", h="match_parent", weight="1", gravity="center") for i in range(14)], w="0dp", weight="1"),
                              gap("42dp", "match_parent")], h="16dp")


def fact(i, stacked):
    k, v = f"sleep_fact_name_{i}", f"sleep_fact_value_{i}"
    if stacked:
        return box("vertical", [text(k, 13, "sleep_soft", weight="4"), text(v, 15, "sleep_ink", weight="5", medium=True)], h="0dp", weight="1", paddingTop="4dp")
    return box("horizontal", [text(k, 15, "sleep_soft", w="0dp", h="match_parent", weight="5"), text(v, 15, "sleep_ink", w="0dp", h="match_parent", weight="6", medium=True, gravity="end|center_vertical")], h="0dp", weight="1")


def root(orientation, children, h=16, v=16):
    body = box(orientation, children, id="@android:id/background", background="@drawable/sleep_bg_root",
               paddingStart=f"{h}dp", paddingEnd=f"{h}dp", paddingTop=f"{v}dp", paddingBottom=f"{v}dp")
    return HEAD + body.replace("<LinearLayout ", f"<LinearLayout {NS} ", 1) + "\n"


sub = lambda h="18dp", **k: text("sleep_sub", 13, "sleep_soft", h=h, **k)
tonight = lambda **k: box("vertical", [text("sleep_bed_name", 13, "sleep_soft", h="18dp", gravity="end|center_vertical"),
                                       text("sleep_bed", 28, "sleep_accent", weight="1", bold=True, gravity="end|center_vertical"),
                                       text("sleep_bed_note", 13, "sleep_soft", h="18dp", gravity="end|center_vertical")], **k)

LAYOUTS = {
    # 2x1
    "sleep_mini": root("vertical", [text("sleep_label", 13, "sleep_soft", weight="2", value="Uyku borcu"), hero(weight="4")], 14, 8),
    # 4x1
    "sleep_flat": root("horizontal", [box("vertical", [text("sleep_label", 13, "sleep_soft", weight="2", value="Uyku borcu"), hero(weight="4")], w="0dp", weight="9"),
                                      gap("14dp", "match_parent"), chart(w="0dp", h="match_parent", weight="11")], 16, 10),
    # 2x2, basık
    "sleep_low": root("vertical", [text("sleep_label", 15, "sleep_soft", weight="2", value="Uyku borcu"), hero(weight="4"), text("sleep_sub", 13, "sleep_soft", weight="2")], 14, 10),
    # 2x2
    "sleep_small": root("vertical", [header(False), hero(weight="11", layout_marginTop="2dp"), chart(weight="12", h="0dp"), gap(h="6dp"), sub()]),
    # 4x2, basık
    "sleep_wide_low": root("horizontal", [box("vertical", [text("sleep_label", 15, "sleep_soft", weight="2", value="Uyku borcu"), hero(weight="4"), text("sleep_sub", 13, "sleep_soft", weight="2")], w="0dp", weight="1"),
                                          gap("16dp", "match_parent"), chart(w="0dp", h="match_parent", weight="1")], 16, 12),
    # 4x2
    "sleep_wide": root("vertical", [box("horizontal", [box("vertical", [text("sleep_label", 15, "sleep_soft", h="20dp", value="Uyku borcu"), hero(weight="1"), sub()], w="0dp", weight="11"),
                                                      gap("12dp", "match_parent"), tonight(w="0dp", weight="9")], h="0dp", weight="10"),
                                    gap(h="8dp"), chart(weight="8", scale=True)]),
    # 2x4
    "sleep_tall": root("vertical", [header(), hero(weight="8"), sub(), gap(h="8dp"), chart(weight="12"), gap(h="6dp"),
                                    box("vertical", [fact(i, True) for i in range(3)], h="0dp", weight="20")]),
    # 4x4
    "sleep_large": root("vertical", [header(), box("horizontal", [box("vertical", [hero(weight="1"), sub()], w="0dp", weight="11"), gap("12dp", "match_parent"), tonight(w="0dp", weight="9")], h="0dp", weight="11"),
                                     gap(h="12dp"), chart(weight="15", scale=True), gap(h="4dp"), days(), gap(h="8dp"),
                                     box("vertical", [fact(i, False) for i in range(3)], h="0dp", weight="11")], 20, 18),
}


def bar(color):
    return HEAD + f'''<scale {NS} android:scaleGravity="bottom" android:scaleHeight="100%">
    <shape android:shape="rectangle">
        <solid android:color="@color/{color}" />
        <corners android:radius="2.5dp" />
    </shape>
</scale>
'''


FILES = {f"layout/{k}.xml": v for k, v in LAYOUTS.items()}
FILES.update({f"drawable/sleep_bar_{k}.xml": bar(c) for k, c in {"met": "sleep_met", "short": "sleep_short", "last": "sleep_accent", "none": "sleep_none"}.items()})

if __name__ == "__main__":
    for name, xml in FILES.items():
        with open(os.path.join(RES, name), "w", encoding="utf-8") as f:
            f.write(xml)
    print("ok", ", ".join(FILES))
