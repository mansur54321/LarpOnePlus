package com.sus.larponeplus;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.TextureView;
import android.widget.ImageView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * «Об устройстве» в духе OxygenOS 17: раскладка, видео и стеклянный шар остаются от ColorOS 17,
 * но шар перекрашен в красно-синюю гамму OxygenOS, а надпись ColorOS заменена векторным «OxygenOS»
 * из той же прошивки (drawable/brand_logo_confidential), оформленным под белый стеклянный логотип 17-й версии.
 * Флаг слияния брендов (com.oplus.settings.support_brand_merge) не трогаем: он меняет и другие экраны.
 */
final class OxygenName {
    private static final String PREF = "com.oplus.settings.widget.preference.AboutDeviceOtaUpdatePreference";
    private static final String NAME = "OxygenOS";

    /** Фиолетово-оранжевый шар ColorOS 17 → небесно-синий с красным свечением, как на карточке OxygenOS 16. */
    private static final ColorMatrixColorFilter OOS_TINT = new ColorMatrixColorFilter(new ColorMatrix(new float[]{
            1.10f, -0.05f, -0.35f, 0f, 0f,
            -0.15f, 0.50f, 0.40f, 0f, 0f,
            0.00f, 0.15f, 0.95f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
    }));

    private static Bitmap logo;

    static void hook(ClassLoader cl) {
        try {
            Class<?> pref = XposedHelpers.findClass(PREF, cl);
            // Заголовок карточки — @string/device_brand_version_name = «ColorOS» (виден в поиске и TalkBack).
            XposedBridge.hookAllConstructors(pref, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    if (Prefs.on(Prefs.OXYGEN)) XposedHelpers.callMethod(p.thisObject, "setTitle", (CharSequence) NAME);
                }
            });
            final int brandId = XposedHelpers.getStaticIntField(
                    XposedHelpers.findClass("com.android.settings.R$string", cl), "device_brand_version_name");
            XposedHelpers.findAndHookMethod(Resources.class, "getText", int.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    if ((Integer) p.args[0] == brandId && Prefs.on(Prefs.OXYGEN)) p.setResult(NAME);
                }
            });
            XposedBridge.hookAllMethods(pref, "onBindViewHolder", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    try {
                        if (Prefs.on(Prefs.OXYGEN)) restyle(p.thisObject);
                    } catch (Throwable t) {
                        Hook.log("settings: restyle", t);
                    }
                }
            });
            Hook.log("settings: hooked");
        } catch (Throwable t) {
            Hook.log("settings: hook failed", t);
        }
    }

    private static void restyle(Object pref) {
        Context ctx = (Context) XposedHelpers.callMethod(pref, "getContext");
        int wordmark = ctx.getResources().getIdentifier("brand_logo_confidential", "drawable", ctx.getPackageName());
        if (wordmark == 0) return;

        ImageView logoView = (ImageView) XposedHelpers.getObjectField(pref, "mAboutDeviceLogo");
        if (logoView != null) logoView.setImageDrawable(new BitmapDrawable(ctx.getResources(), logo(ctx, wordmark)));

        // Логотип пасхалки (долгое нажатие): белый «ColorOS» → белый «OxygenOS» того же размера.
        ImageView eggLogo = (ImageView) XposedHelpers.getObjectField(pref, "mColorEasterEggLogo");
        if (eggLogo != null) eggLogo.setImageResource(wordmark);

        ImageView topBg = (ImageView) XposedHelpers.getObjectField(pref, "mAboutDeviceTopBg");
        if (topBg != null) topBg.setColorFilter(OOS_TINT);
        Paint layer = new Paint();
        layer.setColorFilter(OOS_TINT);
        for (String f : new String[]{"mAboutDeviceTopVideoBg", "mAboutDeviceEasterEggVideoBg"}) {
            TextureView tv = (TextureView) XposedHelpers.getObjectField(pref, f);
            if (tv != null) tv.setLayerPaint(layer);
        }
    }

    /**
     * Холст как у drawable/brand_logo.png (663×183) в 2×: буквы на ширину ColorOS (x 32..631),
     * хвосты «y» и «g» кончаются там, где у ColorOS низ букв (y 140), иначе в них упирается подпись «17.0»; заливка белая с лёгким тёплым низом и мягкая тень, как у стеклянного логотипа 17.
     */
    private static synchronized Bitmap logo(Context ctx, int wordmark) {
        if (logo != null) return logo;
        final int w = 1326, h = 366;
        Drawable v = ctx.getDrawable(wordmark).mutate();
        float vw = v.getIntrinsicWidth(), vh = v.getIntrinsicHeight(); // 179×34: «O» 0..28, хвост «g» до 34
        int dw = 1198, dh = Math.round(dw * vh / vw);
        int left = 64, top = 280 - dh;

        Bitmap mark = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(mark);
        v.setBounds(left, top, left + dw, top + dh);
        v.draw(c);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(0, top, 0, top + dw / vw * 28f,
                new int[]{0xFFFFFFFF, 0xFFF4F7FF, 0xFFFFEAEE}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        fill.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        c.drawRect(0, 0, w, h, fill);

        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas o = new Canvas(out);
        Paint blur = new Paint();
        blur.setMaskFilter(new BlurMaskFilter(10f, BlurMaskFilter.Blur.NORMAL));
        int[] off = new int[2];
        Bitmap shadow = mark.extractAlpha(blur, off);
        Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
        sp.setColor(0x26000000);
        o.drawBitmap(shadow, off[0], off[1] + 3, sp);
        o.drawBitmap(mark, 0, 0, null);
        shadow.recycle();
        mark.recycle();
        logo = out;
        return out;
    }
}
