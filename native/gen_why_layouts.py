"""\"Yorgun musun?\" widget'ının layout'larını üretir. Çalıştır: python3 native/gen_why_layouts.py

Parçalar gen_sleep_layouts.py'den gelir; kural aynı: hiçbir yazı wrap_content yüksekliğe güvenmez.
Her boyun iki düzeni var: why_ask_* (iki kart) ve why_say_* (sebep ve öneri).
"""
import os

from gen_sleep_layouts import HEAD, NS, RES, attrs, box, gap, root, size


def para(id_, max_sp, color, w="match_parent", h="0dp", weight=None, bold=False, medium=False, min_sp=10, gravity="start|center_vertical", lines=3, value=None, **extra):
    """Kutusuna sığana kadar küçülen, birden çok satıra inebilen yazı."""
    # En küçük = en büyük olursa Android layout'u açarken hata verir.
    fit = dict(autoSizeTextType="uniform", autoSizeMinTextSize=f"{min_sp}sp", autoSizeMaxTextSize=f"{max_sp}sp", autoSizeStepGranularity="0.5sp") if max_sp > min_sp else dict(textSize=f"{max_sp}sp")
    return "<TextView " + attrs(id=f"@+id/{id_}", **size(w, h, weight), gravity=gravity, includeFontPadding="false", maxLines=str(lines), breakStrategy="balanced", hyphenationFrequency="none", **fit,
                                textColor=f"@color/{color}", fontFamily="sans-serif-medium" if medium else None, textStyle="bold" if bold else None, text=value, **extra) + " />"


def label(h="18dp", **kw):
    return para("why_label", 14, "sleep_soft", h=h, lines=1, value="Şu an", **kw)


def question(max_sp=26, lines=2, **kw):
    return para("why_question", max_sp, "sleep_ink", bold=True, lines=lines, min_sp=11, value="Yorgun musun?", **kw)


def card(side, value, max_sp, **kw):
    return para(f"why_{side}", max_sp, "sleep_ink", medium=True, gravity="center", min_sp=10, value=value, background="@drawable/why_card", paddingStart="8dp", paddingEnd="8dp", paddingTop="4dp", paddingBottom="4dp", **kw)


def cards(stacked=False, max_sp=18, lines=3, **kw):
    if stacked:
        return box("vertical", [card("left", "Yorgunum", max_sp, weight="1", lines=lines), gap(h="6dp"), card("right", "İyiyim", max_sp, weight="1", lines=lines)], **kw)
    side = dict(w="0dp", h="match_parent", weight="1", lines=lines)
    return box("horizontal", [card("left", "Yorgunum", max_sp, **side), gap("8dp", "match_parent"), card("right", "İyiyim", max_sp, **side)], **kw)


def foot(h="32dp"):
    return box("horizontal", [para("why_back", 13, "sleep_soft", w="0dp", h="match_parent", weight="2", lines=1),
                              para("why_none", 14, "sleep_soft", w="0dp", h="match_parent", weight="5", lines=1, medium=True, gravity="end|center_vertical")], h=h, id="@+id/why_foot", visibility="gone")


def title(max_sp=24, lines=2, **kw):
    return para("why_title", max_sp, "sleep_ink", bold=True, lines=lines, **kw)


def reason(max_sp=15, lines=3, **kw):
    return para("why_reason", max_sp, "sleep_soft", lines=lines, **kw)


def act(max_sp=18, lines=4, **kw):
    return para("why_act", max_sp, "sleep_accent", medium=True, lines=lines, **kw)


def note(**kw):
    return para("why_note", 14, "sleep_soft", lines=4, **kw)


def buttons(h="36dp"):
    one = lambda i, t, w, **kw: para(i, 14, "sleep_ink", w="0dp", h="match_parent", weight=w, lines=1, medium=True, gravity="center", value=t, background="@drawable/why_card", paddingStart="4dp", paddingEnd="4dp", **kw)
    return box("horizontal", [one("why_claude", "Claude'a sor", "6", layout_marginEnd="6dp"), one("why_again", "Yeniden", "5")], h=h)


