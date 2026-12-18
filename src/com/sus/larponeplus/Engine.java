package com.sus.larponeplus;

import android.app.AndroidAppHelper;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Choreographer;

import java.util.Arrays;

/**
 * Главный поток SystemUI: кадры анимации, сглаживание уровней, цвет.
 * Звук анализирует {@link Audio} на своём потоке, обложку — {@link Media}.
 */
final class Engine implements Choreographer.FrameCallback {
    static final int BANDS = 6;
    /** Как у стока: белый 80 %, пока нет обложки. */
    static final int DEFAULT_COLOR = 0xCCFFFFFF;
    static final String DEBUG_ACTION = "com.sus.larponeplus.VIZ";

    private static Engine instance;

    final Handler main = new Handler(Looper.getMainLooper());
    final Audio audio = new Audio();
    final Media media;
    private final PowerManager pm;

    private final float[] lv = new float[BANDS];
    private final float[] target = new float[BANDS];
    private int color = DEFAULT_COLOR, targetColor = DEFAULT_COLOR;
    private boolean running;
    private long lastNs;

    static Engine get() {
        if (instance == null) instance = new Engine(AndroidAppHelper.currentApplication());
        return instance;
    }

    private Engine(Context app) {
        pm = app.getSystemService(PowerManager.class);
        media = new Media(this, app);
        BroadcastReceiver rcv = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                try {
                    if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) kick();
                    else if (DEBUG_ACTION.equals(i.getAction())) dump();
                } catch (Throwable t) {
                    Hook.log("viz: receiver", t);
                }
            }
        };
        app.registerReceiver(rcv, new IntentFilter(Intent.ACTION_SCREEN_ON), null, main,
                Context.RECEIVER_NOT_EXPORTED);
        // Отладка: adb shell am broadcast -a com.sus.larponeplus.VIZ (нужен android.permission.DUMP).
        app.registerReceiver(rcv, new IntentFilter(DEBUG_ACTION), "android.permission.DUMP", main,
                Context.RECEIVER_EXPORTED);
    }

    boolean audioFailed() {
        return audio.failed;
    }

    int color() {
        return color;
    }

    float level(int i) {
        return lv[i];
    }

    void setTargetColor(int c) {
        targetColor = c;
        kick();
    }

    /** Захват звука не открылся — возвращаем стоковую анимацию везде. */
    void onAudioFailed() {
        main.post(new Runnable() {
            @Override
            public void run() {
                Viz.deactivateAll();
            }
        });
    }

    void kick() {
        if (running || broken) return;
        running = true;
        lastNs = 0;
        Choreographer.getInstance().postFrameCallback(this);
    }

    private static volatile boolean broken;
    private static final long FRAME_NS = 30_000_000L;

    /** Любая ошибка в нашем коде внутри SystemUI — выключаем модуль до перезапуска SystemUI и отдаём сток. */
    static void fail(String where, Throwable t) {
        Hook.log("viz: disabled after error in " + where, t);
        broken = true;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    Viz.deactivateAll();
                    if (instance != null) instance.audio.setWanted(false);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    static boolean broken() {
        return broken;
    }

    @Override
    public void doFrame(long ns) {
        try {
            frame(ns);
        } catch (Throwable t) {
            running = false;
            fail("doFrame", t);
        }
    }

    private void frame(long ns) {
        // 30 кадров/с: каждый кадр перерисовывает окно капсулы, на 60 Гц это ~30 % ядра (замер 18.12.2026).
        if (lastNs != 0 && ns - lastNs < FRAME_NS) {
            Choreographer.getInstance().postFrameCallback(this);
            return;
        }
        float dt = lastNs == 0 ? 1f / 30f : Math.min((ns - lastNs) / 1e9f, 0.1f);
        lastNs = ns;

        boolean visible = false;
        for (Viz z : Viz.snapshot()) {
            if (z.visible()) {
                visible = true;
                break;
            }
        }
        boolean interactive = pm.isInteractive();
        boolean want = visible && interactive && media.playing;
        audio.setWanted(want);
        if (want) audio.copyLevels(target);
        else Arrays.fill(target, 0f);

        boolean settled = true;
        for (int i = 0; i < BANDS; i++) {
            float t = target[i];
            // Быстрая атака, мягкий спад: удар баса виден сразу, но полоска не дёргается.
            float rate = t > lv[i] ? 30f : 9f;
            lv[i] += (t - lv[i]) * (1f - (float) Math.exp(-rate * dt));
            if (Math.abs(t - lv[i]) > 0.002f) settled = false;
        }
        if (color != targetColor) {
            color = lerpColor(color, targetColor, 1f - (float) Math.exp(-6f * dt));
            settled = false;
        }

        if (visible && interactive && (want || !settled)) {
            for (Viz z : Viz.snapshot()) {
                if (z.visible()) z.bars.invalidateSelf();
            }
            Choreographer.getInstance().postFrameCallback(this);
        } else {
            running = false; // следующий кадр запустит draw() вьюхи или смена плеера
        }
    }

    private static int lerpColor(int a, int b, float f) {
        int out = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int ca = (a >>> sh) & 0xff, cb = (b >>> sh) & 0xff;
            int c = Math.round(ca + (cb - ca) * f);
            if (c == ca && ca != cb) c += cb > ca ? 1 : -1;
            out |= (c & 0xff) << sh;
        }
        return out;
    }

    private void dump() {
        Hook.log(String.format("viz: broken=" + broken + " views=%d running=%s playing=%s interactive=%s color=#%08X target=#%08X "
                        + "levels=%s audio{%s}",
                Viz.count(), running, media.playing, pm.isInteractive(), color, targetColor,
                Arrays.toString(lv), audio.describe()));
    }
}
