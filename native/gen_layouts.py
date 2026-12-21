"""Yumurta widget'ının tekrarlı layout XML'lerini üretir. Çalıştır: python3 native/gen_layouts.py"""
import os

OUT = os.path.join(os.path.dirname(__file__), "android", "res", "layout")
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'


def root(orientation, body, padding="16dp", gravity=None):
    g = f'\n    android:gravity="{gravity}"' if gravity else ""
    return f'''<?xml version="1.0" encoding="utf-8"?>
<LinearLayout {NS}
    android:id="@android:id/background"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/egg_bg_root"
    android:orientation="{orientation}"{g}
    android:padding="{padding}">
{body}
</LinearLayout>
'''


def text(id_, size, color, bold=False, extra="", width="wrap_content", text_=""):
    style = '\n        android:textStyle="bold"' if bold else ""
    t = f'\n        android:text="{text_}"' if text_ else ""
    return f'''    <TextView
        android:id="@+id/{id_}"
        android:layout_width="{width}"
        android:layout_height="wrap_content"
        android:includeFontPadding="false"
        android:maxLines="1"
        android:ellipsize="end"{t}
        android:textColor="@color/{color}"
        android:textSize="{size}sp"{style}{extra} />'''


def button(id_, icon, desc):
    return f'''    <ImageView
        android:id="@+id/{id_}"
        android:layout_width="36dp"
        android:layout_height="36dp"
        android:background="@drawable/egg_bg_circle"
        android:contentDescription="{desc}"
        android:padding="8dp"
        android:src="@drawable/{icon}" />'''


def spacer(w="match_parent", h="match_parent", weight=None, id_=None):
    wt = f'\n        android:layout_weight="{weight}"' if weight else ""
    i = f'\n        android:id="@+id/{id_}"' if id_ else ""
    return f'''    <FrameLayout{i}
        android:layout_width="{w}"
        android:layout_height="{h}"{wt} />'''


def header(title_id, title_size):
    return f'''    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal">
{indent(text(title_id, title_size, "egg_ink", bold=True, width="0dp", extra=chr(10) + '        android:layout_weight="1"'))}
{indent(button("egg_back", "ic_egg_back", "Geri"))}
    </LinearLayout>'''


def indent(s, n=4):
    return "\n".join((" " * n + line) if line.strip() else line for line in s.split("\n"))


# ---------- Kıvam seçimi: liste (uzun ve büyük) ----------
def pick_list():
    rows = []
    for i in range(4):
        rows.append(f'''    <LinearLayout
        android:id="@+id/egg_row_{i}"
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:gravity="center_vertical"
        android:orientation="horizontal">
        <ImageView
            android:id="@+id/egg_row_art_{i}"
            android:layout_width="30dp"
            android:layout_height="30dp" />
        <LinearLayout
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_marginStart="10dp"
            android:layout_weight="1"
            android:orientation="vertical">
{indent(text(f"egg_row_name_{i}", 15, "egg_ink", bold=True, width="match_parent"), 8)}
{indent(text(f"egg_row_note_{i}", 13, "egg_soft", width="match_parent", extra=chr(10) + '        android:layout_marginTop="3dp"'), 8)}
        </LinearLayout>
{indent(text(f"egg_row_time_{i}", 17, "egg_ink", bold=True, extra=chr(10) + '        android:layout_marginStart="8dp"'), 4)}
    </LinearLayout>''')
    body = header("egg_pick_title", 15) + "\n" + spacer(h="6dp") + "\n" + "\n".join(rows)
    return root("vertical", body)


# ---------- Kıvam seçimi: 2x2 ızgara (geniş ve küçük) ----------
def cell(i):
    return f'''        <LinearLayout
            android:id="@+id/egg_row_{i}"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="@drawable/egg_bg_box"
            android:gravity="center_vertical"
            android:orientation="horizontal"
            android:paddingStart="8dp"
            android:paddingEnd="6dp">
            <ImageView
                android:id="@+id/egg_row_art_{i}"
                android:layout_width="26dp"
                android:layout_height="26dp" />
            <LinearLayout
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_marginStart="6dp"
                android:layout_weight="1"
                android:orientation="vertical">
{indent(text(f"egg_row_name_{i}", 13, "egg_ink", bold=True, width="match_parent"), 12)}
{indent(text(f"egg_row_time_{i}", 13, "egg_soft", width="match_parent", extra=chr(10) + '        android:layout_marginTop="2dp"'), 12)}
            </LinearLayout>
        </LinearLayout>'''


