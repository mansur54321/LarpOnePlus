package com.sus.larponeplus;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ArgbEvaluator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewStub;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Пасхалка «1+ =» → «Never Settle». В калькуляторе 17.2.16 остались Lottie-файлы
 * never_settle_animation_oos16_*.json, контейнер easter_egg_layout и цвета
 * op_never_settle_bg_color_oos_16_1…5, но вырезаны проверка «1+» и показ.
 * Показ ниже повторяет ветку OOS16 из калькулятора 16.4.2 (v2.g: X1 → y2 → H1 → d2, скрытие r1).
 */
final class CalcEgg {
    private static final String FRAGMENT = "com.android.calculator2.ui.fragment.CalculatorFragment";
    private static final String FORMULA = "com.android.calculator2.ui.widget.google.CalculatorFormula";
    private static final String LOTTIE = "com.airbnb.lottie.LottieAnimationView";

    private static final Map<View, Egg> eggs = new WeakHashMap<>();

    static void hook(final ClassLoader cl) {
        try {
            final Class<?> formulaCls = XposedHelpers.findClass(FORMULA, cl);
            XposedHelpers.findAndHookMethod(FRAGMENT, cl, "onClick", View.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    try {
                        View v = (View) p.args[0];
                        if (v == null) return;
                        View root = v.getRootView();
                        Egg egg = eggs.get(root);
                        if (egg != null && egg.busy()) {
                            p.setResult(null); // как в стоке: пока идёт анимация, нажатия не работают
                            return;
                        }
                        if (egg != null && egg.done()) egg.dismiss(); // и само нажатие обрабатывается дальше
                        Context ctx = v.getContext();
                        if (v.getId() != id(ctx, "eq") || !Prefs.on(Prefs.CALC)) return;
                        TextView formula = formula(p.thisObject, formulaCls);
                        if (formula == null || !"1+".contentEquals(formula.getText())) return;
                        if (egg == null) {
                            egg = new Egg();
                            eggs.put(root, egg);
                        }
                        if (egg.show(root, formula)) p.setResult(null);
                    } catch (Throwable t) {
                        Hook.log("calc: onClick", t);
                    }
                }
            });
            Hook.log("calc: hooked");
        } catch (Throwable t) {
            Hook.log("calc: hook failed", t);
        }
    }

    static int id(Context ctx, String name) {
        return ctx.getResources().getIdentifier(name, "id", ctx.getPackageName());
    }

    private static TextView formula(Object fragment, Class<?> formulaCls) throws IllegalAccessException {
        for (Class<?> c = fragment.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (formulaCls.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object o = f.get(fragment);
                    if (o instanceof TextView) return (TextView) o;
                }
            }
        }
        return null;
    }

    private static final class Egg {
        private WeakReference<FrameLayout> container = new WeakReference<>(null);
        private WeakReference<TextView> formulaRef = new WeakReference<>(null);
        private AnimatorSet set;
        private View lottie;
        private boolean lottieRunning, shown;

        private boolean alive() {
            FrameLayout c = container.get();
            boolean ok = c != null && c.isAttachedToWindow() && c.getVisibility() == View.VISIBLE;
            if (!ok) restoreFormula(0L);
            return ok;
        }

        private void restoreFormula(long duration) {
            TextView f = formulaRef.get();
            if (f == null || f.getAlpha() == 1f) return;
            f.animate().cancel();
            if (duration == 0L) f.setAlpha(1f);
            else f.animate().alpha(1f).setDuration(duration).start();
        }

        boolean busy() {
            if (!alive()) return false;
            return (set != null && set.isRunning()) || lottieRunning;
        }

        boolean done() {
            return shown && alive();
        }

        boolean show(View root, TextView formula) throws Exception {
            final Context ctx = root.getContext();
            final Resources res = ctx.getResources();
            String pkg = ctx.getPackageName();
            FrameLayout h0 = root.findViewById(id(ctx, "easter_egg_layout"));
            if (h0 == null) {
                View stub = root.findViewById(id(ctx, "easter_egg_layout_stub"));
                if (stub instanceof ViewStub) stub.setVisibility(View.VISIBLE); // инфлейтит easter_egg_layout_*
                h0 = root.findViewById(id(ctx, "easter_egg_layout"));
            }
            if (h0 == null) {
                Hook.log("calc: easter egg layout not found");
                return false;
            }
            container = new WeakReference<>(h0);
            formulaRef = new WeakReference<>(formula);
            if (set != null) set.cancel();
            shown = false;
            if (formula.hasFocus()) formula.clearFocus();

            // Высота: от верха экрана до клавиатуры (drawer_layout, иначе pad_numeric).
            View anchor = root.findViewById(id(ctx, "drawer_layout"));
            if (anchor == null) anchor = root.findViewById(id(ctx, "pad_numeric"));
            ViewGroup parent = (ViewGroup) h0.getParent();
            if (anchor != null && parent != null) {
                int[] a = new int[2], b = new int[2];
                anchor.getLocationInWindow(a);
                parent.getLocationInWindow(b);
                ViewGroup.LayoutParams lp = h0.getLayoutParams();
                lp.height = a[1] - b[1];
                h0.setLayoutParams(lp);
            }
            h0.removeAllViews();
            h0.setVisibility(View.VISIBLE);
            h0.setAlpha(1f);
            // Формула «1+» лежит в calculator_frame с translationZ 20 dp — поверх пасхалки. Прячем на время показа.
            formula.animate().cancel();
            formula.animate().alpha(0f).setDuration(150L).start();

            // b3.o в 16.4.2: FrameLayout со скруглением 9 dp.
            final FrameLayout clip = new FrameLayout(ctx);
            clip.setLayoutParams(new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            clip.setForceDarkAllowed(false);
            final float radius = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 9f, res.getDisplayMetrics());
            clip.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                }
            });
            clip.setClipToOutline(true);
            h0.addView(clip);
            setInteraction(formula, false);
            lottieRunning = true; // занято с этого момента: в стоке тоже

            final FrameLayout h0f = h0;
            final int[] colors = new int[5];
            for (int i = 0; i < 5; i++) {
                colors[i] = res.getColor(res.getIdentifier("op_never_settle_bg_color_oos_16_" + (i + 1), "color", pkg), null);
            }
            clip.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    clip.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    try {
                        start(ctx, h0f, clip, colors);
                    } catch (Throwable t) {
                        Hook.log("calc: start", t);
                        lottieRunning = false;
                        restoreFormula(0L);
                        setInteraction(formulaRef.get(), true);
                    }
                }
            });
            return true;
        }

        /** g$d.onGlobalLayout + H1 + d2 из 16.4.2. */
        private void start(Context ctx, FrameLayout h0, FrameLayout clip, int[] colors) throws Exception {
            int w = clip.getMeasuredWidth(), h = clip.getMeasuredHeight();
            int d = ((int) Math.sqrt(((double) (((w / 2) * w) / 2)) + ((double) (((h / 2) * h) / 2)))) * 2;
            final View circle = new View(ctx);
            circle.setLayoutParams(new FrameLayout.LayoutParams(d, d, Gravity.CENTER));
            circle.setScaleX(0f);
            circle.setScaleY(0f);
            final GradientDrawable oval = new GradientDrawable();
            oval.setShape(GradientDrawable.OVAL);
            oval.setColor(colors[0]);
            circle.setBackground(oval);

            boolean night = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            Class<?> lottieCls = Class.forName(LOTTIE, true, ctx.getClassLoader());
            lottie = (View) lottieCls.getConstructor(Context.class).newInstance(ctx);
            XposedHelpers.callMethod(lottie, "setAnimation",
                    night ? "never_settle_animation_oos16_dark.json" : "never_settle_animation_oos16_light.json");
            lottie.setLayoutParams(new ViewGroup.LayoutParams(-1, -2));

            clip.addView(circle);
            h0.addView(lottie);
            lottie.setVisibility(View.VISIBLE);
            XposedHelpers.callMethod(lottie, "playAnimation");
            watchLottie(lottie, SystemClock.uptimeMillis());

            PathInterpolator scaleIn = new PathInterpolator(0.3f, 0f, 0.1f, 1f);
            ObjectAnimator sx = ObjectAnimator.ofFloat(circle, View.SCALE_X, 0f, 1f);
            ObjectAnimator sy = ObjectAnimator.ofFloat(circle, View.SCALE_Y, 0f, 1f);
            sx.setInterpolator(scaleIn);
            sy.setInterpolator(scaleIn);
            sx.setDuration(300L).setStartDelay(1216L);
            sy.setDuration(300L).setStartDelay(1216L);
            AnimatorSet scale = new AnimatorSet();
            scale.playTogether(sx, sy);
            AnimatorSet tint = new AnimatorSet();
            tint.playTogether(argb(oval, colors[0], colors[1], 217L, 0L), argb(oval, colors[1], colors[2], 200L, 0L),
                    argb(oval, colors[2], colors[3], 416L, 217L), argb(oval, colors[3], colors[4], 500L, 200L));
            set = new AnimatorSet();
            set.play(scale).before(tint);
            set.start();
        }

        private static ValueAnimator argb(final GradientDrawable g, int from, int to, long dur, long delay) {
            ValueAnimator va = ValueAnimator.ofObject(new ArgbEvaluator(), from, to);
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator a) {
                    g.setColor((Integer) a.getAnimatedValue());
                }
            });
            va.setDuration(dur).setStartDelay(delay);
            return va;
        }

        /**
         * В 17.2.16 R8 вырезал addAnimatorListener (его звала только удалённая пасхалка),
         * поэтому конец Lottie ловим опросом isAnimating(): ждём старта (загрузка JSON асинхронная), затем остановки.
         */
        private void watchLottie(final View l, final long t0) {
            l.postDelayed(new Runnable() {
                boolean started;

                @Override
                public void run() {
                    if (l != lottie) return; // уже закрыли или показали заново
                    boolean anim;
                    try {
                        anim = (Boolean) XposedHelpers.callMethod(l, "isAnimating");
                    } catch (Throwable t) {
                        anim = false;
                        started = true;
                    }
                    if (anim) started = true;
                    long age = SystemClock.uptimeMillis() - t0;
                    if ((started && !anim) || age > 15000 || (!started && age > 3000)) {
                        finished();
                        return;
                    }
                    l.postDelayed(this, 100);
                }
            }, 100);
        }

        private void finished() {
            lottieRunning = false;
            shown = true;
            setInteraction(formulaRef.get(), true);
        }

        /** r1/j1: затухание контейнера за 275 мс. */
        void dismiss() {
            shown = false;
            restoreFormula(275L);
            final FrameLayout h0 = container.get();
            if (h0 == null) return;
            ObjectAnimator fade = ObjectAnimator.ofFloat(h0, View.ALPHA, 1f, 0f);
            fade.setDuration(275L);
            fade.setInterpolator(new PathInterpolator(0.33f, 0f, 0.67f, 1f));
            fade.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator a) {
                    if (lottie != null) lottie.setVisibility(View.GONE);
                    h0.removeAllViewsInLayout();
                    h0.setVisibility(View.GONE);
                    lottie = null;
                }
            });
            fade.start();
        }

        private static void setInteraction(TextView formula, boolean enabled) {
            if (formula == null) return;
            try {
                XposedHelpers.callMethod(formula, "setUserInteractionEnabled", enabled);
            } catch (Throwable t) {
                formula.setFocusable(enabled);
                formula.setClickable(enabled);
            }
        }
    }
}
