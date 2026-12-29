package dev.qsred;
import android.app.AndroidAppHelper;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.widget.ImageView;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.util.*;

public class Hook implements IXposedHookLoadPackage {
    static final int RED = 0xFFEB0013;
    final Set<Class<?>> done = new HashSet<>();
    final Set<Class<?>> walked = new HashSet<>();

    static int color(String key, int def) {
        try {
            String s = Settings.Global.getString(AndroidAppHelper.currentApplication().getContentResolver(), key);
            return s == null ? def : Color.parseColor(s);
        } catch (Throwable t) { return def; }
    }
    static String name(Resources r, int id) {
        try {
            String n = r.getResourceName(id);
            return n.startsWith("miui.systemui.plugin:") ? n.substring(n.indexOf('/') + 1) : "";
        } catch (Throwable t) { return ""; }
    }

    final WeakHashMap<Drawable, Boolean> tinted = new WeakHashMap<>();
    final Map<String, android.graphics.Bitmap> bitmaps = new HashMap<>();

    static Object field(Object o, String name) throws Exception {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(name);
    }

    android.graphics.Bitmap custom(String spec, boolean on) {
        String key = "wifi".equals(spec) ? "qsred_wifi" : "cell".equals(spec) ? "qsred_cell" : null;
        if (key == null) return null;
        try {
            android.content.ContentResolver cr = AndroidAppHelper.currentApplication().getContentResolver();
            String s = on ? null : Settings.Global.getString(cr, key + "_off");
            if (s == null) s = Settings.Global.getString(cr, key);
            if (s == null) return null;
            android.graphics.Bitmap b = bitmaps.get(s);
            if (b == null) {
                byte[] d = android.util.Base64.decode(s, android.util.Base64.DEFAULT);
                b = android.graphics.BitmapFactory.decodeByteArray(d, 0, d.length);
                bitmaps.put(s, b);
            }
            return b;
        } catch (Throwable t) { XposedBridge.log(t); return null; }
    }

    void hookIcons(Class<?> c) {
        XposedBridge.log("QsRed icons hooked");
        // Override the special per-tile tints (brightness, silent...) on active tiles
        XposedBridge.hookAllMethods(c, "drawableTint", new XC_MethodHook() {
            protected void afterHookedMethod(MethodHookParam m) {
                try {
                    Drawable d = (Drawable) m.args[1];
                    if ((Integer) field(m.args[0], "state") == 2) {
                        d.setColorFilter(color("qsred_icon", Color.WHITE), PorterDuff.Mode.SRC_IN);
                        tinted.put(d, true);
                    } else if (tinted.remove(d) != null) d.clearColorFilter();
                } catch (Throwable t) { XposedBridge.log(t); }
            }
        });
        // Custom PNG for Wi-Fi and mobile data on the large tiles
        XposedBridge.hookAllMethods(c, "updateIconInternal", new XC_MethodHook() {
            protected void afterHookedMethod(MethodHookParam m) {
                try {
                    if (!(Boolean) field(m.thisObject, "card")) return;
                    android.graphics.Bitmap b = custom((String) field(m.args[0], "spec"), (Integer) field(m.args[0], "state") == 2);
                    if (b == null) return;
                    ImageView v = (ImageView) field(m.thisObject, "icon");
                    Drawable old = v.getDrawable();
                    if (old != null && old.getIntrinsicWidth() > 0)
                        b = android.graphics.Bitmap.createScaledBitmap(b, old.getIntrinsicWidth(), old.getIntrinsicHeight(), true);
                    v.setImageDrawable(new android.graphics.drawable.BitmapDrawable(v.getResources(), b));
                } catch (Throwable t) { XposedBridge.log(t); }
            }
        });
    }

    final Set<String> logged = new HashSet<>();

    // The large Wi-Fi / mobile data tiles use their own icon class
    void hookCards(Class<?> c) {
        XposedBridge.log("QsRed large icons hooked");
        XposedBridge.hookAllMethods(c, "setIcon", new XC_MethodHook() {
            protected void afterHookedMethod(MethodHookParam m) {
                applyCard((android.view.View) m.thisObject, m.args[0]);
            }
        });
    }

