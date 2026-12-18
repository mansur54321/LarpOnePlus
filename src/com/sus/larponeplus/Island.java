package com.sus.larponeplus;

import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Эквалайзер в капсуле Fluid Cloud. Плагин SystemUI (SystemUIPlugin.apk) кладёт в
 * CustomLottieView Lottie-JSON raw/voice_print_dark(_15hz) — шесть полосок по кругу.
 * Ловим загрузку именно этого JSON и рисуем поверх свои полоски по реальному спектру.
 */
final class Island {
    private static final String PLUGIN_APK = "SystemUIPlugin.apk";
    private static final String OPLUS_PLUGIN_LOADER = "com.android.systemui.shared.plugins.OPlusPluginClassLoader";
    private static final String CUSTOM_LOTTIE =
            "com.oplus.systemui.plugins.shared.template.component.view.CustomLottieView";
    /** Имя композиции в обоих вариантах voice_print_dark: «音频动画json-dark-…». */
    private static final String VOICE_PRINT_MARK = "音频动画";

    private static final Set<ClassLoader> hooked =
            Collections.newSetFromMap(new WeakHashMap<ClassLoader, Boolean>());

    private static volatile ClassLoader lastLoader;

    static void initSystemUi(ClassLoader sysui) {
        // Плагин грузит com.android.systemui.shared.plugins.OPlusPluginClassLoader (подкласс PathClassLoader),
        // поля mBase/mPackages ему проставляют уже после конструктора. Поэтому цепляемся к первому
        // loadClass() этого загрузчика: он к тому моменту готов, а вьюх плагина ещё нет.
        Class<?> oplusLoader = XposedHelpers.findClassIfExists(OPLUS_PLUGIN_LOADER, sysui);
        if (oplusLoader == null) {
            Hook.log("island: " + OPLUS_PLUGIN_LOADER + " not found");
            return;
        }
        XposedHelpers.findAndHookMethod(oplusLoader, "loadClass", String.class, boolean.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                Object cl = p.thisObject;
                if (cl == lastLoader || p.hasThrowable()) return;
                if (String.valueOf(cl).contains(PLUGIN_APK)) {
                    lastLoader = (ClassLoader) cl;
                    hookPlugin((ClassLoader) cl, "loadClass:" + p.args[0]);
                }
            }
        });
        Hook.log("island: waiting for plugin loader");
    }

    static void hookPlugin(ClassLoader cl, String via) {
        synchronized (hooked) {
            if (!hooked.add(cl)) return;
        }
        try {
            Class<?> customLottie = Class.forName(CUSTOM_LOTTIE, false, cl);
            Class<?> lottieBase = customLottie.getSuperclass(); // com.airbnb.lottie.LottieAnimationView (обфусцирован)
            Field drawableField = null;
            for (Field f : lottieBase.getDeclaredFields()) {
                if (Drawable.class.isAssignableFrom(f.getType()) && !Modifier.isStatic(f.getModifiers())) {
                    f.setAccessible(true);
                    drawableField = f;
                    break;
                }
            }
            final Field lottieDrawable = drawableField;
            XC_MethodHook onJson = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    try {
                        if (!(p.thisObject instanceof ImageView)) return;
                        ImageView v = (ImageView) p.thisObject;
                        Object json = p.args[0];
                        boolean voicePrint = json instanceof String && ((String) json).contains(VOICE_PRINT_MARK);
                        Drawable d = lottieDrawable != null ? (Drawable) lottieDrawable.get(v) : null;
                        Viz.onAnimation(v, voicePrint, d);
                    } catch (Throwable t) {
                        Hook.log("onJson", t);
                    }
                }
            };
            int n = 0;
            // setAnimationFromJson(String json, String cacheKey) — ищем по сигнатуре, имя обфусцировано.
            for (Method m : lottieBase.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (m.getReturnType() == void.class && !Modifier.isStatic(m.getModifiers())
                        && pt.length == 2 && pt[0] == String.class && pt[1] == String.class) {
                    XposedBridge.hookMethod(m, onJson);
                    n++;
                }
            }
            Hook.log("island: plugin hooked via " + via + ", base=" + lottieBase.getName() + " jsonSetters=" + n
                    + " drawableField=" + (lottieDrawable != null ? lottieDrawable.getName() : "null"));
        } catch (Throwable t) {
            // Не помечаем загрузчик: внешний конструктор или другой путь попробует ещё раз.
            synchronized (hooked) {
                hooked.remove(cl);
            }
            Hook.log("island: hookPlugin failed via " + via + " loader=" + cl + ": " + t);
        }
    }
}
