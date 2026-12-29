package dev.qsred;
import android.app.AndroidAppHelper;
import android.content.Context;
import android.content.res.Configuration;
import android.provider.Settings;
import de.robv.android.xposed.*;
import java.util.*;

/** Panel-only DPI, ported from the Quick-Settings-DPI module. */
class Dpi {
    static final String PLUGIN = "miui.systemui.plugin";
    static final Set<ClassLoader> hooked = Collections.newSetFromMap(new WeakHashMap<ClassLoader, Boolean>());

    static int get(Context c) {
        try {
            if (c == null) c = AndroidAppHelper.currentApplication();
            int v = Settings.Global.getInt(c.getContentResolver(), "qsred_dpi", 0);
            return v >= 120 && v <= 1000 ? v : 0;
        } catch (Throwable t) { return 0; }
    }

    static void install(ClassLoader cl) {
        try {
            Class<?> impl = XposedHelpers.findClass("android.app.ContextImpl", cl);
            XC_MethodHook created = new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam m) {
                    Context base = (Context) m.getResult();
                    Object first = m.args[0];
                    String pkg = first instanceof android.content.pm.ApplicationInfo
                        ? ((android.content.pm.ApplicationInfo) first).packageName : String.valueOf(first);
                    if (base == null || !PLUGIN.equals(pkg)) return;
                    int dpi = get(null);
                    if (dpi == 0 || base.getResources().getConfiguration().densityDpi == dpi) return;
                    Configuration cfg = new Configuration();
                    cfg.densityDpi = dpi;
                    m.setResult(base.createConfigurationContext(cfg));
                    XposedBridge.log("QsRed panel DPI " + dpi);
                }
            };
            XposedBridge.hookAllMethods(impl, "createApplicationContext", created);
            XposedBridge.hookAllMethods(impl, "createPackageContextAsUser", created);
            XposedBridge.hookAllMethods(impl, "createConfigurationContext", new XC_MethodHook() {
                protected void beforeHookedMethod(MethodHookParam m) {
                    Context c = (Context) m.thisObject;
                    if (!PLUGIN.equals(c.getPackageName())) return;
                    int dpi = get(null);
                    if (dpi == 0) return;
                    Configuration cfg = new Configuration((Configuration) m.args[0]);
                    cfg.densityDpi = dpi;
                    m.args[0] = cfg;
                }
            });
        } catch (Throwable t) { XposedBridge.log(t); }

        // The plugin's AutoDensity recomputes density, so hook it once its class loader exists
        for (String name : new String[]{"dalvik.system.PathClassLoader", "dalvik.system.DexClassLoader", "dalvik.system.DelegateLastClassLoader"}) {
            try {
                XposedBridge.hookAllConstructors(XposedHelpers.findClass(name, cl), new XC_MethodHook() {
                    protected void afterHookedMethod(MethodHookParam m) {
                        if (!(m.args[0] instanceof String) || !((String) m.args[0]).toLowerCase().contains("systemuiplugin")) return;
                        hookDensity((ClassLoader) m.thisObject);
                    }
                });
            } catch (Throwable t) { XposedBridge.log(t); }
        }
    }

    static void hookDensity(ClassLoader loader) {
        if (!hooked.add(loader)) return;
        try {
            Class<?> c = XposedHelpers.findClass("miuix.autodensity.DisplayDensityConfig", loader);
            XposedBridge.hookAllMethods(c, "updateTargetConfig", new XC_MethodHook() {
                protected void beforeHookedMethod(MethodHookParam m) {
                    int dpi = get(null);
                    if (dpi == 0) return;
                    for (int i = 0; i < m.args.length; i++)
                        if (m.args[i] instanceof Integer) { m.args[i] = dpi; return; }
                }
            });
            XposedBridge.log("QsRed density hooked");
        } catch (Throwable t) { XposedBridge.log(t); }
    }
}