    void applyCard(android.view.View icon, Object state) {
        try {
            if (state == null) return;
            String spec = (String) field(state, "spec");
            boolean on = (Integer) field(state, "state") == 2;
            ImageView v = (ImageView) field(icon, "icon");
            android.graphics.Bitmap b = custom(spec, on);
            if (logged.add(spec + on)) XposedBridge.log("QsRed large tile " + spec + " on=" + on + " png=" + (b != null));
            Drawable old = v.getDrawable();
            if (b == null) {
                if (on && old != null) old.setColorFilter(color("qsred_icon", Color.WHITE), PorterDuff.Mode.SRC_IN);
                return;
            }
            // The icon box is FIT_XY and stock glyphs fill under half of it, so pad the PNG to match
            int size = Math.round(Math.max(b.getWidth(), b.getHeight()) / 0.55f);
            android.graphics.Bitmap padded = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
            new android.graphics.Canvas(padded).drawBitmap(b, (size - b.getWidth()) / 2f, (size - b.getHeight()) / 2f, null);
            b = padded;
            v.setImageDrawable(new android.graphics.drawable.BitmapDrawable(v.getResources(), b));
        } catch (Throwable t) { XposedBridge.log(t); }
    }

    // Tiles can receive their first state before the hook exists, so read it back from the card
    void applyCurrent(final android.view.View icon) {
        icon.postDelayed(new Runnable() { public void run() {
            try {
                android.view.ViewParent p = icon.getParent();
                while (p != null && !p.getClass().getName().endsWith(".QSCardItemView")) p = p.getParent();
                if (p != null) applyCard(icon, field(p, "state"));
            } catch (Throwable t) { XposedBridge.log(t); }
        }}, 500);
    }

    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        if (p.packageName.equals("android")) { VolumeKeys.install(p.classLoader); return; }
        if (p.packageName.equals("com.miui.home")) { Bend.install(p.classLoader); return; }
        if (!p.packageName.equals("com.android.systemui")) return;
        XposedBridge.log("QsRed loaded");
        Dpi.install(p.classLoader);
        Battery.install(p.classLoader);
        Bar.install(p.classLoader);
        Icons.install(p.classLoader);
        // Tile icons: the class lives in the plugin's loader, so grab it when the view appears
        XposedHelpers.findAndHookMethod(android.view.View.class, "onAttachedToWindow", new XC_MethodHook() {
            protected void beforeHookedMethod(MethodHookParam m) {
                Class<?> c = m.thisObject.getClass();
                Icons.onAttach(m.thisObject);
                if (c.getName().equals("miui.systemui.controlcenter.qs.tileview.QSTileItemIconView") && done.add(c)) hookIcons(c);
                if (c.getName().equals("miui.systemui.controlcenter.qs.tileview.QSCardItemIconView")) {
                    if (done.add(c)) hookCards(c);
                    applyCurrent((android.view.View) m.thisObject);
                }
            }
        });
        // Big and small tile backgrounds
        XposedHelpers.findAndHookMethod(Resources.Theme.class, "getDrawable", int.class, new XC_MethodHook() {
            protected void afterHookedMethod(MethodHookParam m) {
                String n = name(((Resources.Theme) m.thisObject).getResources(), (Integer) m.args[0]);
                if (!n.matches("qs_(card_)?background_(enabled|warning)")) return;
                Drawable d = ((Drawable) m.getResult()).mutate();
                int c = color("qsred_tile", RED);
                if (d instanceof GradientDrawable) ((GradientDrawable) d).setColor(c);
                else d.setColorFilter(c, PorterDuff.Mode.SRC_IN);
                m.setResult(d);
            }
        });
        // White text on the red big tiles
        XposedHelpers.findAndHookMethod(Resources.class, "getColor", int.class, Resources.Theme.class, new XC_MethodHook() {
            protected void afterHookedMethod(MethodHookParam m) {
                String n = name((Resources) m.thisObject, (Integer) m.args[0]);
                if (n.equals("qs_card_primary_text_enabled_color")) m.setResult(Color.WHITE);
                else if (n.equals("qs_card_secondary_text_enabled_color")) m.setResult(0xB3FFFFFF);
            }
        });
    }
}
