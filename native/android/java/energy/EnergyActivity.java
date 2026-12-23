package com.ozkan.widgets.energy;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.ozkan.widgets.R;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Widget'a dokununca açılır: izinler, büyük eğri, puanlama, etiketler, bugünün etkenleri, öğrenme durumu, nabız sıklığı testi. */
public class EnergyActivity extends Activity {
    private LinearLayout page;
    private boolean asked, busy;
    private long askedAt;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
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
        draw();
        sync(false);
    }

    private void sync(boolean probe) {
        if (busy) return;
        busy = true;
        EnergyHealth.sync(this, probe, () -> {
            busy = false;
            if (!isDestroyed()) draw();
        });
    }

    /** Önce beden verileri tek pencerede, sonra arka planda okuma. */
    private void ask() {
        if (!EnergyHealth.supported()) return;
        asked = true;
        List<String> missing = EnergyHealth.missing(this);
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), 1);
        else if (!EnergyHealth.has(this, EnergyHealth.BACKGROUND)) requestPermissions(new String[] {EnergyHealth.BACKGROUND}, 2);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        long took = SystemClock.elapsedRealtime() - askedAt;
        askedAt = 0;
        if (code == 3) {
            // İki kez reddedilmişse pencere hiç açılmaz: bildirim ayarına gönder.
            if (!EnergyAsk.allowed(this) && took < 700) notificationSettings();
            draw();
            return;
        }
        boolean granted = code == 1 ? EnergyHealth.missing(this).isEmpty() : EnergyHealth.has(this, EnergyHealth.BACKGROUND);
        if (code == 1 && EnergyHealth.has(this, EnergyHealth.SLEEP) && !EnergyHealth.has(this, EnergyHealth.BACKGROUND)) ask2();
        // İki kez reddedilen izni sistem pencere açmadan geri çevirir: o zaman ayar sayfası açılır.
        else if (!granted && took < 700) manage();
        draw();
        sync(true);
    }

    private void ask2() {
        requestPermissions(new String[] {EnergyHealth.BACKGROUND}, 2);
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
        EnergyModel.Forecast f = EnergyStore.forecast(this);
        page.removeAllViews();
        List<String> missing = EnergyHealth.missing(this);
        boolean sleep = EnergyHealth.has(this, EnergyHealth.SLEEP);

        add(text("Enerji", 17, R.color.sleep_soft, false), 0);
        add(text(f.ready ? String.valueOf(Math.round(f.now)) : sleep ? "Veri yok" : "İzin gerekli", 52, R.color.sleep_ink, true), 4);
        String note = !EnergyHealth.supported() ? "Bu widget Android 14 ve üstünde çalışır."
            : !sleep ? "Tahminin temeli uyku. Health Connect'te uyku, nabız, dinlenik nabız, HRV ve adım okumaya izin ver."
            : !f.ready ? "Health Connect'te son iki haftadan uyku kaydı yok. Google Health'in Health Connect'e yazdığından emin ol."
            : next(f) + (f.fresh ? "" : " Dün gecenin verisi gelmedi, her zamanki uykun varsayıldı.");
        add(text(note, 17, R.color.sleep_soft, false), 8);

        if (EnergyHealth.supported() && !missing.isEmpty()) {
            if (sleep) add(text("Eksik izin: " + names(missing) + ". Onlarsız da çalışır, daha kaba tahmin eder.", 15, R.color.energy_peak, false), 20);
            add(button("İzinleri aç", v -> again()), 16);
        } else if (EnergyHealth.supported() && !EnergyHealth.has(this, EnergyHealth.BACKGROUND)) {
            add(text("Arka plan izni kapalı: widget sadece buraya girince yenilenir.", 15, R.color.energy_peak, false), 20);
            add(button("Arka plan iznini aç", v -> again()), 12);
        }

        if (f.ready) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(190));
            p.topMargin = dp(24);
            page.addView(new Chart(this, f), p);

            add(text("Şu an enerjin kaç?", 17, R.color.sleep_ink, true), 28);
            add(rating(f), 12);
            add(text("1 bitik, 5 zımba gibi. Yanlış bastıysan 15 dakika içinde doğrusuna bas; aynısına basarsan silinir. 15 dakikadan sonra her basış yeni kayıt.", 13, R.color.sleep_soft, false), 8);

            tagging();

            add(text("Şu anı ne etkiliyor", 17, R.color.sleep_ink, true), 28);
            if (f.reasons.isEmpty()) add(text("Belirgin bir etken yok, eğri uyku saatinden geliyor.", 15, R.color.sleep_soft, false), 12);
            for (EnergyModel.Reason r : f.reasons) row(EnergyWidgetProvider.reason(this, r), EnergyWidgetProvider.signed(r.points));

            learning(f);
            asking();
        }
        pulse();
        add(text("Sağlık verin ve puanların sadece bu telefonda durur. Dışarı giden tek istek Çerkezköy'ün hava tahmini.", 13, R.color.sleep_soft, false), 24);
    }

    private static String next(EnergyModel.Forecast f) {
        String dip = "dip " + EnergyWidgetProvider.clock(f.dip) + " (" + Math.round(f.dipValue) + ")", peak = "zirve " + EnergyWidgetProvider.clock(f.peak) + " (" + Math.round(f.peakValue) + ")";
        if (f.dip < 0 && f.peak < 0) return "Bugünün dip ve zirveleri geride kaldı.";
        if (f.dip < 0) return "Sıradaki " + peak + ".";
        if (f.peak < 0) return "Sıradaki " + dip + ".";
        return "Sıradaki " + (f.dip < f.peak ? dip + ", sonra " + peak : peak + ", sonra " + dip) + ".";
    }

    private static String names(List<String> missing) {
        StringBuilder b = new StringBuilder();
        for (String p : missing) {
            if (b.length() > 0) b.append(", ");
            b.append(p.equals(EnergyHealth.HEART) ? "nabız" : p.equals(EnergyHealth.RESTING) ? "dinlenik nabız" : p.equals(EnergyHealth.VARIABILITY) ? "HRV" : p.equals(EnergyHealth.STEPS) ? "adım" : "uyku");
        }
        return b.toString();
    }

    private void again() {
        askedAt = SystemClock.elapsedRealtime();
        ask();
    }

    private View rating(EnergyModel.Forecast f) {
        LinearLayout row = new LinearLayout(this);
        for (int i = 1; i <= 5; i++) {
            int value = i;
            boolean on = f.ratedNow == i;
            TextView b = text(String.valueOf(i), 20, on ? R.color.sleep_on_accent : R.color.sleep_ink, true);
            b.setGravity(Gravity.CENTER);
            b.setContentDescription("Enerjim 5 üzerinden " + i);
            b.setBackground(round(on ? R.color.energy_now : R.color.sleep_box, 16));
            b.setOnClickListener(v -> {
                EnergyWidgetProvider.rate(this, value);
                draw();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(56), 1);
            if (i > 1) p.setMarginStart(dp(8));
            row.addView(b, p);
        }
        return row;
    }

    private void asking() {
        boolean on = EnergyAsk.on(this), allowed = EnergyAsk.allowed(this);
        add(text("Bana sor", 17, R.color.sleep_ink, true), 28);
        add(text(!on ? "Kapalı. Açarsan uyanışına göre günde 4 kez bildirimle sorar." : !allowed ? "Bildirim izni kapalı, soramıyor."
            : "Uyanışından 2, 5,5, 9 ve 12,5 saat sonra bildirimle sorar. Yakında puan verdiysen o seferi atlar, gece yarısından sonra sormaz.", 15, R.color.sleep_soft, false), 8);
        if (on && !allowed) add(button("Bildirim iznini aç", v -> {
            askedAt = SystemClock.elapsedRealtime();
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 3);
            else notificationSettings();
        }), 12);
        add(button(on ? "Sormayı kapat" : "Sormayı aç", v -> {
            EnergyAsk.turn(this, !on);
            draw();
        }), 12);
    }

    private void notificationSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        } catch (RuntimeException ignored) {
            // bu telefonda açılamıyor
        }
    }

    private void tagging() {
        long now = System.currentTimeMillis();
        List<EnergyStore.Tag> tags = EnergyStore.tags(this);
        List<EnergyModel.Event> all = EnergyStore.events(this);
        add(text("Etiketler", 17, R.color.sleep_ink, true), 28);
        add(text(tags.isEmpty() ? "Enerjini etkileyen ne varsa kendin yaz: spor, kahve, duş, halı saha. Birkaç kullanımdan sonra sende ne yaptığını öğrenir."
            : "Yaparken bas; süren bir şeyse bitince yine bas. Adını değiştirmek ya da silmek için basılı tut.", 13, R.color.sleep_soft, false), 8);

        LinearLayout row = null;
        for (int i = 0; i <= tags.size(); i++) {
            EnergyStore.Tag tag = i < tags.size() ? tags.get(i) : null;
            boolean on = tag != null && EnergyStore.active(all, tag.id, now);
            TextView b = text(tag == null ? "+ Yeni etiket" : tag.name, 15, on ? R.color.sleep_on_accent : tag == null ? R.color.energy_now : R.color.sleep_ink, true);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setEllipsize(TextUtils.TruncateAt.END);
            b.setPadding(dp(10), 0, dp(10), 0);
            b.setBackground(round(on ? R.color.energy_now : R.color.sleep_box, 16));
            b.setOnClickListener(v -> {
                if (tag == null) create();
                else tap(tag);
            });
            if (tag != null) b.setOnLongClickListener(v -> {
                manage(tag);
                return true;
            });
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                add(row, i == 0 ? 12 : 8);
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
            if (i % 2 == 1) p.setMarginStart(dp(8));
            row.addView(b, p);
        }
        if (tags.size() % 2 == 0) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
            p.setMarginStart(dp(8));
            row.addView(new View(this), p);
        }

        boolean first = true;
        for (int i = all.size() - 1; i >= 0; i--) {
            EnergyModel.Event e = all.get(i);
            if (now - e.start > EnergyModel.DAY) break;
            if (first) add(text("Son 24 saat. Saati düzeltmek için üstüne dokun.", 13, R.color.sleep_soft, false), 16);
            first = false;
            String name = EnergyStore.tagName(this, e.tag);
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = text(name, 15, R.color.sleep_soft, false);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            line.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(chip(EnergyWidgetProvider.clock(e.start), name + " başlangıcını değiştir", v -> pick(e, true)));
            if (e.timed) line.addView(chip(e.end > 0 ? EnergyWidgetProvider.clock(e.end) : e.running(now) ? "sürüyor" : "bitiş?", name + " bitişini değiştir", v -> pick(e, false)));
            line.addView(chip("Sil", name + " kaydını sil", v -> replace(e, null)));
            add(line, 8);
        }
    }

    private void tap(EnergyStore.Tag tag) {
        Toast.makeText(this, EnergyStore.tap(this, tag, System.currentTimeMillis()), Toast.LENGTH_SHORT).show();
        EnergyWidgetProvider.tagged(this);
        draw();
    }

    private EditText nameBox(String value) {
        EditText name = new EditText(this);
        name.setHint("Adı, ör. Halı saha");
        name.setText(value);
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setFilters(new InputFilter[] {new InputFilter.LengthFilter(EnergyStore.NAME_MAX)});
        return name;
    }

    private void create() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(12), dp(24), 0);
        EditText name = nameBox("");
        box.addView(name);
        RadioGroup kind = new RadioGroup(this);
        RadioButton timed = new RadioButton(this), once = new RadioButton(this);
        timed.setText("Süren: spor, oyun gibi");
        once.setText("Anlık: kahve, yemek gibi");
        timed.setId(View.generateViewId());
        once.setId(View.generateViewId());
        for (RadioButton b : new RadioButton[] {timed, once}) {
            b.setTextSize(16);
            b.setMinHeight(dp(48));
            kind.addView(b);
        }
        kind.check(timed.getId());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(8);
        box.addView(kind, p);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Yeni etiket").setView(box)
            .setPositiveButton("Ekle ve kaydet", (x, w) -> created(name, timed.isChecked(), true))
            .setNegativeButton("Sadece ekle", (x, w) -> created(name, timed.isChecked(), false))
            .create();
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        name.requestFocus();
    }

    private void created(EditText name, boolean timed, boolean start) {
        int before = EnergyStore.tags(this).size();
        EnergyStore.Tag tag = EnergyStore.add(this, name.getText().toString(), timed);
        if (tag == null) {
            Toast.makeText(this, before >= EnergyModel.TAGS ? "En çok " + EnergyModel.TAGS + " etiket olur, önce birini sil" : "Etikete bir ad yaz", Toast.LENGTH_SHORT).show();
        } else if (start && !EnergyStore.active(EnergyStore.events(this), tag.id, System.currentTimeMillis())) {
            tap(tag); // zaten sürüyorsa dokunuş onu bitirirdi
            return;
        }
        draw();
    }

    private void manage(EnergyStore.Tag tag) {
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(24), dp(12), dp(24), 0);
        EditText name = nameBox(tag.name);
        box.addView(name, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle(tag.name).setView(box)
            .setPositiveButton("Adını değiştir", (x, w) -> {
                if (!EnergyStore.rename(this, tag, name.getText().toString())) Toast.makeText(this, "Bu ad boş ya da başka etikette var", Toast.LENGTH_SHORT).show();
                EnergyWidgetProvider.tagged(this);
                draw();
            })
            .setNegativeButton("Sil", (x, w) -> new AlertDialog.Builder(this).setTitle(tag.name + " silinsin mi?").setMessage("Bütün kayıtları ve öğrenilen etkisi de gider.")
                .setPositiveButton("Sil", (y, z) -> {
                    EnergyStore.delete(this, tag);
                    EnergyWidgetProvider.tagged(this);
                    draw();
                }).setNegativeButton("Vazgeç", null).show())
            .show();
    }

    private TextView chip(String label, String says, View.OnClickListener onClick) {
        TextView v = text(label, 15, R.color.sleep_ink, true);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(44));
        v.setMinWidth(dp(56));
        v.setPadding(dp(12), 0, dp(12), 0);
        v.setBackground(round(R.color.sleep_box, 14));
        v.setContentDescription(says);
        v.setOnClickListener(onClick);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMarginStart(dp(6));
        v.setLayoutParams(p);
        return v;
    }

    /** Kaydı yenisiyle değiştirir; with null ise siler. */
    private void replace(EnergyModel.Event old, EnergyModel.Event with) {
        List<EnergyModel.Event> all = EnergyStore.events(this);
        for (int i = 0; i < all.size(); i++) {
            EnergyModel.Event e = all.get(i);
            if (e.tag != old.tag || e.start != old.start || e.end != old.end) continue;
            all.remove(i);
            break;
        }
        if (with != null) all.add(with);
        EnergyStore.saveEvents(this, all);
        EnergyWidgetProvider.updateAll(this);
        draw();
    }

    private void pick(EnergyModel.Event e, boolean start) {
        ZonedDateTime from = EnergyWidgetProvider.local(start ? e.start : e.end > 0 ? e.end : System.currentTimeMillis());
        new TimePickerDialog(this, (v, hour, minute) -> {
            long now = System.currentTimeMillis();
            EnergyModel.Event with = moved(e, start, hour, minute, now);
            if (with == null) Toast.makeText(this, "Bu saat olmuyor: bitiş başlangıçtan sonra ve şu andan önce olmalı", Toast.LENGTH_LONG).show();
            else replace(e, with);
        }, from.getHour(), from.getMinute(), true).show();
    }

    /** Seçilen saate göre yeni kayıt; saat mantıksızsa null. Başlangıç geçmişteki en yakın o saat, bitiş başlangıçtan sonraki ilk o saattir. */
    static EnergyModel.Event moved(EnergyModel.Event e, boolean start, int hour, int minute, long now) {
        ZonedDateTime at = EnergyWidgetProvider.local(start ? now : e.start).withHour(hour).withMinute(minute).withSecond(0).withNano(0);
        long t = at.toInstant().toEpochMilli();
        if (start && t > now) t = at.minusDays(1).toInstant().toEpochMilli();
        if (!start && t <= e.start) t = at.plusDays(1).toInstant().toEpochMilli();
        long from = start ? t : e.start, to = start ? e.end : t;
        if (to > now || to > 0 && (to <= from || to - from > EnergyModel.DAY / 2)) return null;
        return new EnergyModel.Event(e.tag, e.timed, from, to);
    }

    private void learning(EnergyModel.Forecast f) {
        List<EnergyModel.Rating> all = EnergyStore.ratings(this);
        add(text("Seni öğrenme", 17, R.color.sleep_ink, true), 28);
        row("Verdiğin puan", String.valueOf(all.size()));
        int miss = EnergyStore.miss(all);
        if (miss >= 0) row("Ortalama şaşma (son " + Math.min(20, all.size()) + ")", miss + " / 100");
        double[] w = f.weights.mean, sd = f.weights.sd;
        // Sadece verinin gerçekten değiştirdiği şeyler yazılır: belirsizliği daralmış ve sıfırdan ayrılmış olanlar.
        if (all.size() >= EnergyModel.LEARNED_AT && Math.abs(w[EnergyModel.PHASE]) > sd[EnergyModel.PHASE]) {
            int minutes = (int) Math.round(Math.abs(w[EnergyModel.PHASE]) * 12) * 5;
            row("Eğrin beklenenden", minutes + " dk " + (w[EnergyModel.PHASE] > 0 ? "geç" : "erken"));
        }
        int[] kinds = {EnergyModel.LIGHT, EnergyModel.TEMP, EnergyModel.PRESSURE};
        String[] says = {"Bol gün ışığı", "Aşırı sıcak ya da soğuk", "Basınç artışı"};
        for (int i = 0; i < kinds.length; i++) {
            int k = kinds[i];
            if (sd[k] < 0.7 * EnergyModel.SPREAD[k] && Math.abs(w[k]) > 1.5 * sd[k]) row(says[i], EnergyWidgetProvider.signed(w[k]));
        }
        int[] uses = new int[EnergyModel.TAGS];
        for (EnergyModel.Event e : EnergyStore.events(this)) uses[e.tag]++;
        for (EnergyStore.Tag t : EnergyStore.tags(this)) {
            if (uses[t.id] == 0) continue;
            String during = effect(w, sd, EnergyModel.BASE + 2 * t.id), after = effect(w, sd, EnergyModel.BASE + 2 * t.id + 1);
            row(t.name + ", " + uses[t.id] + " kez", during == null && after == null ? "öğreniyor"
                : (during == null ? "" : (t.timed ? "sırasında " : "ilk saat ") + during) + (during != null && after != null ? ", " : "") + (after == null ? "" : "sonra " + after));
        }
        if (all.size() < EnergyModel.LEARNED_AT) add(text("İlk " + EnergyModel.LEARNED_AT + " puana kadar eğri çoğunlukla genel uyku modeline dayanır. Günün farklı saatlerinde puan verirsen daha hızlı öğrenir.", 13, R.color.sleep_soft, false), 12);
        for (int i = all.size() - 1; i >= Math.max(0, all.size() - 5); i--) {
            EnergyModel.Rating r = all.get(i);
            row(EnergyWidgetProvider.local(r.at).format(DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.forLanguageTag("tr"))), "sen " + r.value + ", tahmin " + String.format(Locale.forLanguageTag("tr"), "%.1f", Math.max(1, Math.min(5, (r.shown - 10) / 20 + 1))));
        }
    }

    /** Etki ancak belirsizliği daralmış ve sıfırdan ayrılmışsa yazılır. */
    private static String effect(double[] w, double[] sd, int i) {
        return sd[i] < 0.7 * EnergyModel.SPREAD[i] && Math.abs(w[i]) > 1.5 * sd[i] ? EnergyWidgetProvider.signed(w[i]) : null;
    }

    private void pulse() {
        if (!EnergyHealth.has(this, EnergyHealth.HEART)) return;
        add(text("Nabız kaydı testi, son 24 saat", 17, R.color.sleep_ink, true), 28);
        String raw = EnergyStore.prefs(this).getString("probe", ""), source = EnergyStore.prefs(this).getString("source", "");
        long at = EnergyStore.prefs(this).getLong("probe_at", 0);
        if (raw.isEmpty()) add(text(at == 0 ? "Henüz ölçülmedi." : "Son 24 saatte hiç nabız kaydı yok.", 15, R.color.sleep_soft, false), 12);
        for (String line : raw.split("\n")) {
            String[] p = line.split("\\|");
            if (p.length != 5) continue;
            add(text(EnergyHealth.name(p[0]) + (p[0].equals(source) ? " (kullanılan)" : ""), 15, R.color.energy_now, true), 12);
            row("Ölçüm", p[1]);
            row("Verisi olan saat", p[2] + " / 24");
            row("Ölçüm aralığı, tipik", span(Long.parseLong(p[3])));
            row("En uzun boşluk", span(Long.parseLong(p[4])));
        }
        String error = EnergyStore.prefs(this).getString("error", "");
        if (!error.isEmpty()) add(text("Okuma hatası, " + error, 13, R.color.energy_dip, false), 12);
        add(button("Testi yenile", v -> sync(true)), 16);
    }

    private static String span(long s) {
        return s < 90 ? s + " sn" : s < 5400 ? Math.round(s / 60.0) + " dk" : s / 3600 + " sa " + s % 3600 / 60 + " dk";
    }

    private void row(String name, String value) {
        LinearLayout row = new LinearLayout(this);
        row.addView(text(name, 15, R.color.sleep_soft, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = text(value, 15, R.color.sleep_ink, true);
        v.setPadding(dp(12), 0, 0, 0);
        row.addView(v);
        add(row, 12);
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

    /** Widget'taki çubukların büyüğü: üstünde değer, altında saat. */
    private static final class Chart extends View {
        private final EnergyModel.Forecast f;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Chart(Context c, EnergyModel.Forecast f) {
            super(c);
            this.f = f;
            setContentDescription("Saat saat enerji tahmini, şu an " + Math.round(f.now));
        }

        @Override
        protected void onDraw(Canvas g) {
            float d = getResources().getDisplayMetrics().density, step = getWidth() / (float) EnergyModel.BARS;
            float top = 20 * d, bottom = getHeight() - 20 * d;
            int dip = EnergyWidgetProvider.barOf(f, f.dip), peak = EnergyWidgetProvider.barOf(f, f.peak);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(Math.min(12 * d, step * 0.72f));
            for (int i = 0; i < EnergyModel.BARS; i++) {
                int color = i < f.nowBar ? R.color.energy_past : i == f.nowBar ? R.color.energy_now : i == dip ? R.color.energy_dip : i == peak ? R.color.energy_peak : R.color.energy_next;
                paint.setColor(getContext().getColor(color));
                float x = i * step, y = bottom - (bottom - top) * (float) (f.bars[i] / 100);
                g.drawRoundRect(x + d, y, x + step - d, bottom, 3 * d, 3 * d, paint);
                paint.setColor(getContext().getColor(i == f.nowBar ? R.color.sleep_ink : R.color.sleep_soft));
                g.drawText(String.valueOf(Math.round(f.bars[i])), x + step / 2, y - 4 * d, paint);
                if (i % 2 == 0) g.drawText(String.format(Locale.ROOT, "%02d", EnergyWidgetProvider.local(f.barStart + i * EnergyModel.HOUR).getHour()), x + step / 2, getHeight() - 4 * d, paint);
            }
        }
    }
}