def pick_grid():
    def row(a, b):
        return f'''    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:orientation="horizontal">
{cell(a)}
        <FrameLayout
            android:layout_width="8dp"
            android:layout_height="match_parent" />
{cell(b)}
    </LinearLayout>'''
    body = "\n".join([header("egg_pick_title", 26), spacer(h="8dp"), row(0, 1), spacer(h="8dp"), row(2, 3)])
    return root("vertical", body)


# ---------- Kıvam seçimi: tek sıra (basık) ----------
def pick_flat():
    cells = []
    for i in range(4):
        cells.append(spacer(w="6dp", h="match_parent"))
        cells.append(f'''    <LinearLayout
        android:id="@+id/egg_row_{i}"
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_weight="1"
        android:background="@drawable/egg_bg_box"
        android:gravity="center"
        android:orientation="horizontal">
        <ImageView
            android:id="@+id/egg_row_art_{i}"
            android:layout_width="18dp"
            android:layout_height="18dp" />
{indent(text(f"egg_row_time_{i}", 13, "egg_ink", bold=True, extra=chr(10) + '        android:layout_marginStart="4dp"'), 4)}
    </LinearLayout>''')
    body = button("egg_back", "ic_egg_back", "Geri") + "\n" + "\n".join(cells)
    return root("horizontal", body, padding="10dp", gravity="center_vertical")


# ---------- Geri sayım (küçük, uzun, büyük) ----------
def chrono_block():
    return '''    <Chronometer
        android:id="@+id/egg_run_chrono"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:includeFontPadding="false"
        android:textColor="@color/egg_ink"
        android:textSize="48sp"
        android:textStyle="bold" />
''' + text("egg_run_done", 48, "egg_ink", bold=True, text_="Hazır", extra=chr(10) + '        android:visibility="gone"') + "\n" + \
        text("egg_run_meta", 13, "egg_soft", extra=chr(10) + '        android:layout_marginTop="4dp"')


def run():
    head = f'''    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal">
{indent(text("egg_run_name", 15, "egg_soft", width="0dp", extra=chr(10) + '        android:layout_weight="1"'))}
{indent(button("egg_run_action", "ic_egg_close", "Durdur"))}
    </LinearLayout>'''
    art = '''    <ImageView
        android:id="@+id/egg_run_art"
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_marginTop="12dp"
        android:layout_weight="1"
        android:scaleType="fitCenter" />'''
    body = "\n".join([head, spacer(h="0dp", weight="1", id_="egg_run_fill"), chrono_block(), art])
    return root("vertical", body)


# ---------- Geri sayım (geniş, basık) ----------
def run_wide():
    left = f'''    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_weight="1"
        android:orientation="vertical">
{indent(text("egg_run_name", 15, "egg_soft", width="match_parent"))}
{indent(spacer(h="0dp", weight="1", id_="egg_run_fill"))}
{indent(chrono_block())}
    </LinearLayout>'''
    action = button("egg_run_action", "ic_egg_close", "Durdur").replace(
        'android:layout_height="36dp"', 'android:layout_height="36dp"\n        android:layout_gravity="top"\n        android:layout_marginStart="8dp"')
    art = '''    <ImageView
        android:id="@+id/egg_run_art"
        android:layout_width="110dp"
        android:layout_height="match_parent"
        android:layout_marginStart="12dp"
        android:scaleType="fitCenter" />'''
    return root("horizontal", "\n".join([left, action, art]))


FILES = {
    "egg_pick_list.xml": pick_list(),
    "egg_pick_grid.xml": pick_grid(),
    "egg_pick_flat.xml": pick_flat(),
    "egg_run.xml": run(),
    "egg_run_wide.xml": run_wide(),
}

if __name__ == "__main__":
    for name, xml in FILES.items():
        with open(os.path.join(OUT, name), "w", encoding="utf-8") as f:
            f.write(xml)
    print("ok", ", ".join(FILES))
