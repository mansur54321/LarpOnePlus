package com.sus.larponeplus;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Одна Lottie-вьюха с эквалайзером, которую мы перерисовываем. */
final class Viz implements View.OnLayoutChangeListener {
    private static final Map<ImageView, Viz> all = new WeakHashMap<>();

    /** Геометрия стоковой анимации voice_print_dark: холст 72×72, 6 полосок шириной 6, высота 6…43. */
    static final float CANVAS = 72f;
    static final float[] BAR_X = {9.831f, 20.008f, 30.435f, 40.737f, 51.633f, 62.018f};
    static final float BAR_Y = 35.806f, BAR_W = 6f, BAR_MIN = 6f, BAR_MAX = 43f;

    final WeakReference<ImageView> ref;
    final Bars bars = new Bars();
    Drawable lottie;
    boolean active;
    private int savedImageAlpha = 255;
    /** Что нарисовано последним: высоты полосок в пикселях и цвет. */
    private final int[] drawnPx = new int[BAR_X.length];
    private int drawnColor;

    private Viz(ImageView v) {
        ref = new WeakReference<>(v);
    }

    static void onAnimation(final ImageView v, final boolean voicePrint, final Drawable lottie) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            v.post(new Runnable() {
                @Override
                public void run() {
                    onAnimation(v, voicePrint, lottie);
                }
            });
            return;
        }
        Viz z = all.get(v);
        // Выключено в настройках модуля — ведём себя как на чужой анимации: отдаём сток.
        if (voicePrint && Prefs.on(Prefs.ISLAND)) {
            if (Engine.broken() || Engine.get().audioFailed()) return; // нет звука или была ошибка — оставляем сток
            Engine.get().audio.rangeDb = Prefs.rangeDb();
            Engine.get().setFps(Prefs.fps());
            if (z == null) {
                z = new Viz(v);
                all.put(v, z);
            }
            z.lottie = lottie;
            z.activate();
        } else if (z != null) {
            z.deactivate();
        }
    }

    static List<Viz> snapshot() {
        return new ArrayList<>(all.values());
    }

    static void deactivateAll() {
        for (Viz z : snapshot()) z.deactivate();
    }

    static int count() {
        return all.size();
    }

    private void activate() {
        ImageView v = ref.get();
        if (v == null || active) return;
        active = true;
        savedImageAlpha = v.getImageAlpha();
        v.setImageAlpha(0); // стоковые полоски не видны, но вьюха и её анимации капсулы живут как были
        v.getOverlay().add(bars);
        updateBounds(v);
        v.addOnLayoutChangeListener(this);
        v.invalidate();
        Engine.get().kick();
    }

    void deactivate() {
        if (!active) return;
        active = false;
        ImageView v = ref.get();
        if (v == null) return;
        v.getOverlay().remove(bars);
        v.removeOnLayoutChangeListener(this);
        v.setImageAlpha(savedImageAlpha);
        v.invalidate();
    }

    boolean visible() {
        ImageView v = ref.get();
        return active && v != null && v.isAttachedToWindow() && v.isShown()
                && v.getWindowVisibility() == View.VISIBLE;
    }

    /** Масштаб холста 72×72 под размер вьюхи, 0 — пока нет размера. */
    private static float scale(ImageView v) {
        int w = v.getWidth() - v.getPaddingLeft() - v.getPaddingRight();
        int h = v.getHeight() - v.getPaddingTop() - v.getPaddingBottom();
        return w <= 0 || h <= 0 ? 0f : Math.min(w, h) / CANVAS;
    }

    private static int barPx(float level, float s) {
        return Math.round((BAR_MIN + level * (BAR_MAX - BAR_MIN)) * s);
    }

    /** Изменилось ли что-то заметное с прошлой отрисовки. */
    boolean dirty(Engine e) {
        ImageView v = ref.get();
        if (v == null) return false;
        float s = scale(v);
        if (s == 0f || e.color() != drawnColor) return true;
        for (int i = 0; i < drawnPx.length; i++) {
            if (barPx(e.level(i), s) != drawnPx[i]) return true;
        }
        return false;
    }

    private void updateBounds(View v) {
        bars.setBounds(0, 0, v.getWidth(), v.getHeight());
    }

    @Override
    public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
        updateBounds(v);
    }

    /** Рисуется в ViewOverlay вьюхи: наследует её альфу, масштаб и клип капсулы. */
    final class Bars extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        @Override
        public void draw(Canvas c) {
            try {
                drawBars(c);
            } catch (Throwable t) {
                Engine.fail("draw", t);
            }
        }

        private void drawBars(Canvas c) {
            ImageView v = ref.get();
            if (v == null || !active) return;
            Drawable cur = v.getDrawable();
            if (cur != null && lottie != null && cur != lottie) {
                // Вьюху переиспользовали под картинку — возвращаем сток.
                v.post(new Runnable() {
                    @Override
                    public void run() {
                        deactivate();
                    }
                });
                return;
            }
            Engine e = Engine.get();
            e.kick();
            float s = scale(v);
            if (s == 0f) return;
            int w = v.getWidth() - v.getPaddingLeft() - v.getPaddingRight();
            int h = v.getHeight() - v.getPaddingTop() - v.getPaddingBottom();
            float ox = v.getPaddingLeft() + (w - CANVAS * s) / 2f;
            float oy = v.getPaddingTop() + (h - CANVAS * s) / 2f;
            drawnColor = e.color();
            paint.setColor(drawnColor);
            float rad = BAR_W / 2f * s;
            for (int i = 0; i < BAR_X.length; i++) {
                drawnPx[i] = barPx(e.level(i), s);
                float bh = BAR_MIN + e.level(i) * (BAR_MAX - BAR_MIN);
                r.set(ox + (BAR_X[i] - BAR_W / 2f) * s, oy + (BAR_Y - bh / 2f) * s,
                        ox + (BAR_X[i] + BAR_W / 2f) * s, oy + (BAR_Y + bh / 2f) * s);
                c.drawRoundRect(r, rad, rad, paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
