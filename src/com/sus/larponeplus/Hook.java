package com.sus.larponeplus;

import android.util.Log;

import io.github.libxposed.api.XposedModule;

/** Точка входа модуля (META-INF/xposed/java_init.list), libxposed API 101+. */
public class Hook extends XposedModule {
    static final String TAG = "LarpOnePlus";

    public Hook() {
        Xp.module = this;
    }

    static void log(String s) {
        Xp.module.log(Log.INFO, TAG, s);
    }

    static void log(String s, Throwable t) {
        Xp.module.log(Log.ERROR, TAG, s, t);
    }

    /** Версия, на которой модуль не проверялся, — заметная строка в логе LSPosed (сами хуки при сбое откатываются к стоку). */
    private static void checkVersion(PackageReadyParam p) {
        long tested = Targets.tested(p.getPackageName());
        if (tested < 0) return;
        try {
            long v = Xp.getLongField(p.getApplicationInfo(), "longVersionCode");
            if (v != tested) log("UNTESTED " + p.getPackageName() + " versionCode=" + v + ", tested " + tested);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onPackageReady(PackageReadyParam p) {
        String pkg = p.getPackageName();
        boolean first = p.isFirstPackage();
        if (first || "com.oplus.systemui.plugins".equals(pkg)) checkVersion(p);
        if (first) {
            try {
                Prefs.init(getRemotePreferences(Prefs.FILE));
            } catch (Throwable t) {
                log("prefs unavailable, using defaults", t);
            }
        }
        ClassLoader cl = p.getClassLoader();
        switch (pkg) {
            case "com.android.systemui":
                if (first) {
                    Island.initSystemUi(cl);
                    PinShuffle.hook(cl);
                }
                break;
            case "com.oplus.systemui.plugins":
                // Плагин SystemUI грузится внутрь процесса SystemUI отдельным загрузчиком.
                Island.hookPlugin(cl, "packageReady");
                break;
            case "com.oneplus.calculator":
                if (first) CalcEgg.hook(cl);
                break;
            case "com.android.settings":
                if (first) OxygenName.hook(cl);
                break;
        }
    }
}
