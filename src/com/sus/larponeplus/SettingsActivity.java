package com.sus.larponeplus;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.CompoundButton;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** Экран модуля (открывается из LSPosed). Настройки читает Prefs внутри подцепленных процессов. */
public class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        list.setPadding(pad, dp(8), pad, pad);
        scroll.addView(list);
        scroll.setFitsSystemWindows(true);
        setContentView(scroll);
        App.listen(onService);
        build();
        // Сервис LSPosed приходит чуть позже старта процесса; если его так и нет — модуль не включён.
        list.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (App.service == null) build();
            }
        }, 1500);
    }

    @Override
    protected void onDestroy() {
        App.unlisten(onService);
        super.onDestroy();
    }

    private final Runnable onService = new Runnable() {
        @Override
        public void run() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    build();
                }
            });
        }
    };

    private boolean waited;

    private void build() {
        list.removeAllViews();
        if (App.service == null) {
            text(waited ? "Нет связи с LSPosed: включите модуль в LSPosed и откройте экран снова."
                    : "Подключение к LSPosed…", 15, true);
            waited = true;
            return;
        }
        prefs = App.service.getRemotePreferences(Prefs.FILE);

        sw(Prefs.ISLAND, "Спектр в капсуле",
                "Полоски в Fluid Cloud реагируют на музыку, цвет — по обложке. Применяется при следующем появлении капсулы.");
        sensitivity();
        fps();
        sw(Prefs.CALC, "Пасхалка 1+ в калькуляторе", "«1 + =» показывает Never Settle.");
        sw(Prefs.OXYGEN, "OxygenOS в «Об устройстве»",
                "Логотип, перекрашенный шар и пасхалка OxygenOS. Применяется при следующем открытии раздела.");
        sw(Prefs.PIN, "Перемешивать цифры PIN", false,
                "Цифры на экране ввода PIN меняются местами при каждом показе: код не подсмотреть через плечо "
                        + "и не угадать по следам пальцев. Применяется при следующем показе экрана ввода.");
        versions();
    }

    private void sw(final String key, String title, String summary) {
        sw(key, title, true, summary);
    }

    private void sw(final String key, String title, boolean def, String summary) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        s.setChecked(prefs.getBoolean(key, def));
        s.setPadding(0, dp(18), 0, dp(2));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean on) {
                prefs.edit().putBoolean(key, on).apply();
            }
        });
        list.addView(s);
        text(summary, 13, false);
    }

    private void sensitivity() {
        final TextView title = text("", 15, false);
        title.setPadding(0, dp(14), 0, 0);
        SeekBar bar = new SeekBar(this);
        bar.setMax(100);
        int v = prefs.getInt(Prefs.SENSITIVITY, Prefs.SENSITIVITY_DEFAULT);
        bar.setProgress(v);
        label(title, v);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                label(title, p);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                prefs.edit().putInt(Prefs.SENSITIVITY, s.getProgress()).apply();
            }
        });
        list.addView(bar);
        text("Выше — полоски прыгают сильнее и на тихой музыке; ниже — спокойнее.", 13, false);
    }

    private void fps() {
        TextView t = text("Частота кадров спектра", 15, false);
        t.setPadding(0, dp(14), 0, 0);
        RadioGroup g = new RadioGroup(this);
        g.setOrientation(LinearLayout.HORIZONTAL);
        int cur = prefs.getInt(Prefs.FPS, Prefs.FPS_DEFAULT);
        for (final int f : Prefs.FPS_OPTIONS) {
            RadioButton b = new RadioButton(this);
            b.setText(f + " к/с");
            b.setChecked(f == cur);
            b.setPadding(0, 0, dp(16), 0);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    prefs.edit().putInt(Prefs.FPS, f).apply();
                }
            });
            g.addView(b);
        }
        list.addView(g);
        text("Меньше — экономнее батарея, но полоски двигаются ступеньками (стоковая анимация — 15). "
                + "Применяется при следующем появлении капсулы.", 13, false);
    }

    private static void label(TextView t, int p) {
        t.setText(String.format("Чувствительность: %d (окно %.0f дБ)", p, Prefs.rangeDb(p)));
    }

    private void versions() {
        TextView h = text("Версии прошивки", 17, true);
        h.setPadding(0, dp(28), 0, dp(4));
        text("Модуль цепляется за внутренние имена этих приложений. После обновления ColorOS проверьте функции: "
                + "если что-то сломается, модуль вернёт стоковый вид, а причину запишет в лог LSPosed.", 13, false);
        PackageManager pm = getPackageManager();
        for (int i = 0; i < Targets.PACKAGES.length; i++) {
            String line;
            try {
                PackageInfo pi = pm.getPackageInfo(Targets.PACKAGES[i], 0);
                boolean same = pi.getLongVersionCode() == Targets.TESTED[i];
                line = Targets.LABELS[i] + "  " + pi.versionName + "\n"
                        + (same ? "✓ проверено" : "⚠ новая версия (проверено на " + Targets.TESTED[i] + ")");
            } catch (PackageManager.NameNotFoundException e) {
                line = Targets.LABELS[i] + "\n— не найдено";
            }
            TextView t = text(line, 14, false);
            t.setPadding(0, dp(10), 0, 0);
        }
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        if (!bold && sp <= 13) t.setAlpha(0.7f);
        t.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        list.addView(t);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
