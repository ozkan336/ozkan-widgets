"""Enerji widget'ının layout, çubuk ve renk XML'lerini üretir. Çalıştır: python3 native/gen_energy_layouts.py

Parçalar gen_sleep_layouts.py'den gelir; kural aynı: hiçbir yazı wrap_content yüksekliğe güvenmez.
"""
import os

from gen_sleep_layouts import HEAD, NS, RES, attrs, bar, box, gap, root, text

BARS = 18


def label(**kw):
    return text("energy_label", 15, "sleep_soft", value="Enerji", **kw)


def hero(max_sp=48, **kw):
    return text("energy_hero", max_sp, "sleep_ink", bold=True, min_sp=12, **kw)


def sub(**kw):
    return text("energy_sub", 13, "sleep_soft", **kw)


def refresh():
    return "<ImageView " + attrs(id="@+id/energy_refresh", layout_width="32dp", layout_height="32dp", background="@drawable/sleep_bg_circle",
                                 contentDescription="Yenile", padding="7dp", src="@drawable/ic_sleep_refresh") + " />"


def header():
    return box("horizontal", [label(w="0dp", h="match_parent", weight="1"), refresh()], h="32dp", gravity="center_vertical")


def chart(**kw):
    bars = ["<ImageView " + attrs(id=f"@+id/energy_bar_{i}", layout_width="0dp", layout_height="match_parent", layout_weight="1", layout_marginStart="1dp", layout_marginEnd="1dp",
                                  scaleType="fitXY", importantForAccessibility="no", src="@drawable/energy_bar_past") + " />" for i in range(BARS)]
    return box("horizontal", bars, id="@+id/energy_chart", **kw)


