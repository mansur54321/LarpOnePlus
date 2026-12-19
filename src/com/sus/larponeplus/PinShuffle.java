package com.sus.larponeplus;

import android.view.View;
import android.widget.TextView;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Перемешивает цифры на экране ввода PIN при каждом показе. Цифра и её обработчик
 * переезжают вместе: нажимается всегда то, что нарисовано. onResume стирает введённое,
 * поэтому раскладка не меняется посреди набора.
 */
final class PinShuffle {
    private static final String CONTROLLER = "com.oplus.keyguard.security.view.OplusKeyguardAbsKeyInputViewController";
    private static final String PIN_VIEW = "com.oplus.keyguard.security.view.OplusKeyguardPinBaseInputView";
    private static final String DIAL = "com.coui.appcompat.passworddial.COUIPasswordDial";

    private static final SecureRandom random = new SecureRandom();
    /** Исходный порядок цифр каждой клавиатуры, чтобы вернуть его, когда функцию выключили. */
    private static final Map<Object, List<CharSequence>> original = new WeakHashMap<>();

    static void hook(ClassLoader cl) {
        try {
            final Class<?> pinView = XposedHelpers.findClass(PIN_VIEW, cl);
            final Class<?> dialClass = XposedHelpers.findClass(DIAL, cl);
            XposedHelpers.findAndHookMethod(CONTROLLER, cl, "onResume", int.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    try {
                        Object view = XposedHelpers.getObjectField(p.thisObject, "mView");
                        if (!pinView.isInstance(view)) return;
                        Object dial = XposedHelpers.getObjectField(view, "keyboardWidget");
                        if (dialClass.isInstance(dial)) arrange(dial, Prefs.on(Prefs.PIN, false));
                    } catch (Throwable t) {
                        Hook.log("pin: keypad left unchanged", t);
                    }
                }
            });
            Hook.log("pin: hooked");
        } catch (Throwable t) {
            Hook.log("pin: not hooked", t);
        }
    }

    private static void arrange(Object dial, boolean shuffle) {
        List<?> views = (List<?>) XposedHelpers.getObjectField(dial, "progressiveKeyViews");
        List<CharSequence> base = original.get(dial);
        if (base == null) {
            if (!shuffle) return; // ещё не трогали — стоковый порядок
            base = new ArrayList<>();
            for (Object v : views) base.add(((TextView) v).getText().toString());
            List<CharSequence> sorted = new ArrayList<>(base);
            Collections.sort(sorted, (a, b) -> a.toString().compareTo(b.toString()));
            if (!sorted.toString().equals("[0, 1, 2, 3, 4, 5, 6, 7, 8, 9]")) {
                throw new IllegalStateException("unexpected keys " + base);
            }
            original.put(dial, base);
        }
        List<Key> keys = new ArrayList<>();
        for (Object v : views) keys.add(new Key((TextView) v));
        if (shuffle) {
            Collections.shuffle(keys, random);
        } else {
            List<Key> ordered = new ArrayList<>();
            for (CharSequence digit : base) {
                for (Key k : keys) {
                    if (k.text.toString().contentEquals(digit)) {
                        ordered.add(k);
                        break;
                    }
                }
            }
            if (ordered.size() != keys.size()) throw new IllegalStateException("keys changed " + base);
            keys = ordered;
        }
        for (int i = 0; i < views.size(); i++) keys.get(i).applyTo((TextView) views.get(i));
    }

    private static final class Key {
        final CharSequence text;
        final View.OnClickListener listener;

        Key(TextView v) {
            text = v.getText();
            listener = (View.OnClickListener) XposedHelpers.getObjectField(
                    XposedHelpers.callMethod(v, "getListenerInfo"), "mOnClickListener");
            if (listener == null) throw new IllegalStateException("key without listener");
        }

        void applyTo(TextView v) {
            v.setText(text);
            v.setOnClickListener(listener);
        }
    }
}
