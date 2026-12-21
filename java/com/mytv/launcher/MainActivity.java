package com.mytv.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.Settings;
import android.util.Log;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {

    private View root;
    private ImageView wallpaperView;
    private View scrim;
    private LinearLayout rowsContainer;
    private TextView clockView;
    private TextView greetingView;
    private TextView hintView;
    private TextView weatherView;

    private Config cfg = new Config();
    private LayoutInflater inflater;
    private boolean focusPlaced;
    private String lastSignature;
    private String lastWallpaperKey;

    private final Handler handler = new Handler();
    private final Runnable clockTick = new Runnable() {
        public void run() {
            updateClock();
            handler.postDelayed(this, 15000);
        }
    };

    private final Runnable weatherTick = new Runnable() {
        public void run() {
            refreshWeather();
            handler.postDelayed(this, 30 * 60 * 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.main);
        inflater = LayoutInflater.from(this);

        root = findViewById(R.id.root);
        wallpaperView = (ImageView) findViewById(R.id.wallpaper);
        scrim = findViewById(R.id.scrim);
        rowsContainer = (LinearLayout) findViewById(R.id.rows);
        clockView = (TextView) findViewById(R.id.clock);
        greetingView = (TextView) findViewById(R.id.greeting);
        hintView = (TextView) findViewById(R.id.hint);
        weatherView = (TextView) findViewById(R.id.weather);

        requestStoragePermission();
        Config.writeDefaultIfMissing(configFile());
    }

    private void requestStoragePermission() {
        try {
            if (Build.VERSION.SDK_INT < 23) return;
            List<String> missing = new ArrayList<String>();

            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                missing.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            }
            // Serve per vedere il "Continua a guardare" di TUTTE le app,
            // non solo le voci scritte da noi.
            if (checkSelfPermission("android.permission.READ_TV_LISTINGS")
                    != PackageManager.PERMISSION_GRANTED) {
                missing.add("android.permission.READ_TV_LISTINGS");
            }
            if (!missing.isEmpty()) {
                requestPermissions(missing.toArray(new String[missing.size()]), 1);
            }
        } catch (Throwable ignored) { }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        reload();
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
        handler.removeCallbacks(clockTick);
        handler.post(clockTick);
        handler.removeCallbacks(weatherTick);
        handler.post(weatherTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(clockTick);
        handler.removeCallbacks(weatherTick);
    }

    private void refreshWeather() {
        if (!cfg.showWeather) {
            weatherView.setVisibility(View.GONE);
            return;
        }
        Weather.fetch(cfg.weatherLat, cfg.weatherLon, new Weather.Listener() {
            public void onWeather(String text) {
                if (text == null || text.length() == 0) return;
                weatherView.setText(text);
                weatherView.setVisibility(View.VISIBLE);
            }
        });
    }

    /** La home non deve uscire con Indietro. */
    @Override
    public void onBackPressed() {
        // volutamente vuoto
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            openSettings();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ------------------------------------------------------------- costruzione

    private void reload() {
        try {
            cfg = Config.load(configFile());
            applyChrome();
            loadWallpaper();

            List<AppEntry> all = loadApps();
            List<WatchItem> watch = loadWatchNext();
            List<AppEntry> inputs = loadInputs();

            String sig = signature(all, watch, inputs);
            if (sig.equals(lastSignature) && rowsContainer.getChildCount() > 0) {
                return;   // niente e' cambiato: non ricostruire, altrimenti lampeggia
            }
            lastSignature = sig;
            buildRows(all, watch, inputs);
        } catch (Throwable t) {
            Toast.makeText(this, "Errore: " + t, Toast.LENGTH_LONG).show();
        }
    }

    private String signature(List<AppEntry> all, List<WatchItem> watch, List<AppEntry> inputs) {
        StringBuilder sb = new StringBuilder();
        try {
            File cf = configFile();
            sb.append(cf.lastModified()).append('|');
            for (int i = 0; i < all.size(); i++) sb.append(all.get(i).pkg).append(',');
            sb.append('|');
            for (int i = 0; i < watch.size(); i++) {
                sb.append(watch.get(i).pkg).append(':').append(watch.get(i).title).append(',');
            }
            sb.append('|');
            for (int i = 0; i < inputs.size(); i++) {
                sb.append(inputs.get(i).inputId).append(':').append(inputs.get(i).label).append(',');
            }
            sb.append('|');
            List<AppEntry> recent = recentApps(all);
            for (int i = 0; i < recent.size(); i++) sb.append(recent.get(i).pkg).append(',');
        } catch (Throwable ignored) { }
        return sb.toString();
    }

    private void applyChrome() {
        root.setBackgroundColor(cfg.background);
        scrim.setBackgroundColor(Color.argb(cfg.scrimAlpha, 0, 0, 0));
        clockView.setVisibility(cfg.showClock ? View.VISIBLE : View.GONE);
        hintView.setVisibility(cfg.showHint ? View.VISIBLE : View.GONE);
        if (!cfg.showWeather) weatherView.setVisibility(View.GONE);
        updateClock();
    }

    private void buildRows(List<AppEntry> all, List<WatchItem> watch, List<AppEntry> inputs) {
        rowsContainer.removeAllViews();
        focusPlaced = false;

        List<AppEntry> favourites = new ArrayList<AppEntry>();
        Set<String> used = new HashSet<String>();
        for (int i = 0; i < cfg.order.size(); i++) {
            String pkg = cfg.order.get(i);
            for (int j = 0; j < all.size(); j++) {
                if (all.get(j).pkg.equals(pkg)) {
                    favourites.add(all.get(j));
                    used.add(pkg);
                    break;
                }
            }
        }

        List<AppEntry> others = new ArrayList<AppEntry>();
        if (!cfg.onlyListed) {
            for (int i = 0; i < all.size(); i++) {
                if (!used.contains(all.get(i).pkg)) others.add(all.get(i));
            }
        }

        boolean settingsPlaced = false;
        for (int i = 0; i < cfg.rows.size(); i++) {
            String id = cfg.rows.get(i);

            if ("watchnext".equals(id)) {
                if (!watch.isEmpty()) addWatchRow(cfg.watchNextTitle, watch);

            } else if ("inputs".equals(id) || "sources".equals(id)) {
                if (!inputs.isEmpty()) addAppRow(cfg.inputsTitle, inputs, false);

            } else if ("favorites".equals(id) || "favourites".equals(id)) {
                if (!favourites.isEmpty()) addAppRow(cfg.favoritesTitle, favourites, false);

            } else if ("recent".equals(id)) {
                List<AppEntry> recent = recentApps(all);
                if (!recent.isEmpty()) addAppRow(cfg.recentTitle, recent, false);

            } else if ("apps".equals(id)) {
                List<AppEntry> list = new ArrayList<AppEntry>(others);
                if (cfg.showSettingsTile) { list.add(settingsEntry()); settingsPlaced = true; }
                if (!list.isEmpty()) addAppRow(cfg.appsTitle, list, false);
            }
        }

        if (cfg.showSettingsTile && !settingsPlaced) {
            List<AppEntry> only = new ArrayList<AppEntry>();
            only.add(settingsEntry());
            addAppRow("Sistema", only, false);
        }

        if (rowsContainer.getChildCount() == 0) {
            TextView empty = new TextView(this);
            empty.setText("Nessuna app trovata.");
            empty.setTextColor(Color.WHITE);
            empty.setPadding(dp(48), dp(24), dp(48), dp(24));
            rowsContainer.addView(empty);
        }
    }

    private LinearLayout newRow(String title) {
        View row = inflater.inflate(R.layout.row, rowsContainer, false);
        ((TextView) row.findViewById(R.id.rowTitle)).setText(title);
        rowsContainer.addView(row);
        return (LinearLayout) row.findViewById(R.id.rowItems);
    }

    private void addAppRow(String title, List<AppEntry> entries, boolean poster) {
        LinearLayout items = newRow(title);
        int w = dp(cfg.appTileWidth);
        int h = (int) (w / cfg.tileAspect);

        for (int i = 0; i < entries.size(); i++) {
            final AppEntry e = entries.get(i);
            View tile = makeTile(items, w, h, e.label);
            ImageView banner = (ImageView) tile.findViewById(R.id.banner);
            ImageView icon = (ImageView) tile.findViewById(R.id.icon);

            if (cfg.useBanners && e.banner != null) {
                banner.setImageDrawable(e.banner);
                banner.setVisibility(View.VISIBLE);
                icon.setVisibility(View.GONE);
            } else {
                banner.setVisibility(View.GONE);
                icon.setImageDrawable(e.icon);
                icon.setVisibility(View.VISIBLE);
                int side = Math.max(1, (int) (h * 0.55f));
                ViewGroup.LayoutParams ilp = icon.getLayoutParams();
                ilp.width = side;
                ilp.height = side;
                icon.setLayoutParams(ilp);
            }

            tile.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { launchApp(e); }
            });
            tile.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { return openAppDetails(e); }
            });

            items.addView(tile);
            placeInitialFocus(tile);
        }
    }

    private void addWatchRow(String title, List<WatchItem> entries) {
        LinearLayout items = newRow(title);
        int w = dp(cfg.watchTileWidth);
        int h = (int) (w / cfg.tileAspect);

        for (int i = 0; i < entries.size(); i++) {
            final WatchItem it = entries.get(i);
            String caption = it.title;
            if (it.subtitle != null && it.subtitle.length() > 0) {
                caption = it.title + " · " + it.subtitle;
            }
            View tile = makeTile(items, w, h, caption);

            ImageView banner = (ImageView) tile.findViewById(R.id.banner);
            ImageView icon = (ImageView) tile.findViewById(R.id.icon);
            icon.setVisibility(View.GONE);
            banner.setVisibility(View.GONE);
            ImageLoader.load(this, it.posterUri, banner, w * 2);

            tile.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { launchWatch(it); }
            });

            items.addView(tile);
            placeInitialFocus(tile);
        }
    }

    private View makeTile(ViewGroup parent, int width, int height, String label) {
        View tile = inflater.inflate(R.layout.tile, parent, false);

        final GlassCard card = (GlassCard) tile.findViewById(R.id.card);
        ViewGroup.LayoutParams clp = card.getLayoutParams();
        clp.width = width;
        clp.height = height;
        card.setLayoutParams(clp);

        TextView text = (TextView) tile.findViewById(R.id.label);
        ViewGroup.LayoutParams tlp = text.getLayoutParams();
        tlp.width = width;
        text.setLayoutParams(tlp);
        if (cfg.showLabels) {
            text.setText(label);
            text.setVisibility(View.VISIBLE);
        } else {
            text.setVisibility(View.GONE);
        }

        card.configure(dpf(cfg.cornerRadius), cfg.glassAlpha, cfg.accent);

        final View tileRef = tile;
        tile.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean hasFocus) {
                card.setHighlighted(hasFocus);
                float s = hasFocus ? 1.06f : 1f;
                // sopra i vicini, cosi' il bordo non finisce sotto la tile accanto
                tileRef.setTranslationZ(hasFocus ? dpf(8) : 0f);
                tileRef.animate().scaleX(s).scaleY(s).setDuration(120).start();
            }
        });

        return tile;
    }

    private void placeInitialFocus(final View tile) {
        if (focusPlaced) return;
        focusPlaced = true;
        tile.post(new Runnable() {
            public void run() { tile.requestFocus(); }
        });
    }

    // ------------------------------------------------------------- dati

    private List<AppEntry> loadApps() {
        PackageManager pm = getPackageManager();
        LinkedHashMap<String, AppEntry> found = new LinkedHashMap<String, AppEntry>();

        collect(pm, found, Intent.CATEGORY_LEANBACK_LAUNCHER);
        collect(pm, found, Intent.CATEGORY_LAUNCHER);

        found.remove(getPackageName());
        for (String h : cfg.hidden) found.remove(h);

        List<AppEntry> list = new ArrayList<AppEntry>(found.values());
        Collections.sort(list, new Comparator<AppEntry>() {
            public int compare(AppEntry a, AppEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return list;
    }

    private void collect(PackageManager pm, LinkedHashMap<String, AppEntry> out, String category) {
        try {
            Intent it = new Intent(Intent.ACTION_MAIN);
            it.addCategory(category);
            List<ResolveInfo> list = pm.queryIntentActivities(it, 0);
            if (list == null) return;
            for (int i = 0; i < list.size(); i++) {
                ResolveInfo ri = list.get(i);
                if (ri == null || ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (out.containsKey(pkg)) continue;

                String label;
                String custom = cfg.names.get(pkg);
                if (custom != null && custom.length() > 0) {
                    label = custom;
                } else {
                    CharSequence cs = ri.loadLabel(pm);
                    label = cs == null ? pkg : cs.toString();
                }

                Drawable icon = null;
                Drawable banner = null;
                try { icon = ri.loadIcon(pm); } catch (Throwable ignored) { }
                try { banner = ri.activityInfo.loadBanner(pm); } catch (Throwable ignored) { }
                if (icon == null && banner == null) continue;

                out.put(pkg, new AppEntry(pkg, label, icon, banner));
            }
        } catch (Throwable ignored) { }
    }

    /**
     * Le sorgenti fisiche della TV (antenna, HDMI, AV) come le vede il TV Input Framework.
     * Si saltano gli ingressi nascosti dall'utente nelle impostazioni e quelli delle app
     * (IPTV e simili), che non sono prese della TV.
     */
    private List<AppEntry> loadInputs() {
        List<AppEntry> tuners = new ArrayList<AppEntry>();
        List<AppEntry> others = new ArrayList<AppEntry>();
        if (Build.VERSION.SDK_INT < 21) return others;
        try {
            TvInputManager tim = (TvInputManager) getSystemService(Context.TV_INPUT_SERVICE);
            if (tim == null) return others;
            List<TvInputInfo> list = tim.getTvInputList();
            if (list == null) return others;

            for (int i = 0; i < list.size(); i++) {
                TvInputInfo info = list.get(i);
                if (info == null) continue;
                try { if (info.isHidden(this)) continue; } catch (Throwable ignored) { }

                boolean tuner = info.getType() == TvInputInfo.TYPE_TUNER;
                if (!tuner && !info.isPassthroughInput()) continue;

                String label = null;
                try {
                    CharSequence cs = info.loadCustomLabel(this);
                    if (cs != null && cs.length() > 0) label = cs.toString();
                } catch (Throwable ignored) { }
                if (label == null) {
                    CharSequence cs = info.loadLabel(this);
                    label = cs == null ? info.getId() : cs.toString();
                }
                String custom = cfg.names.get(info.getId());
                if (custom != null && custom.length() > 0) label = custom;

                if (isInputHidden(info, label)) continue;

                // Le icone di sistema TCL sono minuscole e scure sul vetro: si usano le nostre.
                Drawable icon = getResources().getDrawable(tuner ? R.drawable.ic_tv : R.drawable.ic_input);

                AppEntry e = new AppEntry(info.getServiceInfo().packageName, label, icon, null);
                e.inputId = info.getId();
                e.isTuner = tuner;
                (tuner ? tuners : others).add(e);
            }
        } catch (Throwable t) {
            Log.w("TVLauncher", "sorgenti non leggibili: " + t);
        }
        // HDMI 1, HDMI 2, ... in ordine naturale; il sistema li restituisce in ordine sparso.
        Collections.sort(others, new Comparator<AppEntry>() {
            public int compare(AppEntry a, AppEntry b) {
                return naturalKey(a.label).compareTo(naturalKey(b.label));
            }
        });
        tuners.addAll(others);
        return tuners;
    }

    /** "HDMI 10" dopo "HDMI 2": i numeri vengono allineati a destra. */
    private static String naturalKey(String s) {
        StringBuilder sb = new StringBuilder();
        String lower = s.toLowerCase(Locale.ROOT);
        int i = 0;
        while (i < lower.length()) {
            char c = lower.charAt(i);
            if (Character.isDigit(c)) {
                int j = i;
                while (j < lower.length() && Character.isDigit(lower.charAt(j))) j++;
                String num = lower.substring(i, j);
                for (int k = num.length(); k < 6; k++) sb.append('0');
                sb.append(num);
                i = j;
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    private boolean isInputHidden(TvInputInfo info, String label) {
        if (cfg.hiddenInputs.isEmpty()) return false;
        if (cfg.hiddenInputs.contains(info.getId())) return true;
        for (String h : cfg.hiddenInputs) {
            if (h.equalsIgnoreCase(label)) return true;
            if (h.equalsIgnoreCase(inputTypeName(info.getType()))) return true;
        }
        return false;
    }

    private static String inputTypeName(int type) {
        switch (type) {
            case TvInputInfo.TYPE_TUNER:       return "tuner";
            case TvInputInfo.TYPE_HDMI:        return "hdmi";
            case TvInputInfo.TYPE_COMPOSITE:   return "composite";
            case TvInputInfo.TYPE_COMPONENT:   return "component";
            case TvInputInfo.TYPE_SVIDEO:      return "svideo";
            case TvInputInfo.TYPE_SCART:       return "scart";
            case TvInputInfo.TYPE_VGA:         return "vga";
            case TvInputInfo.TYPE_DVI:         return "dvi";
            case TvInputInfo.TYPE_DISPLAY_PORT: return "displayport";
            default:                           return "other";
        }
    }

    /** Legge il "Continua a guardare" di sistema, lo stesso che alimenta la home originale. */
    private List<WatchItem> loadWatchNext() {
        List<WatchItem> out = new ArrayList<WatchItem>();
        if (Build.VERSION.SDK_INT < 26 || cfg.maxWatchNext <= 0) return out;

        Cursor c = null;
        try {
            String[] proj = {
                TvContract.WatchNextPrograms.COLUMN_TITLE,
                TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE,
                TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI,
                TvContract.WatchNextPrograms.COLUMN_INTENT_URI,
                TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME,
                TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS
            };
            c = getContentResolver().query(
                TvContract.WatchNextPrograms.CONTENT_URI, proj, null, null,
                TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS + " DESC");
            if (c == null) return out;

            Log.i("TVLauncher", "watch_next: righe visibili = " + c.getCount()
                + ", READ_TV_LISTINGS = "
                + (Build.VERSION.SDK_INT < 23
                    || checkSelfPermission("android.permission.READ_TV_LISTINGS")
                        == PackageManager.PERMISSION_GRANTED));

            Set<String> seen = new HashSet<String>();
            while (c.moveToNext() && out.size() < cfg.maxWatchNext) {
                WatchItem w = new WatchItem();
                w.title = str(c, 0);
                w.subtitle = str(c, 1);
                w.posterUri = str(c, 2);
                w.intentUri = str(c, 3);
                w.pkg = str(c, 4);

                if (w.title == null || w.title.length() == 0) continue;
                if (cfg.hidden.contains(w.pkg)) continue;
                String key = w.pkg + "|" + w.title;
                if (!seen.add(key)) continue;
                out.add(w);
            }
        } catch (Throwable t) {
            Log.w("TVLauncher", "watch_next non leggibile: " + t);
        } finally {
            try { if (c != null) c.close(); } catch (Throwable ignored) { }
        }
        return out;
    }

    private String str(Cursor c, int index) {
        try {
            if (c.isNull(index)) return null;
            return c.getString(index);
        } catch (Throwable t) {
            return null;
        }
    }

    /** App ordinate per ultimo avvio, registrate da noi: nessun permesso richiesto. */
    private List<AppEntry> recentApps(List<AppEntry> all) {
        List<AppEntry> out = new ArrayList<AppEntry>();
        if (cfg.maxRecent <= 0) return out;
        try {
            final SharedPreferences prefs = usagePrefs();
            final List<AppEntry> withTime = new ArrayList<AppEntry>();
            for (int i = 0; i < all.size(); i++) {
                if (prefs.getLong("last_" + all.get(i).pkg, 0L) > 0L) withTime.add(all.get(i));
            }
            Collections.sort(withTime, new Comparator<AppEntry>() {
                public int compare(AppEntry a, AppEntry b) {
                    long ta = prefs.getLong("last_" + a.pkg, 0L);
                    long tb = prefs.getLong("last_" + b.pkg, 0L);
                    return tb < ta ? -1 : (tb > ta ? 1 : 0);
                }
            });
            for (int i = 0; i < withTime.size() && i < cfg.maxRecent; i++) {
                out.add(withTime.get(i));
            }
        } catch (Throwable ignored) { }
        return out;
    }

    private SharedPreferences usagePrefs() {
        return getSharedPreferences("usage", MODE_PRIVATE);
    }

    private void noteLaunch(String pkg) {
        try {
            if (pkg == null || pkg.length() == 0) return;
            usagePrefs().edit().putLong("last_" + pkg, System.currentTimeMillis()).apply();
        } catch (Throwable ignored) { }
    }

    private AppEntry settingsEntry() {
        PackageManager pm = getPackageManager();
        Drawable icon = null;
        String[] pkgs = {"com.android.tv.settings", "com.tcl.settings", "com.android.settings"};
        for (int i = 0; i < pkgs.length; i++) {
            try {
                icon = pm.getApplicationIcon(pkgs[i]);
                if (icon != null) break;
            } catch (Throwable ignored) { }
        }
        if (icon == null) icon = getResources().getDrawable(R.drawable.ic_launcher);
        AppEntry e = new AppEntry("", getString(R.string.settings), icon, null);
        e.isSettings = true;
        return e;
    }

    // ------------------------------------------------------------- azioni

    private void launchApp(AppEntry e) {
        try {
            if (e.isSettings) { openSettings(); return; }
            if (e.inputId != null) { launchInput(e); return; }
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(e.pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(e.pkg);
            if (i == null) {
                Toast.makeText(this, "Impossibile avviare " + e.label, Toast.LENGTH_SHORT).show();
                return;
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            noteLaunch(e.pkg);
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, "Errore: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Passa a una sorgente. E' lo stesso intent che usa la home di Google TV:
     * l'app TV di sistema (su TCL com.tcl.tv) lo riceve e fa il tune dell'ingresso.
     */
    private void launchInput(AppEntry e) {
        try {
            Intent i;
            if (e.isTuner) {
                i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(TvContract.buildChannelsUriForInput(e.inputId),
                    TvContract.Channels.CONTENT_TYPE);
            } else {
                i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(TvContract.buildChannelUriForPassthroughInput(e.inputId),
                    TvContract.Channels.CONTENT_ITEM_TYPE);
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(getPackageManager()) != null) {
                startActivity(i);
                return;
            }
        } catch (Throwable t) {
            Log.w("TVLauncher", "sorgente " + e.inputId + " non apribile: " + t);
        }

        // Ultima spiaggia: apri l'app TV di sistema, che riprende l'ultima sorgente.
        try {
            Intent tv = getPackageManager().getLeanbackLaunchIntentForPackage("com.tcl.tv");
            if (tv == null) tv = getPackageManager().getLaunchIntentForPackage("com.tcl.tv");
            if (tv != null) {
                tv.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(tv);
                return;
            }
        } catch (Throwable ignored) { }

        Toast.makeText(this, "Impossibile aprire " + e.label, Toast.LENGTH_SHORT).show();
    }

    private void launchWatch(WatchItem w) {
        try {
            if (w.intentUri != null && w.intentUri.length() > 0) {
                Intent i = Intent.parseUri(w.intentUri, Intent.URI_INTENT_SCHEME);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                noteLaunch(w.pkg);
                startActivity(i);
                return;
            }
        } catch (Throwable ignored) { }

        try {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(w.pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(w.pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            }
        } catch (Throwable ignored) { }

        Toast.makeText(this, "Contenuto non apribile", Toast.LENGTH_SHORT).show();
    }

    private boolean openAppDetails(AppEntry e) {
        try {
            if (e.isSettings || e.inputId != null) return false;
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + e.pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void openSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, "Impostazioni non raggiungibili", Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------- utilita

    private void updateClock() {
        try {
            Date now = new Date();
            if (cfg.showClock) {
                clockView.setText(new SimpleDateFormat("HH:mm", Locale.ITALY).format(now));
            }
            String g = cfg.greeting;
            if (g == null || g.trim().length() == 0) {
                g = new SimpleDateFormat("EEEE d MMMM", Locale.ITALY).format(now);
                if (g.length() > 0) {
                    g = g.substring(0, 1).toUpperCase(Locale.ITALY) + g.substring(1);
                }
            }
            greetingView.setText(g);
        } catch (Throwable ignored) { }
    }

    private void loadWallpaper() {
        try {
            File dir = baseDir();
            File img = null;
            String[] candidates = {"wallpaper.jpg", "wallpaper.png", "wallpaper.jpeg", "wallpaper.webp"};
            for (int i = 0; i < candidates.length; i++) {
                File f = new File(dir, candidates[i]);
                if (f.exists()) { img = f; break; }
            }
            if (img == null) {
                wallpaperView.setVisibility(View.GONE);
                lastWallpaperKey = null;
                return;
            }

            String key = img.getAbsolutePath() + ":" + img.lastModified();
            if (key.equals(lastWallpaperKey)) return;
            lastWallpaperKey = key;

            DisplayMetrics dm = getResources().getDisplayMetrics();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(img.getAbsolutePath(), bounds);

            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= dm.widthPixels && sample < 16) sample *= 2;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeFile(img.getAbsolutePath(), opts);
            if (bmp != null) {
                wallpaperView.setImageBitmap(bmp);
                wallpaperView.setVisibility(View.VISIBLE);
            } else {
                wallpaperView.setVisibility(View.GONE);
                lastWallpaperKey = null;
            }
        } catch (Throwable t) {
            wallpaperView.setVisibility(View.GONE);
            lastWallpaperKey = null;
        }
    }

    /** /sdcard/tvlauncher se raggiungibile, altrimenti la cartella privata dell'app. */
    private File baseDir() {
        try {
            File shared = new File(Environment.getExternalStorageDirectory(), "tvlauncher");
            if (!shared.exists()) shared.mkdirs();
            if (shared.isDirectory()) return shared;
        } catch (Throwable ignored) { }
        return getExternalFilesDir(null);
    }

    private File configFile() {
        return new File(baseDir(), "config.json");
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private float dpf(int value) {
        return getResources().getDisplayMetrics().density * value;
    }
}
