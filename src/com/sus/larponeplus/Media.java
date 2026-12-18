package com.sus.larponeplus;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;

import java.util.ArrayList;
import java.util.List;

/** Какой плеер играет и какого цвета его обложка. SystemUI держит MEDIA_CONTENT_CONTROL. */
final class Media implements MediaSessionManager.OnActiveSessionsChangedListener {
    private final Engine engine;
    private final List<MediaController> controllers = new ArrayList<>();
    volatile boolean playing;
    private Bitmap lastArt;

    private final MediaController.Callback cb = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            update();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            update();
        }

        @Override
        public void onSessionDestroyed() {
            update();
        }
    };

    Media(Engine engine, Context app) {
        this.engine = engine;
        try {
            MediaSessionManager msm = app.getSystemService(MediaSessionManager.class);
            msm.addOnActiveSessionsChangedListener(this, null, engine.main);
            onActiveSessionsChanged(msm.getActiveSessions(null));
        } catch (Throwable t) {
            Hook.log("media: sessions unavailable", t);
        }
    }

    @Override
    public void onActiveSessionsChanged(List<MediaController> list) {
        try {
            rebind(list);
        } catch (Throwable t) {
            Engine.fail("sessions", t);
        }
    }

    private void rebind(List<MediaController> list) {
        for (MediaController c : controllers) c.unregisterCallback(cb);
        controllers.clear();
        if (list != null) {
            for (MediaController c : list) {
                c.registerCallback(cb, engine.main);
                controllers.add(c);
            }
        }
        update();
    }

    private void update() {
        try {
            updateNow();
        } catch (Throwable t) {
            Engine.fail("media", t);
        }
    }

    private void updateNow() {
        MediaController cur = null;
        for (MediaController c : controllers) {
            PlaybackState s = c.getPlaybackState();
            if (s != null && s.getState() == PlaybackState.STATE_PLAYING) {
                cur = c;
                break;
            }
        }
        playing = cur != null;
        if (cur != null) {
            final Bitmap art = art(cur.getMetadata());
            if (art != lastArt) {
                lastArt = art;
                engine.audio.h.post(new Runnable() {
                    @Override
                    public void run() {
                        final int c = art != null ? dominant(art) : Engine.DEFAULT_COLOR;
                        engine.main.post(new Runnable() {
                            @Override
                            public void run() {
                                engine.setTargetColor(c);
                            }
                        });
                    }
                });
            }
        }
        engine.kick();
    }

    private static Bitmap art(MediaMetadata md) {
        if (md == null) return null;
        Bitmap b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        return b;
    }

    /**
     * Самый заметный цвет обложки: гистограмма по 36 оттенкам с весом насыщенность²×яркость,
     * затем осветление, чтобы полоски читались на чёрной капсуле.
     */
    static int dominant(Bitmap src) {
        try {
            Bitmap b = src.getConfig() == Bitmap.Config.HARDWARE ? src.copy(Bitmap.Config.ARGB_8888, false) : src;
            final int S = 48;
            Bitmap s = Bitmap.createScaledBitmap(b, S, S, true);
            int[] px = new int[S * S];
            s.getPixels(px, 0, S, 0, 0, S, S);
            float[] w = new float[36];
            double[] r = new double[36], g = new double[36], bl = new double[36];
            float[] hsv = new float[3];
            double grayR = 0, grayG = 0, grayB = 0;
            int gray = 0;
            for (int p : px) {
                if (Color.alpha(p) < 128) continue;
                Color.colorToHSV(p, hsv);
                if (hsv[2] < 0.15f) continue;
                if (hsv[1] < 0.22f) {
                    grayR += Color.red(p); grayG += Color.green(p); grayB += Color.blue(p);
                    gray++;
                    continue;
                }
                int k = Math.min(35, (int) (hsv[0] / 10f));
                float wt = hsv[1] * hsv[1] * hsv[2];
                w[k] += wt;
                r[k] += Color.red(p) * wt; g[k] += Color.green(p) * wt; bl[k] += Color.blue(p) * wt;
            }
            int best = -1;
            float bestW = 0, total = 0;
            for (int k = 0; k < 36; k++) {
                total += w[k];
                float sw = w[k] + 0.5f * (w[(k + 35) % 36] + w[(k + 1) % 36]);
                if (sw > bestW) {
                    bestW = sw;
                    best = k;
                }
            }
            int c;
            if (best < 0 || total < px.length * 0.02f) {
                // Обложка почти без цвета: берём её средний тон, но светлым.
                c = gray > 0 ? Color.rgb((int) (grayR / gray), (int) (grayG / gray), (int) (grayB / gray)) : Color.WHITE;
                Color.colorToHSV(c, hsv);
                hsv[2] = Math.max(hsv[2], 0.9f);
                return Color.HSVToColor(0xE6, hsv);
            }
            c = Color.rgb((int) (r[best] / w[best]), (int) (g[best] / w[best]), (int) (bl[best] / w[best]));
            Color.colorToHSV(c, hsv);
            hsv[1] = Math.min(1f, Math.max(hsv[1], 0.45f));
            hsv[2] = Math.max(hsv[2], 0.88f);
            return Color.HSVToColor(0xF2, hsv);
        } catch (Throwable t) {
            Hook.log("media: color", t);
            return Engine.DEFAULT_COLOR;
        }
    }
}
