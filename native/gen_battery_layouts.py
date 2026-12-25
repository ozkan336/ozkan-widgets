"""Pil widget'ının layout ve çizim XML'lerini üretir. Çalıştır: python3 native/gen_battery_layouts.py

Kural gen_sleep_layouts.py ile aynı: yazı wrap_content yüksekliğe güvenmez, sabit ya da ağırlıklı kutuya autoSize ile sığar.
"""
import os

from gen_sleep_layouts import HEAD, NS, RES, attrs, box, gap, size, text

ROUND = {"full": "energy_now", "half": "energy_peak", "low": "energy_dip"}
BARS = {"sleep": "energy_now", "normal": "energy_next", "sport": "energy_peak", "tense": "energy_dip", "guess": "energy_past"}


def label(**kw):
    return text("battery_label", 15, "sleep_soft", value="Pil", **kw)


def trend(**kw):
    return text("battery_trend", 13, "sleep_soft", gravity="end|center_vertical", **kw)


def head():
    return box("horizontal", [label(w="0dp", h="match_parent", weight="2"), trend(w="0dp", h="match_parent", weight="5")], h="20dp")


def hero(**kw):
    return text("battery_hero", 48, "sleep_ink", bold=True, min_sp=12, **kw)


def sub(h="18dp", **kw):
    return text("battery_sub", 13, "sleep_soft", h=h, min_sp=6, **kw)


def gauge(w="match_parent", h="16dp", weight=None):
    """Yatık pil: gövde, içinde soldan dolan renk, sağda uç."""
    body = "<FrameLayout " + attrs(layout_width="0dp", layout_height="match_parent", layout_weight="1", background="@drawable/battery_shell", padding="3dp") + ">\n<ImageView " + attrs(
        id="@+id/battery_gauge", layout_width="match_parent", layout_height="match_parent", scaleType="fitXY", src="@drawable/battery_fill_full") + " />\n</FrameLayout>"
    tip = "<ImageView " + attrs(layout_width="3dp", layout_height="7dp", layout_marginStart="2dp", importantForAccessibility="no", src="@drawable/battery_tip") + " />"
    return box("horizontal", [body, tip], w=w, h=h, weight=weight, gravity="center_vertical")


def chart(w="match_parent", h="0dp", weight="1"):
    bars = ["<ImageView " + attrs(id=f"@+id/battery_bar_{i}", layout_width="0dp", layout_height="match_parent", layout_weight="1", layout_marginStart="1dp", layout_marginEnd="1dp",
                                  scaleType="fitXY", importantForAccessibility="no", src="@drawable/battery_bar_normal") + " />" for i in range(24)]
    return box("horizontal", bars, w=w, h=h, weight=weight, id="@+id/battery_chart")


def hours():
    return box("horizontal", [text(f"battery_hour_{i}", 12, "sleep_soft", w="0dp", h="match_parent", weight="1", min_sp=7, paddingStart="1dp") for i in range(6)], h="16dp")


def buttons(vertical=False, h="40dp", weight=None):
    def one(id_, value, first):
        side = {} if first else ({"layout_marginTop": "6dp"} if vertical else {"layout_marginStart": "8dp"})
        dims = dict(w="match_parent", h="0dp") if vertical else dict(w="0dp", h="match_parent")
        return text(id_, 14, "sleep_ink", weight="1", medium=True, gravity="center", value=value, background="@drawable/energy_btn", paddingStart="6dp", paddingEnd="6dp", **dims, **side)
    kids = [one("battery_more", "Daha doluyum", True), one("battery_less", "Daha boşum", False)]
    return box("vertical" if vertical else "horizontal", kids, w="0dp" if vertical else "match_parent", h="match_parent" if vertical else h, weight=weight)


def fact(i):
    return box("horizontal", [text(f"battery_fact_name_{i}", 15, "sleep_soft", w="0dp", h="match_parent", weight="5"),
                              text(f"battery_fact_{i}", 15, "sleep_ink", w="0dp", h="match_parent", weight="3", medium=True, gravity="end|center_vertical")], h="0dp", weight="1")