LAYOUTS = {
    # 2x2'nin basık hali ve daha küçük hücreler
    "why_ask_low": root("vertical", [question(18, 2, weight="5"), gap(h="4dp"), cards(max_sp=15, h="0dp", weight="7"), foot("22dp"), para("why_label", 10, "sleep_soft", h="0dp", lines=1)], 12, 8),
    "why_say_low": root("vertical", [title(17, 2, weight="6"), act(14, 3, weight="8"), gap(h="4dp"), buttons("26dp"), para("why_label", 10, "sleep_soft", h="0dp", lines=1)], 12, 8),
    # 2x2
    "why_ask_small": root("vertical", [label("16dp"), question(20, 2, weight="8"), gap(h="4dp"), cards(True, 16, 2, h="0dp", weight="14"), foot("30dp")], 12, 12),
    "why_say_small": root("vertical", [label("16dp"), title(18, 2, weight="7"), reason(13, 3, weight="7"), act(15, 4, weight="9"), gap(h="6dp"), buttons("32dp")], 12, 12),
    # 4x2
    "why_ask_wide": root("vertical", [label(), question(24, 2, weight="6"), gap(h="6dp"), cards(max_sp=18, h="0dp", weight="9"), foot("32dp")], 16, 12),
    "why_say_wide": root("vertical", [label("16dp"), title(21, 2, weight="6"), reason(14, 2, weight="6"), act(16, 3, weight="7"), gap(h="6dp"), buttons("34dp")], 16, 12),
    # 2x3 ve uzunu
    "why_ask_tall": root("vertical", [label("20dp"), question(26, 3, weight="7"), gap(h="8dp"), cards(True, 19, 3, h="0dp", weight="13"), foot("40dp")], 14, 14),
    "why_say_tall": root("vertical", [label("20dp"), title(22, 3, weight="7"), reason(15, 4, weight="7"), act(18, 5, weight="9"), note(weight="7"), gap(h="8dp"), buttons("40dp")], 14, 14),
    # 4x3 ve büyüğü
    "why_ask_large": root("vertical", [label("20dp"), question(32, 2, weight="6"), gap(h="8dp"), cards(max_sp=22, h="0dp", weight="11"), foot("44dp")], 20, 16),
    "why_say_large": root("vertical", [label("20dp"), title(27, 2, weight="7"), reason(16, 3, weight="5"), act(20, 3, weight="7"), note(weight="5"), gap(h="8dp"), buttons("44dp")], 20, 16),
}

CARD = HEAD + f'''<shape {NS} android:shape="rectangle">
    <solid android:color="@color/sleep_box" />
    <corners android:radius="14dp" />
</shape>
'''
INFO = HEAD + f'''<appwidget-provider {NS}
    android:description="@string/why_widget_desc"
    android:initialLayout="@layout/why_ask_wide"
    android:previewLayout="@layout/why_ask_wide"
    android:minWidth="150dp"
    android:minHeight="110dp"
    android:minResizeWidth="150dp"
    android:minResizeHeight="110dp"
    android:resizeMode="horizontal|vertical"
    android:targetCellWidth="4"
    android:targetCellHeight="2"
    android:updatePeriodMillis="0"
    android:widgetCategory="home_screen" />
'''
STRINGS = HEAD + '''<resources>
    <string name="why_widget_label">Yorgun musun?</string>
    <string name="why_widget_desc">İki kartla neden yorgun olduğunu arar, tek bir öneri verir</string>
</resources>
'''

FILES = {f"layout/{k}.xml": v for k, v in LAYOUTS.items()}
FILES.update({"drawable/why_card.xml": CARD, "xml/why_widget_info.xml": INFO, "values/why_strings.xml": STRINGS})

if __name__ == "__main__":
    for name, xml in FILES.items():
        with open(os.path.join(RES, name), "w", encoding="utf-8") as f:
            f.write(xml)
    print("ok", len(FILES))
