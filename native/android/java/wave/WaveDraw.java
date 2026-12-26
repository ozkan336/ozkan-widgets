package com.ozkan.widgets.wave;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.List;

/** Dalganın çizimi: arkadaki ışık ve kenardan kenara eğri. Widget'ta iki resim, ekranda doğrudan çizilir. Ölçüler 350 dp genişlik içindir, oranla küçülür. */
final class WaveDraw {
    private WaveDraw() {}

    /** Resim en çok bu kadar geniş: RemoteViews'ın resim bütçesi sınırlı. */
    private static final int WIDEST = 1200;

    static float unit(float widthDp) {
        return Math.max(0.62f, Math.min(1.15f, widthDp / 350));
    }

    static Bitmap glow(Context c, WaveShape s, long now, float widthDp, float heightDp, float cornerDp) {
        float k = Math.min(1.5f, WIDEST / widthDp);
        Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(widthDp * k)), Math.max(1, Math.round(heightDp * k)), Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b);
        Path round = new Path();
        round.addRoundRect(0, 0, b.getWidth(), b.getHeight(), cornerDp * k, cornerDp * k, Path.Direction.CW);
        glow(g, round, b.getWidth(), k * unit(widthDp), s, now);
        return b;
    }

    /** area: boyanacak alan. */
    static void glow(Canvas g, Path area, float width, float u, WaveShape s, long now) {
        double[] light = s.light(now);
        int n = WaveShape.RING.length;
        int[] colors = new int[n + 1];
        float[] at = new float[n + 1];
        for (int i = 0; i < n; i++) {
            colors[i] = 0xFF000000 | WaveShape.mix(WaveShape.GROUND, s.color(WaveShape.GLOW[i], now), light[0]);
            at[i] = WaveShape.RING[i];
        }
        colors[n] = 0xFF000000 | WaveShape.GROUND;
        at[n] = 1;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new RadialGradient(0, -14 * u, Math.max(1, (float) (width * light[1])), colors, at, Shader.TileMode.CLAMP));
        g.drawPath(area, p);
    }

    static Bitmap chart(Context c, WaveModel.Wave w, WaveShape s, long now, float widthDp, float heightDp, float cornerDp) {
        float k = Math.min(c.getResources().getDisplayMetrics().density, WIDEST / widthDp);
        Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(widthDp * k)), Math.max(1, Math.round(heightDp * k)), Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b);
        float r = cornerDp * k;
        Path round = new Path();
        round.addRoundRect(0, -2 * r, b.getWidth(), b.getHeight(), r, r, Path.Direction.CW);
        g.clipPath(round);
        chart(c, g, b.getWidth(), b.getHeight(), k * unit(widthDp), r, s, now);
        return b;
    }

    /** corner: alttaki yuvarlak köşe, saatler onun içine girmesin diye. */
    static void chart(Context c, Canvas g, float width, float height, float u, float corner, WaveShape s, long now) {
        boolean labels = height > 74 * u && width > 90 * u;
        float top = 14 * u, bottom = labels ? height - 53 * u : height * 0.8f;
        long at = Math.max(s.start(), Math.min(s.end(), now));
        int active = s.segment(at);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Dilimler: arkadaki ışığı geçiren iki yakın ton, sadece çizginin altında.
        int[][] tone = {{0x573E4A74, 0xB82A3456, 0xE0222B49}, {0x5C6C7AAA, 0xB346527E, 0xE038436A}};
        for (int i = 0; i < 9; i++) {
            if (!s.has(i)) continue;
            p.setShader(new LinearGradient(0, top, 0, height, tone[i % 2], new float[] {0, 0.62f, 1}, Shader.TileMode.CLAMP));
            g.drawPath(under(s, s.edge[i], s.edge[i + 1], width, top, bottom, height, 2.4f * u), p);
        }
        int tint = s.color(WaveShape.UNDER, at);
        p.setShader(new LinearGradient(0, top, 0, top + (height - top) * 0.66f, 0x6B000000 | tint, tint, Shader.TileMode.CLAMP));
        g.drawPath(under(s, s.edge[active], s.edge[active + 1], width, top, bottom, height, 2.4f * u), p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4.6f * u);
        p.setStrokeJoin(Paint.Join.ROUND);
        if (active > 0) {
            p.setColor(0x57FFFFFF);
            g.drawPath(line(s, s.start(), s.edge[active], width, top, bottom), p);
        }
        if (active < 8) {
            p.setColor(0xFF000000);
            p.setShader(colors(s, WaveShape.LATER, width));
            g.drawPath(line(s, s.edge[active + 1], s.end(), width, top, bottom), p);
        }
        p.setColor(0xFF000000);
        p.setShader(colors(s, WaveShape.LINE, width));
        p.setStrokeCap(Paint.Cap.ROUND);
        g.drawPath(line(s, s.edge[active], s.edge[active + 1], width, top, bottom), p);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);

        // Uçlarda nokta yarım kalmasın diye kenardan kendi yarıçapı kadar içeride durur.
        long in = (long) (8.6f * u / width * (s.end() - s.start())), dot = Math.max(s.start() + in, Math.min(s.end() - in, at));
        float x = x(s, dot, width), y = y(s, dot, top, bottom);
        int own = s.color(WaveShape.LINE, at);
        p.setColor(0x33000000 | own);
        g.drawCircle(x, y, 13 * u, p);
        p.setColor(0xFF000000 | own);
        g.drawCircle(x, y, 7.6f * u, p);
        p.setColor(0xFF000000 | WaveShape.mix(own, 0xFFFFFF, 0.82));
        g.drawCircle(x, y, 3.6f * u, p);

        if (labels) labels(c, g, p, s, at, active, width, height, u, corner);
    }

    /** Ad, altında başlangıç, onun altında bitiş. İçinde olunan ya da sıradaki önce yazılır, ona değen ötekiler yazılmaz. */
    private static void labels(Context c, Canvas g, Paint p, WaveShape s, long now, int active, float width, float height, float u, float corner) {
        String[] name = {"Zirve", "Dip", "Zirve", "Uyku"};
        float font = Math.max(1, Math.min(1.12f, c.getResources().getConfiguration().fontScale));
        p.setTextAlign(Paint.Align.CENTER);
        float[][] used = new float[4][];
        // En alttaki satırın hizasında köşenin içeri girdiği kadar kenardan uzak dur.
        float up = corner - 9 * u, side = Math.max(7 * u, up > 0 ? corner - (float) Math.sqrt(corner * corner - up * up) + 3 * u : 0);
        int first = Math.min(3, active / 2);
        for (int k = 0; k < 4; k++) {
            int i = (first + k) % 4, seg = 2 * i + 1;
            if (!s.has(seg)) continue;
            boolean on = seg == active, past = now >= s.edge[seg + 1];
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            p.setTextSize(12 * u * font);
            float half = p.measureText(name[i]) / 2;
            Paint times = new Paint(p);
            times.setTypeface(Typeface.DEFAULT);
            times.setTextSize(11 * u * font);
            half = Math.max(half, times.measureText("00:00") / 2);
            float mid = (x(s, s.edge[seg], width) + x(s, s.edge[seg + 1], width)) / 2;
            mid = Math.max(half + side, Math.min(width - half - side, mid));
            boolean clash = false;
            for (float[] o : used) if (o != null && mid - half < o[1] + 4 * u && mid + half > o[0] - 4 * u) clash = true;
            if (clash) continue;
            used[i] = new float[] {mid - half, mid + half};
            int quiet = past ? 0x85D6DEF5 : 0xD6DEE5F8;
            p.setColor(on ? 0xFF000000 | WaveShape.LINE[WaveShape.kind(seg)] : quiet);
            g.drawText(name[i], mid, height - 35 * u, p);
            times.setColor(on ? 0xFFFFFFFF : quiet);
            g.drawText(WaveText.clock(s.edge[seg]), mid, height - 21.5f * u, times);
            g.drawText(WaveText.clock(s.edge[seg + 1]), mid, height - 9 * u, times);
        }
    }

    private static Shader colors(WaveShape s, int[] palette, float width) {
        List<long[]> stops = s.stops();
        int[] color = new int[stops.size()];
        float[] at = new float[stops.size()];
        for (int i = 0; i < color.length; i++) {
            color[i] = 0xFF000000 | palette[(int) stops.get(i)[1]];
            at[i] = Math.max(i == 0 ? 0 : at[i - 1], x(s, stops.get(i)[0], 1));
        }
        return new LinearGradient(0, 0, width, 0, color, at, Shader.TileMode.CLAMP);
    }

    private static Path line(WaveShape s, long a, long b, float width, float top, float bottom) {
        Path path = new Path();
        boolean open = a == s.start();
        if (open) path.moveTo(-width * 0.03f, y(s, a, top, bottom));
        walk(path, s, a, b, width, top, bottom, 0, !open);
        if (b == s.end()) path.lineTo(width * 1.03f, y(s, b, top, bottom));
        return path;
    }

    private static Path under(WaveShape s, long a, long b, float width, float top, float bottom, float floor, float drop) {
        Path path = new Path();
        walk(path, s, a, b, width, top, bottom, drop, true);
        path.lineTo(x(s, b, width), floor);
        path.lineTo(x(s, a, width), floor);
        path.close();
        return path;
    }

    private static void walk(Path path, WaveShape s, long a, long b, float width, float top, float bottom, float drop, boolean move) {
        int n = (int) Math.max(1, (b - a) / (6 * WaveModel.MIN));
        for (int i = 0; i <= n; i++) {
            long t = a + (b - a) * i / n;
            float x = x(s, t, width), y = y(s, t, top, bottom) + drop;
            if (i == 0 && move) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
    }

    private static float x(WaveShape s, long t, float width) {
        return width * (t - s.start()) / (float) (s.end() - s.start());
    }

    private static float y(WaveShape s, long t, float top, float bottom) {
        return bottom - (bottom - top) * (float) s.level(t);
    }
}
