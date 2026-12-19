package com.sus.larponeplus;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public class Hook implements IXposedHookLoadPackage {
    static final String TAG = "LarpOnePlus";

    static void log(String s) {
        XposedBridge.log(TAG + ": " + s);
    }

    static void log(String s, Throwable t) {
        XposedBridge.log(TAG + ": " + s + ": " + android.util.Log.getStackTraceString(t));
    }

    /** Версия, на которой модуль не проверялся, — заметная строка в логе LSPosed (сами хуки при сбое откатываются к стоку). */
    private static void checkVersion(LoadPackageParam lp) {
        long tested = Targets.tested(lp.packageName);
        if (tested < 0) return;
        try {
            long v = XposedHelpers.getLongField(lp.appInfo, "longVersionCode");
            if (v != tested) log("UNTESTED " + lp.packageName + " versionCode=" + v + ", tested " + tested);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void handleLoadPackage(LoadPackageParam lp) {
        if (lp.isFirstApplication || "com.oplus.systemui.plugins".equals(lp.packageName)) checkVersion(lp);
        switch (lp.packageName) {
            case "com.android.systemui":
                if (lp.isFirstApplication) {
                    Island.initSystemUi(lp.classLoader);
                    PinShuffle.hook(lp.classLoader);
                }
                break;
            case "com.oplus.systemui.plugins":
                // Плагин SystemUI грузится внутрь процесса SystemUI отдельным загрузчиком.
                Island.hookPlugin(lp.classLoader, "loadPackage");
                break;
            case "com.oneplus.calculator":
                if (lp.isFirstApplication) CalcEgg.hook(lp.classLoader);
                break;
            case "com.android.settings":
                if (lp.isFirstApplication) OxygenName.hook(lp.classLoader);
                break;
        }
    }
}
