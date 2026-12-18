package com.sus.larponeplus;

import android.media.audiofx.Visualizer;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;

import java.util.Arrays;
import java.util.Locale;

/**
 * Реальный звук: Visualizer на общем выходе (сессия 0). У SystemUI уже есть RECORD_AUDIO и
 * MODIFY_AUDIO_SETTINGS. Берём сырую форму волны и сами считаем FFT с окном Ханна:
 * у встроенного getFft() окна нет, и басы размазываются по соседним полосам.
 */
final class Audio {
    /** Границы полос, Гц, логарифмически: первая — бас (бочка/сабы), последняя — тарелки. */
    private static final float[] EDGES = {35f, 120f, 300f, 800f, 2200f, 6000f, 14000f};
    /** Окно нормировки: всё, что тише пика полосы на столько дБ, — ноль. Задаётся чувствительностью. */
    volatile float rangeDb = 20f;
    /** Скорость, с которой «потолок» полосы опускается в тишине, дБ/с. */
    private static final float PEAK_DECAY_DB = 3f;
    /** Ниже этого потолок не опускается, чтобы не раздувать шум 8-битного захвата. */
    private static final float PEAK_FLOOR_DB = -42f;
    /** Опрос в такт кадрам отрисовки: чаще уровни всё равно никто не увидит. */
    volatile long pollMs = 1000 / Prefs.FPS_DEFAULT;
    private static final long RELEASE_DELAY_MS = 1500;

    private final HandlerThread thread = new HandlerThread("LarpVizAudio");
    final Handler h;

    volatile boolean failed;
    private volatile boolean wanted;
    private Visualizer vis;
    private int n, fs;
    private byte[] wave;
    private float[] re, im, win;
    private final int[] lo = new int[Engine.BANDS], hi = new int[Engine.BANDS];
    private final float[] db = new float[Engine.BANDS];
    private final float[] peak = new float[Engine.BANDS];
    private final float[] levels = new float[Engine.BANDS];
    private final float[] out = new float[Engine.BANDS];
    private long lastPoll;
    private float rms;
    private int polls, zeroPolls;

    Audio() {
        thread.start();
        h = new Handler(thread.getLooper());
        Arrays.fill(peak, PEAK_FLOOR_DB);
    }

    /** Вызывается с главного потока каждый кадр. */
    void setWanted(boolean w) {
        if (w == wanted || failed) return;
        wanted = w;
        h.removeCallbacks(release);
        if (w) h.post(start);
        else h.postDelayed(release, RELEASE_DELAY_MS); // капсула мигает при анимациях — не дёргаем захват
    }

    void copyLevels(float[] out) {
        synchronized (levels) {
            System.arraycopy(levels, 0, out, 0, levels.length);
        }
    }

    private final Runnable start = new Runnable() {
        @Override
        public void run() {
            try {
                startNow();
            } catch (Throwable t) {
                Engine.fail("audio start", t);
            }
        }
    };

    private void startNow() {
        if (!wanted || failed) return;
        if (vis == null && !open()) return;
        h.removeCallbacks(poll);
        lastPoll = 0;
        h.post(poll);
    }

    private final Runnable release = new Runnable() {
        @Override
        public void run() {
            if (wanted) return;
            h.removeCallbacks(poll);
            try {
                close();
            } catch (Throwable t) {
                Hook.log("audio: close", t);
            }
            synchronized (levels) {
                Arrays.fill(levels, 0f);
            }
        }
    };

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (!wanted || vis == null) return;
            try {
                if (vis.getWaveForm(wave) == Visualizer.SUCCESS) analyze();
            } catch (Throwable t) {
                Engine.fail("audio poll", t);
                return;
            }
            h.postDelayed(this, pollMs);
        }
    };

    private boolean open() {
        try {
            vis = new Visualizer(0);
            vis.setEnabled(false);
            n = Math.min(1024, Visualizer.getCaptureSizeRange()[1]);
            vis.setCaptureSize(n);
            vis.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED);
            fs = vis.getSamplingRate() / 1000; // мГц → Гц
            wave = new byte[n];
            re = new float[n];
            im = new float[n];
            win = new float[n];
            for (int i = 0; i < n; i++) win[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (n - 1)));
            for (int b = 0; b < Engine.BANDS; b++) {
                lo[b] = Math.max(1, Math.round(EDGES[b] * n / fs));
                hi[b] = Math.min(n / 2 - 1, Math.max(lo[b], Math.round(EDGES[b + 1] * n / fs) - 1));
            }
            vis.setEnabled(true);
            Hook.log("audio: visualizer open n=" + n + " fs=" + fs + " bins lo=" + Arrays.toString(lo)
                    + " hi=" + Arrays.toString(hi));
            return true;
        } catch (Throwable t) {
            Hook.log("audio: visualizer unavailable, falling back to stock animation", t);
            close();
            failed = true;
            Engine.get().onAudioFailed();
            return false;
        }
    }

    private void close() {
        if (vis == null) return;
        try {
            vis.setEnabled(false);
        } catch (Throwable ignored) {
        }
        vis.release();
        vis = null;
        Hook.log("audio: visualizer released");
    }

    private void analyze() {
        long now = SystemClock.uptimeMillis();
        float dt = lastPoll == 0 ? pollMs / 1000f : Math.min((now - lastPoll) / 1000f, 0.2f);
        lastPoll = now;
        polls++;

        double sum = 0;
        for (int i = 0; i < n; i++) {
            float x = ((wave[i] & 0xff) - 128) / 128f; // 8-бит без знака
            sum += x * x;
            re[i] = x * win[i];
            im[i] = 0f;
        }
        rms = (float) Math.sqrt(sum / n);
        fft(re, im);

        boolean silent = rms < 1.5f / 128f;
        if (silent) zeroPolls++;
        for (int b = 0; b < Engine.BANDS; b++) {
            double e = 0;
            for (int k = lo[b]; k <= hi[b]; k++) e += re[k] * re[k] + im[k] * im[k];
            e /= (hi[b] - lo[b] + 1);
            db[b] = (float) (10 * Math.log10(e / n + 1e-12));
            peak[b] = Math.max(Math.max(db[b], peak[b] - PEAK_DECAY_DB * dt), PEAK_FLOOR_DB);
            float range = rangeDb;
            float l = (db[b] - (peak[b] - range)) / range;
            // Степень > 1: середина ниже, удары выше — полоски не стоят в потолке.
            out[b] = silent ? 0f : (float) Math.pow(Math.max(0f, Math.min(1f, l)), 1.4);
        }
        synchronized (levels) {
            System.arraycopy(out, 0, levels, 0, out.length);
        }
    }

    /** Радикс-2 БПФ на месте, n — степень двойки. */
    private static void fft(float[] re, float[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                float t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len;
            float wr = (float) Math.cos(ang), wi = (float) Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                float cr = 1f, ci = 0f;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = a + len / 2;
                    float xr = re[b] * cr - im[b] * ci, xi = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - xr;
                    im[b] = im[a] - xi;
                    re[a] += xr;
                    im[a] += xi;
                    float t = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr;
                    cr = t;
                }
            }
        }
    }

    String describe() {
        return String.format(Locale.US, "open=%s failed=%s wanted=%s polls=%d silentPolls=%d rms=%.4f db=%s peak=%s",
                vis != null, failed, wanted, polls, zeroPolls, rms, fmt(db), fmt(peak));
    }

    private static String fmt(float[] a) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < a.length; i++) sb.append(i == 0 ? "" : " ").append(String.format(Locale.US, "%.1f", a[i]));
        return sb.append(']').toString();
    }
}
