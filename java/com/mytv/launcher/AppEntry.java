package com.mytv.launcher;

import android.graphics.drawable.Drawable;

public class AppEntry {
    public String pkg;
    public String label;
    public Drawable icon;
    public Drawable banner;
    public boolean isSettings;
    /** Valorizzato per le sorgenti (HDMI, TV, AV): id del TvInputInfo. */
    public String inputId;
    public boolean isTuner;

    public AppEntry(String pkg, String label, Drawable icon, Drawable banner) {
        this.pkg = pkg;
        this.label = label;
        this.icon = icon;
        this.banner = banner;
        this.isSettings = false;
    }
}