def root(orientation, children, h=16, v=16):
    body = box(orientation, children, id="@android:id/background", background="@drawable/sleep_bg_root",
               paddingStart=f"{h}dp", paddingEnd=f"{h}dp", paddingTop=f"{v}dp", paddingBottom=f"{v}dp")
    return HEAD + body.replace("<LinearLayout ", f"<LinearLayout {NS} ", 1) + "\n"


LAYOUTS = {
    # 2x1
    "battery_mini": root("horizontal", [box("vertical", [label(weight="2"), hero(weight="4")], w="0dp", weight="1"), box("vertical", [gap(h="0dp", weight="1"), gauge(h="18dp"), gap(h="0dp", weight="1")], w="0dp", weight="1")], 14, 8),
    # 4x1
    "battery_flat": root("horizontal", [box("vertical", [label(weight="2"), hero(weight="4")], w="0dp", weight="5"), gap("12dp", "match_parent"),
                                        box("vertical", [gap(h="0dp", weight="1"), gauge(h="18dp"), gap(h="4dp"), sub(), gap(h="0dp", weight="1")], w="0dp", weight="12")], 16, 8),
    # 2x2, basık
    "battery_low": root("vertical", [head(), hero(weight="1"), gauge(h="14dp"), gap(h="4dp"), sub("16dp")], 14, 10),
    # 2x2
    "battery_small": root("vertical", [head(), hero(weight="11"), gauge(h="20dp"), gap(h="10dp"), chart(weight="8"), gap(h="8dp"), sub()]),
    # 4x2, basık
    "battery_wide_low": root("horizontal", [box("vertical", [head(), hero(weight="1"), sub("16dp")], w="0dp", weight="1"), gap("16dp", "match_parent"),
                                            box("vertical", [gauge(h="14dp"), gap(h="8dp"), chart()], w="0dp", weight="1")], 16, 12),
    # 4x2
    "battery_wide": root("vertical", [box("horizontal", [box("vertical", [head(), hero(weight="1"), sub()], w="0dp", weight="11"), gap("16dp", "match_parent"),
                                                        buttons(True, weight="9")], h="0dp", weight="11"), gap(h="10dp"), chart(weight="8"), hours()]),
    # 2x4
    "battery_tall": root("vertical", [head(), hero(weight="6"), gauge(h="20dp"), gap(h="8dp"), sub(), gap(h="10dp"), chart(weight="9"), hours(), gap(h="10dp"),
                                      buttons(True).replace('layout_width="0dp"', 'layout_width="match_parent"', 1).replace('layout_height="match_parent"', 'layout_height="86dp"', 1)]),
    # 4x4
    "battery_large": root("vertical", [head(), hero(weight="8"), gauge(h="22dp"), gap(h="8dp"), sub("20dp"), gap(h="12dp"), chart(weight="13"), hours(), gap(h="10dp"),
                                       box("vertical", [fact(i) for i in range(4)], h="0dp", weight="13"), gap(h="12dp"), buttons(h="48dp")], 20, 18),
}


def shape(color, radius, wrap=None):
    s = f'<shape {{ns}}android:shape="rectangle">\n    <solid android:color="@color/{color}" />\n    <corners android:radius="{radius}dp" />\n</shape>\n'
    if not wrap:
        return HEAD + s.format(ns=NS + " ")
    return HEAD + f"<scale {NS} {wrap}>\n" + s.format(ns="") + "</scale>\n"


FILES = {f"layout/{k}.xml": v for k, v in LAYOUTS.items()}
FILES["drawable/battery_shell.xml"] = shape("sleep_box", 7)
FILES["drawable/battery_tip.xml"] = shape("sleep_box", 2)
FILES.update({f"drawable/battery_fill_{k}.xml": shape(c, 4, 'android:scaleGravity="start|fill_vertical" android:scaleWidth="100%"') for k, c in ROUND.items()})
FILES.update({f"drawable/battery_bar_{k}.xml": shape(c, 2, 'android:scaleGravity="bottom" android:scaleHeight="100%"') for k, c in BARS.items()})

if __name__ == "__main__":
    for name, xml in FILES.items():
        with open(os.path.join(RES, name), "w", encoding="utf-8") as f:
            f.write(xml)
    print("ok", ", ".join(FILES))
