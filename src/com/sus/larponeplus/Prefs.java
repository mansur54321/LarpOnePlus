package com.sus.larponeplus;

import de.robv.android.xposed.XSharedPreferences;

/**
 * Настройки из экрана модуля, читаются внутри SystemUI, калькулятора и Settings.
 * Файл пишет SettingsActivity через MODE_WORLD_READABLE (LSPosed, meta-data xposedsharedprefs),
 * перечитываем только когда он изменился — изменения подхватываются без перезапуска.
 */
final class Prefs {
    static final String PKG = "com.sus.larponeplus";
    static final String FILE = "larp";
    static final String ISLAND = "island";
    static final String CALC = "calc_egg";
    static final String OXYGEN = "oxygen";
    static final String PIN = "pin_shuffle";
    static final String SENSITIVITY = "sensitivity";
    static final int SENSITIVITY_DEFAULT = 50;
    static final String FPS = "fps";
    static final int FPS_DEFAULT = 30;
    static final int[] FPS_OPTIONS = {15, 20, 30};

    private static XSharedPreferences prefs;

    private static synchronized XSharedPreferences get() {
        if (prefs == null) prefs = new XSharedPreferences(PKG, FILE);
        else if (prefs.hasFileChanged()) prefs.reload();
        return prefs;
    }

    static boolean on(String key) {
        return on(key, true);
    }

    static boolean on(String key, boolean def) {
        try {
            return get().getBoolean(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    /** Чувствительность 0..100 → окно нормировки полос: 50 = 20 дБ (как было), 100 = 8 дБ, 0 = 32 дБ. */
    static float rangeDb() {
        int s;
        try {
            s = get().getInt(SENSITIVITY, SENSITIVITY_DEFAULT);
        } catch (Throwable t) {
            s = SENSITIVITY_DEFAULT;
        }
        return rangeDb(s);
    }

    /** Кадров в секунду для спектра: 15, 20 или 30. */
    static int fps() {
        try {
            int f = get().getInt(FPS, FPS_DEFAULT);
            for (int o : FPS_OPTIONS) if (o == f) return f;
        } catch (Throwable ignored) {
        }
        return FPS_DEFAULT;
    }

    static float rangeDb(int sensitivity) {
        return 32f - 0.24f * Math.max(0, Math.min(100, sensitivity));
    }
}
