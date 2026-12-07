package com.mytv.launcher;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Meteo da Open-Meteo: niente chiave, niente account. */
public class Weather {

    public interface Listener {
        void onWeather(String text);
    }

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static final Handler UI = new Handler(Looper.getMainLooper());

    public static void fetch(final double lat, final double lon, final Listener listener) {
        POOL.execute(new Runnable() {
            public void run() {
                final String text = query(lat, lon);
                if (text == null) return;
                UI.post(new Runnable() {
                    public void run() { listener.onWeather(text); }
                });
            }
        });
    }

    private static String query(double lat, double lon) {
        InputStream in = null;
        try {
            String url = "https://api.open-meteo.com/v1/forecast"
                + "?latitude=" + lat
                + "&longitude=" + lon
                + "&current=temperature_2m,weather_code"
                + "&timezone=auto";

            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            in = new BufferedInputStream(conn.getInputStream());

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);

            JSONObject root = new JSONObject(new String(bos.toByteArray(), "UTF-8"));
            JSONObject cur = root.optJSONObject("current");
            if (cur == null) return null;

            int temp = (int) Math.round(cur.optDouble("temperature_2m", Double.NaN));
            int code = cur.optInt("weather_code", -1);
            if (temp == Integer.MIN_VALUE) return null;

            String desc = describe(code);
            return desc.length() > 0 ? (temp + "° · " + desc) : (temp + "°");
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
        }
    }

    /** Codici WMO usati da Open-Meteo. */
    private static String describe(int code) {
        switch (code) {
            case 0:  return "sereno";
            case 1:  return "poco nuvoloso";
            case 2:  return "nuvoloso";
            case 3:  return "coperto";
            case 45: case 48: return "nebbia";
            case 51: case 53: case 55: return "pioviggine";
            case 56: case 57: return "pioviggine gelata";
            case 61: case 63: case 65: return "pioggia";
            case 66: case 67: return "pioggia gelata";
            case 71: case 73: case 75: return "neve";
            case 77: return "nevischio";
            case 80: case 81: case 82: return "rovesci";
            case 85: case 86: return "rovesci di neve";
            case 95: return "temporale";
            case 96: case 99: return "temporale con grandine";
            default: return "";
        }
    }
}
