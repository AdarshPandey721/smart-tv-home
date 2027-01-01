package com.adarsh.tvvoice;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Optional, zero-dependency Open-Meteo weather lookup for voice queries ("weather" / "mausam").
 * Reads location strictly from SharedPreferences("tv_voice_prefs") or
 * /sdcard/Android/data/com.adarsh.tvvoice/files/config.json — zero hardcoded cities or coordinates.
 */
final class WeatherLookup {
    static final long REFRESH_MS = 15 * 60_000L;
    private static final int TIMEOUT_MS = 8_000;
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();

    private static String cachedKey = "";
    private static String cachedLine = "";
    private static long cachedAtMs = 0L;

    private WeatherLookup() {}

    static final class LocationConfig {
        final String city;
        final String lat;
        final String lon;

        LocationConfig(String city, String lat, String lon) {
            this.city = city == null ? "" : city.trim();
            this.lat = lat == null ? "" : lat.trim();
            this.lon = lon == null ? "" : lon.trim();
        }

        boolean isValid() {
            return !city.isEmpty() || (!lat.isEmpty() && !lon.isEmpty());
        }
    }

    static LocationConfig loadConfig(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences("tv_voice_prefs", Context.MODE_PRIVATE);
        String city = prefs.getString("weather_city", "");
        String lat = prefs.getString("weather_lat", "");
        String lon = prefs.getString("weather_lon", "");
        LocationConfig fromPrefs = new LocationConfig(city, lat, lon);
        if (fromPrefs.isValid()) return fromPrefs;

        File extDir = ctx.getExternalFilesDir(null);
        if (extDir != null) {
            File cfg = new File(extDir, "config.json");
            if (cfg.isFile() && cfg.length() > 0 && cfg.length() <= 65536) {
                try (InputStream in = new FileInputStream(cfg);
                     ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    JSONObject json = new JSONObject(out.toString(StandardCharsets.UTF_8.name()));
                    return new LocationConfig(
                            json.optString("weather_city", ""),
                            coordString(json, "weather_lat"),
                            coordString(json, "weather_lon")
                    );
                } catch (Exception ignored) {
                    // Fall through to empty config
                }
            }
        }
        return new LocationConfig("", "", "");
    }

    static void fetch(Context ctx, Handler mainHandler, Consumer<String> callback) {
        LocationConfig cfg = loadConfig(ctx);
        if (!cfg.isValid()) {
            mainHandler.post(() -> callback.accept("Set weather_city in TV Voice config"));
            return;
        }
        String key = cfg.city + "|" + cfg.lat + "|" + cfg.lon;
        long now = System.currentTimeMillis();
        if (key.equals(cachedKey) && !cachedLine.isEmpty() && (now - cachedAtMs) < REFRESH_MS) {
            String cached = cachedLine;
            mainHandler.post(() -> callback.accept(cached));
            return;
        }

        EXEC.execute(() -> {
            try {
                double lat = parseDouble(cfg.lat);
                double lon = parseDouble(cfg.lon);
                String displayCity = cfg.city;

                if ((Double.isNaN(lat) || Double.isNaN(lon)) && !cfg.city.isEmpty()) {
                    double[] coords = geocode(cfg.city);
                    if (coords == null) {
                        mainHandler.post(() -> callback.accept("Weather location not found"));
                        return;
                    }
                    lat = coords[0];
                    lon = coords[1];
                }
                if (Double.isNaN(lat) || Double.isNaN(lon)) {
                    mainHandler.post(() -> callback.accept("Set weather_city in TV Voice config"));
                    return;
                }

                String url = String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code&timezone=auto",
                        lat, lon);
                String body = httpGet(url);
                if (body == null) {
                    mainHandler.post(() -> callback.accept("Weather unavailable right now"));
                    return;
                }

                JSONObject current = new JSONObject(body).optJSONObject("current");
                if (current == null || !current.has("temperature_2m")) {
                    mainHandler.post(() -> callback.accept("Weather unavailable right now"));
                    return;
                }
                long temp = Math.round(current.getDouble("temperature_2m"));
                String condition = conditionLabel(current.optInt("weather_code", -1));
                String line = displayCity.isEmpty()
                        ? temp + "°  ·  " + condition
                        : displayCity + "  ·  " + temp + "°  ·  " + condition;

                cachedKey = key;
                cachedLine = line;
                cachedAtMs = System.currentTimeMillis();
                mainHandler.post(() -> callback.accept(line));
            } catch (Exception ignored) {
                mainHandler.post(() -> callback.accept("Weather unavailable right now"));
            }
        });
    }

    private static double[] geocode(String city) throws Exception {
        String encoded = URLEncoder.encode(city, StandardCharsets.UTF_8.name());
        String body = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=" + encoded + "&count=1&format=json");
        if (body == null) return null;
        JSONArray results = new JSONObject(body).optJSONArray("results");
        if (results == null || results.length() == 0) return null;
        JSONObject first = results.getJSONObject(0);
        return new double[]{ first.getDouble("latitude"), first.getDouble("longitude") };
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setRequestProperty("User-Agent", "tv-voice/1.0");
        try {
            if (conn.getResponseCode() != 200) return null;
            try (InputStream in = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[2048];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            conn.disconnect();
        }
    }

    private static String coordString(JSONObject json, String key) {
        Object v = json.opt(key);
        if (v instanceof Number) return String.valueOf(v);
        if (v instanceof String) return ((String) v).trim();
        return "";
    }

    private static double parseDouble(String s) {
        if (s == null || s.isEmpty()) return Double.NaN;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static String conditionLabel(int code) {
        if (code == 0) return "Clear";
        if (code == 1 || code == 2) return "Partly Cloudy";
        if (code == 3) return "Cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) return "Rain";
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return "Snow";
        if (code >= 95) return "Storm";
        return "Unknown";
    }
}
