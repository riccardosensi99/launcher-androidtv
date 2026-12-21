package com.mytv.launcher;

import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Tutta la personalizzazione sta qui. Niente schermate di impostazioni: si modifica config.json. */
public class Config {

    public int accent = Color.parseColor("#FF00E5FF");
    public int scrimAlpha = 110;
    public int background = Color.parseColor("#FF101014");

    public boolean showClock = true;
    public boolean showLabels = true;
    public boolean useBanners = true;
    public boolean onlyListed = false;
    public boolean showSettingsTile = true;
    public boolean showHint = true;
    public String greeting = "";

    public int appTileWidth = 130;
    public int watchTileWidth = 230;
    public float tileAspect = 16f / 9f;
    public int maxWatchNext = 14;
    public int maxRecent = 8;
    public int cornerRadius = 18;
    public int glassAlpha = 46;

    public boolean showWeather = true;
    public double weatherLat = 43.07;
    public double weatherLon = 12.62;

    public List<String> rows = new ArrayList<String>(
        Arrays.asList("watchnext", "inputs", "recent", "favorites", "apps"));
    public String watchNextTitle = "Continua a guardare";
    public String recentTitle = "Riprendi";
    public String favoritesTitle = "Preferite";
    public String appsTitle = "Tutte le app";
    public String inputsTitle = "Sorgenti";

    /** Ingressi da non mostrare: id completo, etichetta (es. "AV") o tipo ("hdmi", "tuner"). */
    public Set<String> hiddenInputs = new HashSet<String>();

    public List<String> order = new ArrayList<String>();
    public Set<String> hidden = new HashSet<String>();
    public Map<String, String> names = new HashMap<String, String>();

    public static final String DEFAULT_JSON =
        "{\n" +
        "  \"_readme\": \"Modifica questo file e premi Home sulla TV per applicare.\",\n" +
        "  \"rows\": [\"watchnext\", \"inputs\", \"recent\", \"favorites\", \"apps\"],\n" +
        "  \"accent\": \"#00E5FF\",\n" +
        "  \"background\": \"#101014\",\n" +
        "  \"scrimAlpha\": 110,\n" +
        "  \"appTileWidth\": 130,\n" +
        "  \"watchTileWidth\": 230,\n" +
        "  \"maxWatchNext\": 14,\n" +
        "  \"cornerRadius\": 18,\n" +
        "  \"glassAlpha\": 46,\n" +
        "  \"showWeather\": true,\n" +
        "  \"weatherLat\": 43.07,\n" +
        "  \"weatherLon\": 12.62,\n" +
        "  \"showClock\": true,\n" +
        "  \"showLabels\": true,\n" +
        "  \"useBanners\": true,\n" +
        "  \"showSettingsTile\": true,\n" +
        "  \"showHint\": true,\n" +
        "  \"greeting\": \"\",\n" +
        "  \"onlyListed\": false,\n" +
        "  \"order\": [],\n" +
        "  \"hidden\": [],\n" +
        "  \"hiddenInputs\": [],\n" +
        "  \"names\": {}\n" +
        "}\n";

    public static Config load(File f) {
        Config c = new Config();
        try {
            if (f == null || !f.exists()) return c;
            FileInputStream in = new FileInputStream(f);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            JSONObject o = new JSONObject(new String(bos.toByteArray(), "UTF-8"));

            c.accent = parseColor(o.optString("accent", ""), c.accent);
            c.background = parseColor(o.optString("background", ""), c.background);
            c.scrimAlpha = clampInt(o.optInt("scrimAlpha", c.scrimAlpha), 0, 255);

            c.showClock = o.optBoolean("showClock", c.showClock);
            c.showLabels = o.optBoolean("showLabels", c.showLabels);
            c.useBanners = o.optBoolean("useBanners", c.useBanners);
            c.onlyListed = o.optBoolean("onlyListed", c.onlyListed);
            c.showSettingsTile = o.optBoolean("showSettingsTile", c.showSettingsTile);
            c.showHint = o.optBoolean("showHint", c.showHint);
            c.greeting = o.optString("greeting", "");

            c.appTileWidth = clampInt(o.optInt("appTileWidth", c.appTileWidth), 60, 400);
            c.watchTileWidth = clampInt(o.optInt("watchTileWidth", c.watchTileWidth), 80, 500);
            c.maxWatchNext = clampInt(o.optInt("maxWatchNext", c.maxWatchNext), 0, 60);
            c.maxRecent = clampInt(o.optInt("maxRecent", c.maxRecent), 0, 30);
            c.cornerRadius = clampInt(o.optInt("cornerRadius", c.cornerRadius), 0, 60);
            c.glassAlpha = clampInt(o.optInt("glassAlpha", c.glassAlpha), 0, 220);
            c.showWeather = o.optBoolean("showWeather", c.showWeather);
            c.weatherLat = o.optDouble("weatherLat", c.weatherLat);
            c.weatherLon = o.optDouble("weatherLon", c.weatherLon);
            c.tileAspect = (float) o.optDouble("tileAspect", c.tileAspect);
            if (c.tileAspect < 0.4f || c.tileAspect > 4f) c.tileAspect = 16f / 9f;

            c.watchNextTitle = o.optString("watchNextTitle", c.watchNextTitle);
            c.recentTitle = o.optString("recentTitle", c.recentTitle);
            c.favoritesTitle = o.optString("favoritesTitle", c.favoritesTitle);
            c.appsTitle = o.optString("appsTitle", c.appsTitle);
            c.inputsTitle = o.optString("inputsTitle", c.inputsTitle);

            List<String> rows = readArray(o, "rows");
            if (rows != null && rows.size() > 0) c.rows = rows;

            List<String> ord = readArray(o, "order");
            if (ord != null) c.order = ord;

            List<String> hid = readArray(o, "hidden");
            if (hid != null) c.hidden = new HashSet<String>(hid);

            List<String> hin = readArray(o, "hiddenInputs");
            if (hin != null) c.hiddenInputs = new HashSet<String>(hin);

            JSONObject nm = o.optJSONObject("names");
            if (nm != null) {
                Iterator<String> it = nm.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    c.names.put(k, nm.optString(k, k));
                }
            }
        } catch (Throwable t) {
            return new Config();
        }
        return c;
    }

    public static void writeDefaultIfMissing(File f) {
        try {
            if (f == null || f.exists()) return;
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            FileOutputStream out = new FileOutputStream(f);
            out.write(DEFAULT_JSON.getBytes("UTF-8"));
            out.close();
        } catch (Throwable ignored) { }
    }

    private static List<String> readArray(JSONObject o, String key) {
        JSONArray a = o.optJSONArray(key);
        if (a == null) return null;
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < a.length(); i++) {
            String s = a.optString(i, null);
            if (s != null && s.length() > 0) out.add(s);
        }
        return out;
    }

    private static int clampInt(int v, int lo, int hi) {
        if (v < lo) return lo;
        if (v > hi) return hi;
        return v;
    }

    private static int parseColor(String s, int fallback) {
        try {
            if (s == null) return fallback;
            s = s.trim();
            if (s.length() == 0) return fallback;
            if (!s.startsWith("#")) s = "#" + s;
            return Color.parseColor(s);
        } catch (Throwable t) {
            return fallback;
        }
    }
}
