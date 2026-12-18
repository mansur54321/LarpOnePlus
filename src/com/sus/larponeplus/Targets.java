package com.sus.larponeplus;

/**
 * Приложения прошивки, внутренние (часто обфусцированные) имена которых знает модуль,
 * и версии, на которых он проверен. После OTA версия сменится — экран модуля и лог предупредят.
 */
final class Targets {
    static final String[] PACKAGES = {
            "com.android.systemui", "com.oplus.systemui.plugins", "com.oneplus.calculator", "com.android.settings",
    };
    static final String[] LABELS = {"SystemUI", "Плагин SystemUI (капсула)", "Калькулятор", "Настройки"};
    /** ColorOS 17.0.0.100(EX01), OnePlus 12, 18.12.2026. */
    static final long[] TESTED = {179902L, 17000002L, 17002016L, 17000000L};

    static long tested(String pkg) {
        for (int i = 0; i < PACKAGES.length; i++) if (PACKAGES[i].equals(pkg)) return TESTED[i];
        return -1;
    }
}