def hours():
    return box("horizontal", [text(f"energy_hour_{i}", 12, "sleep_soft", w="0dp", h="match_parent", weight="1", paddingStart="1dp") for i in range(BARS // 3)], h="16dp")


def rate(h="36dp", **kw):
    kids = []
    for i in range(1, 6):
        if i > 1:
            kids.append(gap("4dp", "match_parent"))
        kids.append(text(f"energy_rate_{i}", 16, "sleep_ink", w="0dp", h="match_parent", weight="1", gravity="center", medium=True, value=str(i),
                         background="@drawable/energy_btn", contentDescription=f"Enerjim 5 üzerinden {i}"))
    return box("horizontal", kids, h=h, **kw)


def ask():
    return text("energy_ask", 13, "sleep_soft", h="18dp", value="Şu an enerjin kaç?")


def turn(kind, name, color, **kw):
    """Dip ve zirve: ad solda, saat sağda."""
    return box("horizontal", [text(f"energy_{kind}_name", 15, color, w="0dp", h="match_parent", weight="4", value=name),
                              text(f"energy_{kind}", 17, "sleep_ink", w="0dp", h="match_parent", weight="5", medium=True, gravity="end|center_vertical")], **kw)


def why(i):
    return box("horizontal", [text(f"energy_why_name_{i}", 15, "sleep_soft", w="0dp", h="match_parent", weight="7"),
                              text(f"energy_why_{i}", 15, "sleep_ink", w="0dp", h="match_parent", weight="3", medium=True, gravity="end|center_vertical")], h="0dp", weight="1")


turns = lambda **kw: box("vertical", [turn("dip", "Dip", "energy_dip", h="0dp", weight="1"), turn("peak", "Zirve", "energy_peak", h="0dp", weight="1")], **kw)

LAYOUTS = {
    # 2x1
    "energy_mini": root("vertical", [label(weight="2"), hero(weight="4")], 14, 8),
    # 4x1
    "energy_flat": root("horizontal", [box("vertical", [label(weight="2"), hero(weight="4")], w="0dp", weight="7"),
                                       gap("12dp", "match_parent"), chart(w="0dp", h="match_parent", weight="13")], 16, 10),
    # 2x2, basık
    "energy_low": root("vertical", [label(weight="4"), hero(weight="8"), sub(weight="4")], 14, 10),
    # 2x2
    "energy_small": root("vertical", [label(h="18dp"), hero(weight="10"), sub(h="16dp"), gap(h="4dp"), chart(h="0dp", weight="9"), gap(h="8dp"), rate("34dp")], 14, 12),
    # 4x2, basık
    "energy_wide_low": root("horizontal", [box("vertical", [label(weight="2"), hero(weight="4"), sub(weight="2")], w="0dp", weight="9"), gap("14dp", "match_parent"),
                                           box("vertical", [chart(h="0dp", weight="1"), gap(h="6dp"), rate("32dp")], w="0dp", weight="11")], 16, 10),
    # 4x2
    "energy_wide": root("vertical", [box("horizontal", [box("vertical", [label(h="20dp"), hero(weight="1")], w="0dp", weight="11"), gap("12dp", "match_parent"), turns(w="0dp", weight="9")], h="0dp", weight="14"),
                                     gap(h="6dp"), chart(h="0dp", weight="10"), hours(), gap(h="6dp"), rate("34dp")], 18, 14),
    # 2x4
    "energy_tall": root("vertical", [header(), hero(weight="10"), turns(h="0dp", weight="9"), gap(h="8dp"), chart(h="0dp", weight="14"), hours(), gap(h="8dp"), ask(), gap(h="4dp"), rate("38dp")], 14, 14),
    # 4x4
    "energy_large": root("vertical", [header(), box("horizontal", [hero(56, w="0dp", h="match_parent", weight="11"), gap("12dp", "match_parent"), turns(w="0dp", weight="10")], h="0dp", weight="10"),
                                      gap(h="8dp"), chart(h="0dp", weight="15"), hours(), gap(h="8dp"),
                                      box("vertical", [why(i) for i in range(3)], h="0dp", weight="12"), gap(h="8dp"), ask(), gap(h="4dp"), rate("40dp")], 20, 18),
}


def button(color):
    return HEAD + f'''<shape {NS} android:shape="rectangle">
    <solid android:color="@color/{color}" />
    <corners android:radius="12dp" />
</shape>
'''


def colors(**kw):
    return HEAD + "<resources>\n" + "\n".join(f'    <color name="energy_{k}">{v}</color>' for k, v in kw.items()) + "\n</resources>\n"


def icon(path):
    return HEAD + f'''<vector {NS} android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
    <path android:strokeColor="@color/sleep_ink" android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="{path}" />
</vector>
'''


ICONS = {
    "energy": "M13,3L5,13.5h6L10,21l8,-10.5h-6z",
}


def notice(children):
    """Bildirimin içi: arka planı ve başlığı sistem çizer."""
    return HEAD + box("vertical", children, h="wrap_content").replace("<LinearLayout ", f"<LinearLayout {NS} ", 1) + "\n"


def line(value, style):
    return "<TextView " + attrs(layout_width="match_parent", layout_height="wrap_content", text=value, textAppearance=f"@android:style/TextAppearance.Material.Notification{style}") + " />"


FILES = {f"layout/{k}.xml": v for k, v in LAYOUTS.items()}
FILES.update({f"drawable/energy_bar_{k}.xml": bar(f"energy_{k}") for k in ("past", "now", "next", "dip", "peak")})
FILES.update({"drawable/energy_btn.xml": button("sleep_box"), "drawable/energy_btn_on.xml": button("energy_now")})
FILES.update({f"drawable/ic_{k}.xml": icon(v) for k, v in ICONS.items()})
FILES["layout/energy_ask_small.xml"] = notice([rate("40dp")])
FILES["layout/energy_ask_big.xml"] = notice([line("Enerjin kaç?", ".Title"), line("1 bitik, 5 zımba gibi", ""), gap(h="10dp"), rate("48dp")])
FILES["values/energy_colors.xml"] = colors(now="#6FE3B4", past="#4D649E", next="#A9B9DC", dip="#FF9C85", peak="#FFC95C")
FILES["values-night/energy_colors.xml"] = colors(now="#6FE3B4", past="#3F5488", next="#98A9CE", dip="#FF9C85", peak="#FFC95C")

if __name__ == "__main__":
    for name, xml in FILES.items():
        with open(os.path.join(RES, name), "w", encoding="utf-8") as f:
            f.write(xml)
    print("ok", ", ".join(FILES))
