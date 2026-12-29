package dev.qsred;
import android.app.AndroidAppHelper;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.provider.Settings;
import de.robv.android.xposed.*;
import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Status bar height override. Hooks dimension lookups by resource name, so it wins over theme
 * (.mtz) overlays. The dynamic island is left to the HyperIsland module.
 */
final class Bar {
    static final int NONE = 0, BAR = 1, CLOCK = 2;
    static final ConcurrentHashMap<Long, Integer> kinds = new ConcurrentHashMap<>();
    static volatile int sbDp, notifPct = 100, clockPct = 100;
    static volatile boolean black, hideWifiStd;
    static long lastRead;
    static boolean loggedSettings;
    static boolean reading;
    static Field typedRes;

    static void refresh() {
        if (lastRead != 0 && System.nanoTime() - lastRead < 2_000_000_000L) return;
        long now = System.nanoTime();
        if (reading || (lastRead != 0 && now - lastRead < 2_000_000_000L)) return;
        reading = true;
        try {
            android.app.Application app = AndroidAppHelper.currentApplication();
            if (app == null) return;
            android.content.ContentResolver cr = app.getContentResolver();
            sbDp = Settings.Global.getInt(cr, "qsred_sb", 0);
            notifPct = Settings.Global.getInt(cr, "qsred_notif", 100);
            clockPct = Settings.Global.getInt(cr, "qsred_clock", 100);
            black = Settings.Global.getInt(cr, "qsred_black", 0) == 1;
            hideWifiStd = Settings.Global.getInt(cr, "qsred_wifi_std", 0) == 1;
            if (!loggedSettings) { loggedSettings = true; XposedBridge.log("QsRed settings: bar " + sbDp + " dp, clock " + clockPct + "%, icons " + notifPct + "%, black " + black); }
            lastRead = now;
        } catch (Throwable t) {
        } finally { reading = false; }
    }

    static int kind(Resources r, int id) {
        if (id == 0) return NONE;
        // Ids repeat across apps (SystemUI and the island plugin), so key by the APK's asset manager too
        long key = ((long) System.identityHashCode(r.getAssets()) << 32) | (id & 0xffffffffL);
        Integer k = kinds.get(key);
        if (k != null) return k;
        int v = NONE;
        try {
            if ("dimen".equals(r.getResourceTypeName(id))) {
                String n = r.getResourceEntryName(id);
                if (n.equals("status_bar_height") || n.equals("status_bar_height_portrait")
                    || n.equals("status_bar_height_landscape") || n.equals("status_bar_height_default")) v = BAR;
                else if (n.equals("status_bar_clock_size") || n.equals("status_bar_clock_size_new")) v = CLOCK;
            }
        } catch (Throwable t) {}
        kinds.put(key, v);
        return v;
    }

    /** New value in px, or -1 to keep the original. */
    static float replace(Resources r, int id, float original) {
        int k = kind(r, id);
        if (k == NONE) return -1;
        refresh();
        if (k == CLOCK) return -1; // the clock is resized per view in Icons so the shade clock is left alone
        int dp = sbDp;
        return dp > 0 ? dp * r.getDisplayMetrics().density : -1;
    }

    static final ConcurrentHashMap<Long, Boolean> standardIds = new ConcurrentHashMap<>();
    static boolean loggedStd;

    /** The small Wi-Fi 4/5/6 number that sits over the data arrows. */
    static boolean isStandard(android.view.View v) {
        int id = v.getId();
        if (id == android.view.View.NO_ID || id == 0) return false;
        long key = ((long) System.identityHashCode(v.getResources().getAssets()) << 32) | (id & 0xffffffffL);
        Boolean b = standardIds.get(key);
        if (b == null) {
            try { b = "wifi_standard".equals(v.getResources().getResourceEntryName(id)); } catch (Throwable t) { b = false; }
            standardIds.put(key, b);
        }
        return b;
    }

    static void hideStandard(android.view.View v) {
        if (hideWifiStd && isStandard(v) && v.getVisibility() != android.view.View.GONE) {
            v.setVisibility(android.view.View.GONE);
            if (!loggedStd) { loggedStd = true; XposedBridge.log("QsRed hid the Wi-Fi standard number"); }
        }
    }

    static void install(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod(Resources.class, "getDimension", int.class, new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam m) {
                    float v = replace((Resources) m.thisObject, (Integer) m.args[0], (Float) m.getResult());
                    if (v >= 0) m.setResult(v);
                }
            });
            XposedHelpers.findAndHookMethod(Resources.class, "getDimensionPixelSize", int.class, new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam m) {
                    float v = replace((Resources) m.thisObject, (Integer) m.args[0], (Integer) m.getResult());
                    if (v >= 0) m.setResult(Math.round(v));
                }
            });
            XposedHelpers.findAndHookMethod(Resources.class, "getDimensionPixelOffset", int.class, new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam m) {
                    float v = replace((Resources) m.thisObject, (Integer) m.args[0], (Integer) m.getResult());
                    if (v >= 0) m.setResult((int) v);
                }
            });
            XposedHelpers.findAndHookMethod(android.view.View.class, "setVisibility", int.class, new XC_MethodHook() {
                protected void beforeHookedMethod(MethodHookParam m) {
                    if (hideWifiStd && (Integer) m.args[0] != android.view.View.GONE && isStandard((android.view.View) m.thisObject)) m.args[0] = android.view.View.GONE;
                }
            });
            // Layouts read their height through TypedArray, which skips the Resources methods
            typedRes = TypedArray.class.getDeclaredField("mResources");
            typedRes.setAccessible(true);
            XC_MethodHook typed = new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam m) {
                    try {
                        TypedArray a = (TypedArray) m.thisObject;
                        int index = (Integer) m.args[0];
                        int id = a.getResourceId(index, 0);
                        if (id == 0) return;
                        Resources r = (Resources) typedRes.get(a);
                        Object res = m.getResult();
                        float original = ((Number) res).floatValue();
                        if (res instanceof Integer && ((Integer) res) < 0) return; // MATCH_PARENT / WRAP_CONTENT
                        float v = replace(r, id, original);
                        if (v < 0) return;
                        m.setResult(res instanceof Float ? (Object) v : (Object) Integer.valueOf(Math.round(v)));
                    } catch (Throwable t) {}
                }
            };
            XposedHelpers.findAndHookMethod(TypedArray.class, "getDimensionPixelSize", int.class, int.class, typed);
            XposedHelpers.findAndHookMethod(TypedArray.class, "getDimensionPixelOffset", int.class, int.class, typed);
            XposedHelpers.findAndHookMethod(TypedArray.class, "getDimension", int.class, float.class, typed);
            XposedHelpers.findAndHookMethod(TypedArray.class, "getLayoutDimension", int.class, int.class, typed);
            XposedHelpers.findAndHookMethod(TypedArray.class, "getLayoutDimension", int.class, String.class, typed);
            XposedBridge.log("QsRed status bar height hooked");
        } catch (Throwable t) { XposedBridge.log(t); }
    }
}
