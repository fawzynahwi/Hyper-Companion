package dev.qsred;
import android.graphics.Color;
import android.view.View;
import android.widget.TextView;
import de.robv.android.xposed.*;
import java.lang.reflect.Method;

/** Bigger notification icons, and pure black icons and clock on light backgrounds. */
final class Icons {
    static int logs;
    static Class<?> clockClass;
    static final java.util.WeakHashMap<Object, Boolean> clockOk = new java.util.WeakHashMap<>();

    /** The status bar clock: scale its current size once, then the hook above keeps it scaled. */
    static void applyClock(TextView t) {
        if (clockOk.get(t) != null || !inStatusBar(t)) return;
        int pct = Bar.clockPct;
        if (pct > 100) t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, t.getTextSize() * pct / 100f);
        clockOk.put(t, true);
        if (logs++ < 12) XposedBridge.log("QsRed status bar clock sized at " + pct + "%");
    }

    static void onAttach(Object o) {
        Bar.refresh();
        if (clockClass != null && clockClass.isInstance(o)) applyClock((TextView) o);
        if (o instanceof View) Bar.hideStandard((View) o);
    }
    static final java.util.WeakHashMap<TextView, Float> sizes = new java.util.WeakHashMap<>();

    static boolean inStatusBar(View v) {
        Boolean known = bar.get(v);
        if (known != null) return known;
        if (v.getParent() == null) return false;                      // not attached yet: decide later
        StringBuilder chain = new StringBuilder();
        boolean yes = false;
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) {
            String n = p.getClass().getSimpleName();
            chain.append(n).append(" < ");
            if (n.endsWith("PhoneStatusBarView") || n.endsWith("StatusBarView")) yes = true;
            if (n.contains("NotificationShade") || n.contains("NotificationPanel") || n.contains("Header")) { yes = false; break; }
        }
        bar.put(v, yes);
        if (logs++ < 12) XposedBridge.log("QsRed clock in status bar=" + yes + ": " + chain);
        return yes;
    }

    static final java.util.WeakHashMap<View, Boolean> bar = new java.util.WeakHashMap<>();

    static boolean dark(int c) {
        return Color.alpha(c) > 0 && (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10 < 140;
    }

    static void install(ClassLoader cl) {
        try {
            Class<?> icon = XposedHelpers.findClass("com.android.systemui.statusbar.StatusBarIconView", cl);
            final Method isNotification = icon.getMethod("isNotification");
            final java.lang.reflect.Field scaleField = icon.getDeclaredField("mIconScale");
            final java.lang.reflect.Field colorField = icon.getDeclaredField("mCurrentSetColor");
            scaleField.setAccessible(true); colorField.setAccessible(true);
            // The icon draws itself with mIconScale, so grow it for notification icons
            XposedBridge.hookAllMethods(icon, "maybeUpdateIconScaleDimens", new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam m) {
                    Bar.refresh();
                    int pct = Bar.notifPct;
                    if (pct <= 100) return;
                    try {
                        if (!(Boolean) isNotification.invoke(m.thisObject)) return;
                        float v = scaleField.getFloat(m.thisObject) * pct / 100f;
                        scaleField.setFloat(m.thisObject, v);
                        ((View) m.thisObject).invalidate();
                        if (logs++ < 4) XposedBridge.log("QsRed notification icon scale -> " + v + " (" + pct + "%)");
                    } catch (Throwable t) { XposedBridge.log(t); }
                }
            });
            // Keep neighbouring icons from overlapping the bigger ones
            XposedBridge.hookAllMethods(icon, "getIconScaleIncreased", new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam m) {
                    int pct = Bar.notifPct;
                    if (pct <= 100 || !(m.getResult() instanceof Float)) return;
                    try { if ((Boolean) isNotification.invoke(m.thisObject)) m.setResult((Float) m.getResult() * pct / 100f); } catch (Throwable t) {}
                }
            });
            // Whatever path sets the tint, make dark tints solid black
            XposedBridge.hookAllMethods(icon, "updateIconColor", new XC_MethodHook() {
                protected void beforeHookedMethod(MethodHookParam m) {
                    Bar.refresh();
                    if (!Bar.black) return;
                    try {
                        int c = colorField.getInt(m.thisObject);
                        if (dark(c) && c != 0xFF000000) colorField.setInt(m.thisObject, 0xFF000000);
                    } catch (Throwable t) {}
                }
            });
            XposedBridge.hookAllMethods(icon, "setStaticDrawableColor", new XC_MethodHook() {
                protected void beforeHookedMethod(MethodHookParam m) {
                    Bar.refresh();
                    if (logs++ < 8 && m.args.length == 1) XposedBridge.log("QsRed icon tint " + Integer.toHexString((Integer) m.args[0]) + " black=" + Bar.black);
                    if (Bar.black && m.args.length == 1 && m.args[0] instanceof Integer && dark((Integer) m.args[0])) m.args[0] = 0xFF000000;
                }
            });
            XposedBridge.log("QsRed status icons hooked");
        } catch (Throwable t) { XposedBridge.log(t); }
        try {
            Class<?> clock = XposedHelpers.findClass("com.android.systemui.statusbar.views.MiuiClock", cl);
            XC_MethodHook black = new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam m) {
                    Bar.refresh();
                    TextView t = (TextView) m.thisObject;
                    if (Bar.black && dark(t.getCurrentTextColor())) t.setTextColor(0xFF000000);
                    applyClock(t);
                }
            };
            clockClass = clock;
            // Whenever the system sets the clock's text size, scale it too, so the size never flips back
            XposedBridge.hookAllMethods(android.widget.TextView.class, "setRawTextSize", new XC_MethodHook() {
                protected void beforeHookedMethod(MethodHookParam m) {
                    int pct = Bar.clockPct;
                    if (pct <= 100 || !clockClass.isInstance(m.thisObject) || clockOk.get(m.thisObject) == null) return;
                    if (m.args[0] instanceof Float) m.args[0] = (Float) m.args[0] * pct / 100f;
                }
            });
            XposedBridge.hookAllMethods(clock, "onDarkChanged", black);
            XposedBridge.hookAllMethods(clock, "onLightDarkTintChanged", black);
            XposedBridge.log("QsRed clock hooked");
        } catch (Throwable t) { XposedBridge.log(t); }
    }
}
