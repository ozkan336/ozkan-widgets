package com.ozkan.widgets.why;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.ozkan.widgets.R;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Widget'a dokununca açılır: aynı kartlar, "asıl sebep başkaydı" düzeltmesi, Claude'a sor, eldeki veri, geçmiş ve izinler. */
public class WhyActivity extends Activity implements SensorEventListener {
    private LinearLayout page;
    private boolean asked, busy;
    private long askedAt;
    private double lux = -1;
    private SensorManager sensors;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WhyStore.dropEnergy(this);
        asked = state != null && state.getBoolean("asked");
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(24), dp(24), dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(getColor(R.color.sleep_ground));
        scroll.addView(page);
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                page.setPadding(dp(24) + bars.left, dp(24) + bars.top, dp(24) + bars.right, dp(24) + bars.bottom);
                return insets;
            });
        }
        setContentView(scroll);
        if (!asked) ask();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("asked", asked);
    }

    @Override
    protected void onResume() {
        super.onResume();
        sensors = getSystemService(SensorManager.class);
        Sensor light = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
        if (light != null) sensors.registerListener(this, light, SensorManager.SENSOR_DELAY_NORMAL);
        draw();
        sync(false);
    }

    @Override
    protected void onPause() {
        if (sensors != null) sensors.unregisterListener(this);
        super.onPause();
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        lux = e.values[0];
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void sync(boolean probe) {
        if (busy) return;
        busy = true;
        WhyHealth.sync(this, probe, () -> {
            busy = false;
            if (!isDestroyed()) draw();
        });
    }

    /** Önce beden verileri tek pencerede, sonra arka planda okuma. */
    private void ask() {
        if (!WhyHealth.supported()) return;
        asked = true;
        List<String> missing = WhyHealth.missing(this);
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), 1);
        else if (!WhyHealth.has(this, WhyHealth.BACKGROUND)) requestPermissions(new String[] {WhyHealth.BACKGROUND}, 2);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        long took = SystemClock.elapsedRealtime() - askedAt;
        askedAt = 0;
        boolean granted = code == 1 ? WhyHealth.missing(this).isEmpty() : WhyHealth.has(this, WhyHealth.BACKGROUND);
        if (code == 1 && WhyHealth.has(this, WhyHealth.SLEEP) && !WhyHealth.has(this, WhyHealth.BACKGROUND)) ask2();
        // İki kez reddedilen izni sistem pencere açmadan geri çevirir: o zaman ayar sayfası açılır.
        else if (!granted && took < 700) manage();
        draw();
        sync(true);
    }

    private void ask2() {
        requestPermissions(new String[] {WhyHealth.BACKGROUND}, 2);
    }

    private void manage() {
        for (Intent i : new Intent[] {new Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, getPackageName()),
            new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")}) {
            try {
                startActivity(i);
                return;
            } catch (RuntimeException ignored) {
                // bu telefonda açılamıyor: sıradakini dene
            }
        }
    }

    // ---------- çizim ----------

    private void draw() {
        long now = System.currentTimeMillis();
        WhyFlow.View v = WhyFlow.view(this, now);
        WhyModel.Personal me = WhyStore.personal(this);
        page.removeAllViews();
        if (v.cards) cards(v);
        else say(v, me);
        permissions();
        own(me);
        past(me);
        data(WhyStore.facts(this, now, lux));
        add(text("Göğüs ağrısı, nefes darlığı ya da bayılacak gibi olma varsa bekleme, 112'yi ara. Yorgunluğun birkaç haftadır sürüyor ve sebebini bilmiyorsan bir doktora görün.", 13, R.color.sleep_soft, false), 28);
        add(text("Her şey bu telefonda durur. Dışarı giden iki şey var: Çerkezköy'ün hava isteği ve sen \"Claude'a sor\" deyip gönderirsen o mesaj.", 13, R.color.sleep_soft, false), 12);
    }

    private void tap(WhyFlow.View v, int what) {
        WhyWidgetProvider.tap(this, v.token, what, lux);
        draw();
    }

    private void cards(WhyFlow.View v) {
        add(text(v.label, 15, R.color.sleep_soft, false), 0);
        add(text(v.question, 30, R.color.sleep_ink, true), 6);
        LinearLayout row = new LinearLayout(this);
        for (int side = 0; side < 2; side++) {
            int what = side;
            TextView b = text(side == 0 ? v.left : v.right, 19, R.color.sleep_ink, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(12), dp(12), dp(12), dp(12));
            b.setBackground(round(R.color.sleep_box, 20));
            b.setOnClickListener(x -> tap(v, what));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(120), 1);
            if (side == 1) p.setMarginStart(dp(12));
            row.addView(b, p);
        }
        add(row, 20);
        if (v.none.isEmpty()) return;
        LinearLayout foot = new LinearLayout(this);
        foot.addView(link(v.back ? "Geri" : "", Gravity.START, x -> tap(v, WhyFlow.BACK)), new LinearLayout.LayoutParams(0, dp(48), 1));
        foot.addView(link(v.none, Gravity.END, x -> tap(v, WhyModel.NONE)), new LinearLayout.LayoutParams(0, dp(48), 1));
        add(foot, 8);
    }

    private void say(WhyFlow.View v, WhyModel.Personal me) {
        add(text(v.say.label, 15, R.color.sleep_soft, false), 0);
        add(text(v.say.title, 30, R.color.sleep_ink, true), 6);
        if (!v.say.why.isEmpty()) add(text(v.say.why, 17, R.color.sleep_soft, false), 10);
        add(text(v.say.act, 19, R.color.sleep_accent, true), 12);
        if (!v.say.note.isEmpty()) add(text(v.say.note, 15, R.color.sleep_soft, false), 12);
        if (v.tired) {
            WhyModel.Log log = find(me, v.log);
            if (log != null && !log.truth.isEmpty()) add(text("Asıl sebep: " + title(me, log.truth) + ". Not aldım.", 15, R.color.sleep_ink, true), 16);
            add(button("Claude'a sor", x -> WhyTap.ask(this)), 24);
            add(button("Mesajı kopyala", x -> copy()), 10);
            add(button("Sebep bu değildi", x -> correct(v.log)), 10);
        }
        add(button("Yeniden sor", x -> tap(v, WhyFlow.AGAIN)), v.tired ? 10 : 24);
    }

    private static WhyModel.Log find(WhyModel.Personal me, long at) {
        for (WhyModel.Log l : me.logs) if (l.at == at) return l;
        return null;
    }

    private static String title(WhyModel.Personal me, String key) {
        int i = WhyModel.indexOf(me, key);
        return i < 0 ? "Silinmiş sebep" : WhyModel.name(me, i);
    }

    private void copy() {
        ClipboardManager m = getSystemService(ClipboardManager.class);
        if (m == null) return;
        m.setPrimaryClip(ClipData.newPlainText("Yorgun musun?", WhyFlow.prompt(this, System.currentTimeMillis())));
        Toast.makeText(this, "Kopyalandı", Toast.LENGTH_SHORT).show();
    }

    /** Listeden seçer ya da kendi sebebini yazar; bu cevap ağırlıkları değiştiren tek şeydir. */
    private void correct(long at) {
        WhyModel.Personal me = WhyStore.personal(this);
        List<String> keys = new ArrayList<>(), names = new ArrayList<>();
        names.add("Listede yok, kendim yazayım");
        keys.add("");
        for (int i = me.own.size() - 1; i >= 0; i--) {
            keys.add(me.own.get(i).key);
            names.add(me.own.get(i).name);
        }
        for (int i = 0; i < WhyModel.C; i++) {
            keys.add(WhyTables.CAUSE[i]);
            names.add(WhyTables.NAME[i]);
        }
        new AlertDialog.Builder(this).setTitle("Asıl sebep neydi?").setItems(names.toArray(new String[0]), (d, i) -> {
            if (i == 0) write(at);
            else truth(at, keys.get(i));
        }).setNegativeButton("Vazgeç", null).show();
    }

    private void truth(long at, String key) {
        WhyStore.change(this, at, l -> l.truth = key);
        draw();
    }

    private void write(long at) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(12), dp(24), 0);
        EditText name = field("Sebep, ör. Uzun yol", WhyStore.NAME_MAX), help = field("Ne iyi gelir? (istersen)", WhyStore.HELP_MAX);
        box.addView(name);
        box.addView(help);
        new AlertDialog.Builder(this).setTitle("Kendi sebebin").setView(box).setPositiveButton("Kaydet", (d, w) -> {
            String key = WhyStore.own(this, name.getText().toString(), help.getText().toString());
            if (key == null) {
                Toast.makeText(this, WhyStore.clean(name.getText().toString(), 9).isEmpty() ? "Bir ad yaz" : "En çok " + WhyStore.OWN_MAX + " sebep olur, önce birini sil", Toast.LENGTH_SHORT).show();
                return;
            }
            truth(at, key);
        }).setNegativeButton("Vazgeç", null).show();
    }

    private EditText field(String hint, int max) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setFilters(new InputFilter[] {new InputFilter.LengthFilter(max)});
        return e;
    }

    private void permissions() {
        if (!WhyHealth.supported()) {
            add(text("Telefon verisi Android 14 ve üstünde okunur. Burada sadece kartlarla çalışır.", 15, R.color.sleep_accent, false), 24);
            return;
        }
        List<String> missing = WhyHealth.missing(this);
        if (!missing.isEmpty()) {
            add(text("Eksik izin: " + names(missing) + ". Onlarsız da çalışır, sadece daha çok tahmin eder.", 15, R.color.sleep_accent, false), 24);
            add(button("İzinleri aç", v -> again()), 12);
        } else if (!WhyHealth.has(this, WhyHealth.BACKGROUND)) {
            add(text("Arka plan izni kapalı: veri sadece buraya girince ve \"Yorgunum\" deyince yenilenir.", 15, R.color.sleep_accent, false), 24);
            add(button("Arka plan iznini aç", v -> again()), 12);
        }
    }

    private static String names(List<String> missing) {
        StringBuilder b = new StringBuilder();
        for (String p : missing) {
            if (b.length() > 0) b.append(", ");
            b.append(p.equals(WhyHealth.HEART) ? "nabız" : p.equals(WhyHealth.RESTING) ? "dinlenik nabız" : p.equals(WhyHealth.VARIABILITY) ? "HRV" : p.equals(WhyHealth.STEPS) ? "adım" : "uyku");
        }
        return b.toString();
    }

    private void again() {
        askedAt = SystemClock.elapsedRealtime();
        ask();
    }

    private void own(WhyModel.Personal me) {
        if (me.own.isEmpty()) return;
        add(text("Senin yazdığın sebepler", 17, R.color.sleep_ink, true), 32);
        for (WhyModel.Own o : me.own) {
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(text(o.name + (o.help.isEmpty() ? "" : ": " + o.help), 15, R.color.sleep_soft, false), new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(link("Sil", Gravity.END, v -> new AlertDialog.Builder(this).setTitle(o.name + " silinsin mi?").setPositiveButton("Sil", (d, w) -> {
                WhyStore.forget(this, o.key);
                draw();
            }).setNegativeButton("Vazgeç", null).show()), new LinearLayout.LayoutParams(dp(64), dp(48)));
            add(line, 4);
        }
    }

    private void past(WhyModel.Personal me) {
        add(text("Kayıtların", 17, R.color.sleep_ink, true), 32);
        if (me.logs.isEmpty()) {
            add(text("Henüz yok. Yorgunken de iyiyken de ara sıra bas: karşılaştırma iki taraftan 10'ar cevapla başlar.", 15, R.color.sleep_soft, false), 8);
            return;
        }
        int tired = 0;
        TreeMap<String, int[]> did = new TreeMap<>();
        for (WhyModel.Log l : me.logs) {
            if (l.tired) tired++;
            if (l.outcome != 1 && l.outcome != 2 || !l.action.contains("/")) continue;
            int[] n = did.computeIfAbsent(l.action.substring(0, l.action.indexOf('/')), k -> new int[2]);
            n[0]++;
            if (l.outcome == 1) n[1]++;
        }
        row("Yorgunum", tired + " kez");
        row("İyiyim", me.logs.size() - tired + " kez");
        for (Map.Entry<String, int[]> e : did.entrySet()) {
            int i = WhyModel.indexOf(me, e.getKey());
            row((i < 0 ? "Uyanma mahmurluğu" : WhyModel.name(me, i)) + " önerisi", e.getValue()[0] + " denemede " + e.getValue()[1] + " iyi geldi");
        }
        add(text("Son kayıtlar. Yanlışsa üstüne dokun, silinir.", 13, R.color.sleep_soft, false), 16);
        for (int i = me.logs.size() - 1; i >= Math.max(0, me.logs.size() - 8); i--) {
            WhyModel.Log l = me.logs.get(i);
            String what = !l.tired ? "İyi" : !l.truth.isEmpty() ? title(me, l.truth) : l.cause.isEmpty() ? "Yorgun, saatten" : title(me, l.cause);
            View line = row(Instant.ofEpochMilli(l.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM HH:mm", WhyText.TR)), what);
            line.setMinimumHeight(dp(44));
            line.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Bu kayıt silinsin mi?").setMessage(what).setPositiveButton("Sil", (d, w) -> {
                WhyStore.remove(this, l.at);
                draw();
            }).setNegativeButton("Vazgeç", null).show());
        }
    }

    /** Widget'ın şu an ne bildiği: eksik olan "bilinmiyor" yazar, hesaba da girmez. */
    private void data(WhyModel.Facts f) {
        String none = "bilinmiyor";
        add(text("Şu an bildiklerim", 17, R.color.sleep_ink, true), 32);
        row("Son uyku (Fitbit)", f.night == null ? none : WhyText.span(f.night.asleep));
        row("Yatakta uyanık", f.night == null ? none : WhyText.span(f.night.awake));
        row("Son 2-3 saatte adım", f.recentSteps < 0 ? none : WhyText.number(f.recentSteps));
        row("Bugünkü adım", f.todaySteps < 0 ? none : WhyText.number(f.todaySteps));
        row("Işık", f.lux < 0 ? "\"Yorgunum\" deyince ölçülür" : Math.round(f.lux) + " lux");
        row("Dışarıda hissedilen", Double.isNaN(f.feels) ? none : Math.round(f.feels) + " derece");
        row("Ekran, son iki saat", f.screenOn < 0 ? none : f.screenOn + " yoklamada açık");
        TreeMap<Long, double[]> hrv = WhyStore.parse(WhyStore.prefs(this).getString("hrv_h", ""), 1), rhr = WhyStore.parse(WhyStore.prefs(this).getString("rhr_h", ""), 1);
        TreeMap<Long, double[]> day = WhyStore.parse(WhyStore.prefs(this).getString("day_hrv", ""), 1);
        row("Huawei gece HRV", hrv.isEmpty() ? "kayıt yok" : hrv.size() + " gün");
        row("Huawei dinlenik nabız", rhr.isEmpty() ? "kayıt yok" : rhr.size() + " gün");
        row("Huawei gündüz HRV", day.isEmpty() ? "kayıt yok" : day.size() + " saat");
        String source = WhyStore.prefs(this).getString("source", "");
        row("Nabız kaynağı", source.isEmpty() ? none : WhyHealth.name(source));
        String error = WhyStore.prefs(this).getString("error", "");
        if (!error.isEmpty()) add(text("Okuma hatası, " + error, 13, R.color.sleep_accent, false), 12);
        add(button("Veriyi yenile", v -> sync(true)), 16);
    }

    private TextView link(String label, int side, View.OnClickListener onClick) {
        TextView v = text(label, 15, R.color.sleep_soft, true);
        v.setGravity(side | Gravity.CENTER_VERTICAL);
        if (!label.isEmpty()) v.setOnClickListener(onClick);
        return v;
    }

    private View row(String name, String value) {
        LinearLayout row = new LinearLayout(this);
        row.addView(text(name, 15, R.color.sleep_soft, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = text(value, 15, R.color.sleep_ink, true);
        v.setPadding(dp(12), 0, 0, 0);
        row.addView(v);
        row.setGravity(Gravity.CENTER_VERTICAL);
        add(row, 12);
        return row;
    }

    private void add(View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        page.addView(v, p);
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(sp);
        v.setTextColor(getColor(color));
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private TextView button(String label, View.OnClickListener onClick) {
        TextView v = text(label, 17, R.color.sleep_ink, true);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(52));
        v.setBackground(round(R.color.sleep_box, 26));
        v.setOnClickListener(onClick);
        return v;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(getColor(color));
        d.setCornerRadius(dp(radius));
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
