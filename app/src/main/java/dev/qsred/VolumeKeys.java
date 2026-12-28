package dev.qsred;
import android.content.Context;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.KeyEvent;
import de.robv.android.xposed.*;
import java.lang.reflect.Field;

/**
 * Volume key shortcuts, handled in the system's input service before the key reaches anything else.
 * Only the two volume keys are looked at; everything is wrapped so a failure leaves keys untouched.
 * Config comes from Settings.Global "qsred_keys": on,screenOn,longMs,longUp,longDown,dblUp,dblDown,tplUp,tplDown
 */
final class VolumeKeys {
    static final int NONE = 0, PLAY = 1, NEXT = 2, PREV = 3, TORCH = 4;
    static final int FLAG_INTERACTIVE = 0x20000000;

    static Context ctx;
    static Handler handler;
    static volatile int[] cfg = new int[9];
    static long lastRefresh;
    static CameraManager camera;
    static String cameraId;
    static volatile boolean torchOn;
    static final int[] taps = new int[2];
    static final boolean[] longDone = new boolean[2], consumedDown = new boolean[2];
    static final Runnable[] longRun = new Runnable[2], finishRun = new Runnable[2];
    static int logs;

    static void log(String s) { if (logs++ < 20) XposedBridge.log("QsRed keys " + s); }

    static void install(ClassLoader cl) {
        try {
            Class<?> ims = XposedHelpers.findClass("com.android.server.input.InputManagerService", cl);
            final Field fCtx = ims.getDeclaredField("mContext");
            fCtx.setAccessible(true);
            XposedBridge.hookAllMethods(ims, "interceptKeyBeforeQueueing", new XC_MethodHook() {
                protected void beforeHookedMethod(MethodHookParam m) {
                    try {
                        if (m.args.length != 2 || !(m.args[0] instanceof KeyEvent)) return;
                        KeyEvent e = (KeyEvent) m.args[0];
                        int code = e.getKeyCode();
                        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return;
                        if (ctx == null) { ctx = (Context) fCtx.get(m.thisObject); setup(); }
                        refresh();
                        if (handle(e, ((Integer) m.args[1]) & FLAG_INTERACTIVE, code == KeyEvent.KEYCODE_VOLUME_UP ? 0 : 1)) m.setResult(0);
                    } catch (Throwable t) { log("error " + t); }
                }
            });
            XposedBridge.log("QsRed volume keys hooked");
        } catch (Throwable t) { XposedBridge.log(t); }
    }

    static void setup() {
        HandlerThread th = new HandlerThread("qsred-keys");
        th.start();
        handler = new Handler(th.getLooper());
        for (int i = 0; i < 2; i++) {
            final int k = i;
            longRun[i] = new Runnable() { public void run() { longDone[k] = true; taps[k] = 0; act(cfg[3 + k]); }};
            finishRun[i] = new Runnable() { public void run() { finish(k); }};
        }
        try {
            camera = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            cameraId = camera.getCameraIdList()[0];
            camera.registerTorchCallback(new CameraManager.TorchCallback() {
                public void onTorchModeChanged(String id, boolean enabled) { if (id.equals(cameraId)) torchOn = enabled; }
            }, handler);
        } catch (Throwable t) { camera = null; }
    }

    /** The settings are read off the input thread and cached. */
    static void refresh() {
        long now = System.nanoTime();
        if (now - lastRefresh < 2_000_000_000L) return;
        lastRefresh = now;
        handler.post(new Runnable() { public void run() {
            try {
                String s = Settings.Global.getString(ctx.getContentResolver(), "qsred_keys");
                if (s == null) { cfg = new int[9]; return; }
                String[] p = s.split(",");
                int[] c = new int[9];
                for (int i = 0; i < 9 && i < p.length; i++) c[i] = Integer.parseInt(p[i].trim());
                cfg = c;
            } catch (Throwable t) { cfg = new int[9]; }
        }});
    }

    /** True when the event was consumed. */
    static boolean handle(KeyEvent e, int interactive, final int k) {
        int[] c = cfg;
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (!down && consumedDown[k]) { /* finish what we started even if the settings just changed */ }
        else {
            if (c[0] != 1) return false;
            if (interactive != 0 && c[1] != 1) return false;
            if (c[3 + k] == NONE && c[5 + k] == NONE && c[7 + k] == NONE) return false;
        }
        if (down) {
            if (e.getRepeatCount() == 0) {
                consumedDown[k] = true;
                longDone[k] = false;
                handler.removeCallbacks(finishRun[k]);
                if (c[3 + k] != NONE) handler.postDelayed(longRun[k], Math.max(300, Math.min(1500, c[2])));
            }
            return true;
        }
        if (!consumedDown[k]) return false;
        consumedDown[k] = false;
        handler.removeCallbacks(longRun[k]);
        if (longDone[k]) { longDone[k] = false; return true; }
        taps[k]++;
        handler.removeCallbacks(finishRun[k]);
        boolean noMulti = c[5 + k] == NONE && c[7 + k] == NONE;
        if (noMulti || taps[k] >= 3 || (taps[k] == 2 && c[7 + k] == NONE)) handler.post(finishRun[k]);
        else handler.postDelayed(finishRun[k], 320);
        return true;
    }

    static void finish(int k) {
        int n = taps[k];
        taps[k] = 0;
        int[] c = cfg;
        if (n >= 3 && c[7 + k] != NONE) { act(c[7 + k]); return; }
        if (n == 2 && c[5 + k] != NONE) { act(c[5 + k]); return; }
        for (int i = 0; i < Math.max(1, Math.min(n, 2)); i++) volume(k);
    }

    static void volume(int k) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            am.adjustSuggestedStreamVolume(k == 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.USE_DEFAULT_STREAM_TYPE, 0);
        } catch (Throwable t) { log("volume failed " + t); }
    }

    static void act(int a) {
        if (a == NONE) return;
        try { ((Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE)).vibrate(25); } catch (Throwable t) {}
        try {
            if (a == TORCH) { if (camera != null) camera.setTorchMode(cameraId, !torchOn); return; }
            int key = a == PLAY ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE : a == NEXT ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PREVIOUS;
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
            log("action " + a);
        } catch (Throwable t) { log("action failed " + t); }
    }
}
