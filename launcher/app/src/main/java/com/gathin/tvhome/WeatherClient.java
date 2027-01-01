package com.gathin.tvhome;

import android.os.Handler;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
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
 * Optional, zero-dependency Open-Meteo weather fetcher (no API key).
 * Only called when config.json explicitly sets weather_enabled: true.
 * Adapted from CleanYourTV's MIT-licensed photo-screensaver Weather helper.
 */
final class WeatherClient {
    static final long REFRESH_MS = 30 * 60_000L;
    private static final int TIMEOUT_MS = 8_000;
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();

    private static String cachedKey = "";
    private static String cachedLine = "";
    private static long cachedAtMs = 0L;

    private WeatherClient() {}

    /** Fetch "<City> · <temp>° · <Condition>" on a background thread, throttled to 30 minutes. */
    static void fetch(String city, String latStr, String lonStr, Handler mainHandler, Consumer<String> callback) {
        final String cleanCity = city == null ? "" : city.trim();
        final String cleanLat = latStr == null ? "" : latStr.trim();
        final String cleanLon = lonStr == null ? "" : lonStr.trim();
        if (cleanCity.isEmpty() && (cleanLat.isEmpty() || cleanLon.isEmpty())) {
            return;
        }
        final String key = cleanCity + "|" + cleanLat + "|" + cleanLon;
        final long now = System.currentTimeMillis();
        if (key.equals(cachedKey) && !cachedLine.isEmpty() && (now - cachedAtMs) < REFRESH_MS) {
            mainHandler.post(() -> callback.accept(cachedLine));
            return;
        }
        EXEC.execute(() -> {
            try {
                double lat = parseDouble(cleanLat);
                double lon = parseDouble(cleanLon);
                String displayCity = cleanCity;

                if ((Double.isNaN(lat) || Double.isNaN(lon)) && !cleanCity.isEmpty()) {
                    double[] coords = geocode(cleanCity);
                    if (coords == null) return;
                    lat = coords[0];
                    lon = coords[1];
                }
                if (Double.isNaN(lat) || Double.isNaN(lon)) return;

                String url = String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code&timezone=auto",
                        lat, lon);
                String body = httpGet(url);
                if (body == null) return;

                JSONObject current = new JSONObject(body).optJSONObject("current");
                if (current == null || !current.has("temperature_2m")) return;
                long temp = Math.round(current.getDouble("temperature_2m"));
                int code = current.optInt("weather_code", -1);
                String condition = conditionLabel(code);

                String line = displayCity.isEmpty()
                        ? temp + "°  ·  " + condition
                        : displayCity + "  ·  " + temp + "°  ·  " + condition;

                cachedKey = key;
                cachedLine = line;
                cachedAtMs = System.currentTimeMillis();
                mainHandler.post(() -> callback.accept(line));
            } catch (Exception ignored) {
                // Keep previous line (if any); never crash Home on network errors.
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
        conn.setRequestProperty("User-Agent", "smart-tv-home/3.8");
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
