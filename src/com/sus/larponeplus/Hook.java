package com.sus.larponeplus;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public class Hook implements IXposedHookLoadPackage {
    static final String TAG = "LarpOnePlus";

    static void log(String s) {
        XposedBridge.log(TAG + ": " + s);
    }

    static void log(String s, Throwable t) {
        XposedBridge.log(TAG + ": " + s + ": " + android.util.Log.getStackTraceString(t));
    }

    @Override
    public void handleLoadPackage(LoadPackageParam lp) {
        switch (lp.packageName) {
            case "com.android.systemui":
                if (lp.isFirstApplication) Island.initSystemUi(lp.classLoader);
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
