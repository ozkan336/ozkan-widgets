package com.ozkan.widgets.wave;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;

import com.ozkan.widgets.R;

/** Dalganın çizimi. Widget'ta resim olarak, ekranda doğrudan kullanılır. */
final class WaveDraw {
    private WaveDraw() {}

    /** Resim en çok bu kadar geniş: RemoteViews'ın resim bütçesi sınırlı. */
    private static final int WIDEST = 1200;

    static Bitmap bitmap(Context c, WaveModel.Wave w, long now, float widthDp, float heightDp) {
        float d = c.getResources().getDisplayMetrics().density;
        float scale = Math.min(d, WIDEST / widthDp);
        Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(widthDp * scale)), Math.max(1, Math.round(heightDp * scale)), Bitmap.Config.ARGB_8888);
        draw(c, new Canvas(b), b.getWidth(), b.getHeight(), scale, w, now, 11);
        return b;
    }

    static void draw(Context c, Canvas g, float width, float height, float d, WaveModel.Wave w, long now, float sp) {
        int ink = c.getColor(R.color.sleep_ink), soft = c.getColor(R.color.sleep_soft), accent = c.getColor(R.color.sleep_accent), ground = c.getColor(R.color.sleep_ground);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float text = sp * d * Math.min(1.3f, c.getResources().getConfiguration().fontScale);
        // Basık hücrede yazıya yer yok: sadece dalga.
        boolean labels = height > 60 * d, names = height > 78 * d && width > 200 * d;
        float side = 7 * d, top = 8 * d, bottom = height - (labels ? text * (names ? 2.5f : 1.3f) + 4 * d : 3 * d);
        long at = Math.max(w.wake, Math.min(w.end, now));
        float x = x(w, at, width, side);

        Path line = new Path();
        int steps = 160;
        for (int i = 0; i <= steps; i++) {
            long t = w.wake + (w.end - w.wake) * i / steps;
            float px = x(w, t, width, side), py = y(w, t, top, bottom);
            if (i == 0) line.moveTo(px, py);
            else line.lineTo(px, py);
        }
        Path area = new Path(line);
        area.lineTo(width - side, bottom);
        area.lineTo(side, bottom);
        area.close();

        // Uyku penceresi: arkada soluk bir şerit.
        p.setColor(alpha(soft, 0.16f));
        g.drawRoundRect(x(w, w.from[WaveModel.WINDOW], width, side), top, x(w, w.from[WaveModel.LATE], width, side), bottom, 4 * d, 4 * d, p);

        for (int part = 0; part < 2; part++) {
            boolean past = part == 0;
            g.save();
            g.clipRect(past ? 0 : x, 0, past ? x : width, height);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(0, top, 0, bottom, alpha(ink, past ? 0.1f : 0.3f), alpha(ink, 0), Shader.TileMode.CLAMP));
            g.drawPath(area, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.6f * d);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(past ? alpha(soft, 0.45f) : ink);
            g.drawPath(line, p);
            g.restore();
        }
        p.setStyle(Paint.Style.FILL);

        if (labels) labels(g, p, w, now, width, side, top, bottom, d, text, names, ink, soft);

        float cy = y(w, at, top, bottom);
        p.setColor(ground);
        g.drawCircle(x, cy, 7 * d, p);
        p.setColor(accent);
        g.drawCircle(x, cy, 5 * d, p);
    }

    /** Saatler dilimin başlangıcıdır (üstteki geri sayım ve listeyle aynı), yazı tepenin altında durur. Sıradaki önce yazılır, ona değen ötekiler yazılmaz. */
    private static void labels(Canvas g, Paint p, WaveModel.Wave w, long now, float width, float side, float top, float bottom, float d, float text, boolean names, int ink, int soft) {
        long[] when = {w.from[WaveModel.PEAK], w.from[WaveModel.DIP], w.from[WaveModel.EVENING], w.from[WaveModel.WINDOW]}, spot = {w.peak, w.dip, w.evening, when[3]};
        String[] name = {WaveText.NAME[1], WaveText.NAME[2], WaveText.NAME[3], WaveText.NAME[5]};
        int next = 0;
        while (next < 3 && (when[next] <= now || spot[next] == 0)) next++;
        float[][] used = new float[4][];
        for (int k = 0; k < 4; k++) {
            int i = (next + k) % 4;
            if (spot[i] == 0) continue;
            boolean bright = i == next && when[i] > now, gone = spot[i] <= now;
            p.setTextSize(text);
            p.setTypeface(bright ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            String clock = WaveText.clock(when[i]);
            float wide = Math.max(p.measureText(clock), names ? p.measureText(name[i]) : 0), px = x(w, spot[i], width, side);
            float mid = Math.max(wide / 2, Math.min(width - wide / 2, px));
            boolean clash = false;
            for (float[] u : used) if (u != null && mid - wide / 2 < u[1] + 5 * d && mid + wide / 2 > u[0] - 5 * d) clash = true;
            if (clash) continue;
            used[i] = new float[] {mid - wide / 2, mid + wide / 2};
            if (!gone && i < 3) {
                p.setColor(ink);
                g.drawCircle(px, y(w, spot[i], top, bottom), 3 * d, p);
            }
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(bright ? ink : gone ? alpha(soft, 0.65f) : soft);
            float base = bottom + 4 * d + text;
            if (names) g.drawText(name[i], mid, base, p);
            g.drawText(clock, mid, names ? base + text * 1.2f : base, p);
        }
    }

    private static float x(WaveModel.Wave w, long t, float width, float side) {
        return side + (width - 2 * side) * (t - w.wake) / (float) (w.end - w.wake);
    }

    private static float y(WaveModel.Wave w, long t, float top, float bottom) {
        return bottom - (bottom - top) * (float) w.level(t);
    }

    private static int alpha(int color, float a) {
        return (color & 0xFFFFFF) | Math.round(255 * a) << 24;
    }
}
