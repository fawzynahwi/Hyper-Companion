package dev.qsred;
import android.app.AndroidAppHelper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.*;

/** Resizes the status bar battery (icon and percentage together). */
class Battery {
    static float scale() {
        try {
            int p = Settings.Global.getInt(AndroidAppHelper.currentApplication().getContentResolver(), "qsred_battery", 100);
            return Math.max(80, Math.min(180, p)) / 100f;
        } catch (Throwable t) { return 1f; }
    }

    static void install(ClassLoader cl) {
        try {
            Class<?> c = XposedHelpers.findClass("com.android.systemui.statusbar.views.MiuiBatteryMeterView", cl);
            XposedBridge.hookAllMethods(c, "onMeasure", new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam m) {
                    float s = scale();
                    if (s == 1f) return;
                    try {
                        View v = (View) m.thisObject;
                        java.lang.reflect.Method set = View.class.getDeclaredMethod("setMeasuredDimension", int.class, int.class);
                        set.setAccessible(true);
                        set.invoke(v, Math.round(v.getMeasuredWidth() * s), v.getMeasuredHeight());
                    } catch (Throwable t) { XposedBridge.log(t); }
                }
            });
            XposedBridge.hookAllMethods(c, "onLayout", new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam m) {
                    float s = scale();
                    ViewGroup g = (ViewGroup) m.thisObject;
                    if (s == 1f) return;
                    g.setClipChildren(false);
                    g.setClipToPadding(false);
                    if (g.getParent() instanceof ViewGroup) ((ViewGroup) g.getParent()).setClipChildren(false);
                    for (int i = 0; i < g.getChildCount(); i++) {
                        View child = g.getChildAt(i);
                        child.setPivotX(0);
                        child.setPivotY(child.getHeight() / 2f);
                        child.setScaleX(s);
                        child.setScaleY(s);
                        child.setTranslationX(child.getLeft() * (s - 1));
                    }
                }
            });
            XposedBridge.log("QsRed battery hooked");
        } catch (Throwable t) { XposedBridge.log(t); }
    }
}
