package com.sus.larponeplus;

import android.app.Application;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/** Процесс самого модуля: LSPosed присылает сюда XposedService, через него пишутся настройки. */
public class App extends Application implements XposedServiceHelper.OnServiceListener {
    static volatile XposedService service;
    private static final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    @Override
    public void onCreate() {
        super.onCreate();
        XposedServiceHelper.registerListener(this);
    }

    @Override
    public void onServiceBind(XposedService s) {
        service = s;
        for (Runnable r : listeners) r.run();
    }

    @Override
    public void onServiceDied(XposedService s) {
        service = null;
        for (Runnable r : listeners) r.run();
    }

    static void listen(Runnable r) {
        listeners.add(r);
    }

    static void unlisten(Runnable r) {
        listeners.remove(r);
    }
}
