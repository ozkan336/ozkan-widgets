package com.ozkan.widgets.energy;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.TreeMap;

/** Çerkezköy'ün saatlik havası (Open-Meteo, anahtarsız). Dışarı giden tek şey ilçenin sabit koordinatı. */
final class EnergyWeather {
    private EnergyWeather() {}

    private static final String FROM = "https://api.open-meteo.com/v1/forecast?latitude=41.29&longitude=28.00"
        + "&hourly=apparent_temperature,surface_pressure,shortwave_radiation&past_days=2&forecast_days=3&timeformat=unixtime&timezone=GMT";
    private static final long EVERY = 2 * EnergyModel.HOUR;

    static void refresh(Context c, Runnable then) {
        long now = System.currentTimeMillis();
        if (now - EnergyStore.prefs(c).getLong("weather_at", 0) < EVERY) {
            then.run();
            return;
        }
        new Thread(() -> {
            try {
                TreeMap<Long, double[]> hours = parse(download());
                if (!hours.isEmpty()) {
                    EnergyStore.put(c, "weather", hours);
                    EnergyStore.prefs(c).edit().putLong("weather_at", now).apply();
                }
            } catch (Exception e) {
                Log.w("EnergyWeather", "hava alınamadı", e); // internet yoksa eldeki tahmin sürer
            }
            c.getMainExecutor().execute(then);
        }).start();
    }

    static TreeMap<Long, double[]> parse(String json) throws Exception {
        JSONObject h = new JSONObject(json).getJSONObject("hourly");
        JSONArray time = h.getJSONArray("time"), temp = h.getJSONArray("apparent_temperature"), press = h.getJSONArray("surface_pressure"), sun = h.getJSONArray("shortwave_radiation");
        TreeMap<Long, double[]> out = new TreeMap<>();
        for (int i = 0; i < time.length(); i++) {
            if (temp.isNull(i) || press.isNull(i) || sun.isNull(i)) continue;
            out.put(time.getLong(i) / 3600, new double[] {temp.getDouble(i), press.getDouble(i), sun.getDouble(i)});
        }
        return out;
    }

    private static String download() throws Exception {
        HttpURLConnection http = (HttpURLConnection) new URL(FROM).openConnection();
        http.setConnectTimeout(3000);
        http.setReadTimeout(3000);
        try (InputStream in = http.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] part = new byte[8192];
            for (int n; (n = in.read(part)) > 0; ) out.write(part, 0, n);
            return out.toString("UTF-8");
        } finally {
            http.disconnect();
        }
    }
}
