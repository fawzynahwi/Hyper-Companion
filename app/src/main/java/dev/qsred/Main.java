package dev.qsred;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.io.*;

public class Main extends Activity {
    static final String[] KEYS = {"qsred_wifi", "qsred_cell", "qsred_wifi_off", "qsred_cell_off"};
    static final String[] FILES = {"wifi.png", "mobile.png", "wifi_off.png", "mobile_off.png"};
    static final String[] NAMES = {"Wi-Fi on", "Data on", "Wi-Fi off", "Data off"};
    static final String[] SWATCHES = {"#EB0013","#FF9500","#34C759","#0A84FF","#AF52DE","#FFFFFF","#000000"};
    final ImageView[] previews = new ImageView[4];
    final TextView[] hints = new TextView[4];
    int tileColor, iconColor, dpi, battery, bendAmt = 100, bendStyle, sbDp = 36;
    boolean sbOn, blackOn, wifiStdHide;
    int clockPct = 100, notifPct = 100;
    boolean bendOn;
    boolean animate;
    int accent, onAccent, bgColor, cardColor, fgColor, dimColor;

    SharedPreferences app() { return getSharedPreferences("app", MODE_PRIVATE); }

    // App theme: follow system (0), light (1) or dark (2)
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        int mode = base.getSharedPreferences("app", MODE_PRIVATE).getInt("mode", 0);
        if (mode != 0) {
            android.content.res.Configuration c = new android.content.res.Configuration();
            c.fontScale = 0;
            c.uiMode = mode == 2 ? 32 : 16;
            applyOverrideConfiguration(c);
        }
    }

    int you(String name, int fallback) {
        int id = getResources().getIdentifier(name, "color", "android");
        return id != 0 ? getColor(id) : fallback;
    }

    void palette() {
        boolean night = (getResources().getConfiguration().uiMode & 48) == 32;
        bgColor = night ? 0xFF000000 : 0xFFF2F2F6;
        cardColor = night ? 0xFF0F0F12 : 0xFFFFFFFF;
        fgColor = night ? 0xFFF4F4F5 : 0xFF121214;
        dimColor = night ? 0xFF9A9AA2 : 0xFF6E6E76;
        accent = app().getBoolean("monet", false)
            ? you(night ? "system_accent1_200" : "system_accent1_600", Hook.RED)
            : app().getInt("accent", Hook.RED);
        onAccent = (Color.red(accent) * 3 + Color.green(accent) * 6 + Color.blue(accent)) > 1500 ? Color.BLACK : Color.WHITE;
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bgColor));
        getWindow().setStatusBarColor(bgColor);
        getWindow().setNavigationBarColor(bgColor);
        getWindow().getDecorView().setSystemUiVisibility(night ? 0 : 0x2000 | 0x10);
    }

    // Adds a touch ripple to a rounded surface
    android.graphics.drawable.Drawable press(android.graphics.drawable.Drawable g) {
        return new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf((accent & 0xFFFFFF) | 0x33000000), g, null);
    }

    void section(LinearLayout page, String name, int top) {
        TextView t = text(name, 12, accent, true);
        t.setTag("sec");
        t.setPadding(dp(6), 0, 0, 0);
        add(page, t, -1, -2, top);
    }

    void tint(SeekBar s) {
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
        s.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
    }
    boolean dpiOn;

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radius));
        if (color == cardColor) g.setStroke(dp(1), (fgColor & 0xFFFFFF) | 0x0D000000);
        return g;
    }
    static String hex(int c) { return String.format("#%06X", c & 0xFFFFFF); }
    TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    LinearLayout box(int orientation) { LinearLayout l = new LinearLayout(this); l.setOrientation(orientation); return l; }
    void add(LinearLayout parent, View v, int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.topMargin = dp(top); parent.addView(v, p);
    }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    int saved(String key, int def) {
        try { return Color.parseColor(Settings.Global.getString(getContentResolver(), key)); }
        catch (Exception e) { return def; }
    }

    static final String[] TABS = {"Control center", "Status bar", "Gestures", "App"};
    final LinearLayout[] pages = new LinearLayout[4];
    final LinearLayout[] items = new LinearLayout[4];
    TextView title, subtitle;
    dev.qsred.glass.GlassView glass;
    dev.qsred.glass.GlassSource source;
    int slideDir;

    // The selected tab: the accent colour with a glossy highlight and a thin rim, like a drop of glass
    android.graphics.drawable.Drawable glossy(int color, int radius) {
        GradientDrawable base = round(color, radius);
        GradientDrawable gloss = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x66FFFFFF, 0x00FFFFFF});
        gloss.setCornerRadius(dp(radius));
        GradientDrawable ring = new GradientDrawable();
        ring.setColor(Color.TRANSPARENT);
        ring.setCornerRadius(dp(radius));
        ring.setStroke(dp(1), 0x66FFFFFF);
        return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{base, gloss, ring});
    }
    ScrollView scroll;
    View apply;
    Dock nav;
    int tab;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        palette();
        int savedSb = Settings.Global.getInt(getContentResolver(), "qsred_sb", 0);
        sbOn = b != null ? b.getBoolean("sbOn") : savedSb > 0;
        sbDp = b != null ? b.getInt("sbDp") : (savedSb > 0 ? savedSb : systemBarDp());
        clockPct = b != null ? b.getInt("clockPct") : Settings.Global.getInt(getContentResolver(), "qsred_clock", 100);
        notifPct = b != null ? b.getInt("notifPct") : Settings.Global.getInt(getContentResolver(), "qsred_notif", 100);
        blackOn = b != null ? b.getBoolean("blackOn") : Settings.Global.getInt(getContentResolver(), "qsred_black", 0) == 1;
        wifiStdHide = b != null ? b.getBoolean("wifiStdHide") : Settings.Global.getInt(getContentResolver(), "qsred_wifi_std", 0) == 1;
        int savedBend = Settings.Global.getInt(getContentResolver(), "qsred_bend", 0);
        bendOn = b != null ? b.getBoolean("bendOn") : savedBend > 0;
        bendAmt = b != null ? b.getInt("bendAmt") : (savedBend > 0 ? savedBend : 100);
        bendStyle = b != null ? b.getInt("bendStyle") : Settings.Global.getInt(getContentResolver(), "qsred_bend_style", 0);
        battery = b != null ? b.getInt("battery") : Settings.Global.getInt(getContentResolver(), "qsred_battery", 100);
        tileColor = b != null ? b.getInt("tile") : saved("qsred_tile", Hook.RED);
        iconColor = b != null ? b.getInt("icon") : saved("qsred_icon", Color.WHITE);
        int savedDpi = Settings.Global.getInt(getContentResolver(), "qsred_dpi", 0);
        dpiOn = b != null ? b.getBoolean("dpiOn") : savedDpi > 0;
        dpi = b != null ? b.getInt("dpi") : Math.max(400, Math.min(600, savedDpi > 0 ? savedDpi : getResources().getDisplayMetrics().densityDpi));

        FrameLayout root = new FrameLayout(this);
        FrameLayout stack = new FrameLayout(this);
        for (int i = 0; i < 4; i++) {
            pages[i] = box(LinearLayout.VERTICAL);
            stack.addView(pages[i]);
        }
        LinearLayout content = box(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(10), dp(14), dp(180));
        LinearLayout header = box(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(6), dp(20), 0, dp(18));
        LinearLayout words = box(LinearLayout.VERTICAL);
        title = text("", 30, fgColor, true);
        words.addView(title);
        subtitle = text("", 14, dimColor, false);
        words.addView(subtitle);
        header.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView restart = new ImageView(this);
        restart.setImageResource(R.drawable.nav_restart);
        restart.setColorFilter(accent);
        restart.setScaleType(ImageView.ScaleType.CENTER);
        restart.setBackground(press(round(cardColor, 24)));
        restart.setContentDescription("Restart System UI");
        restart.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { confirmRestart(); }});
        bounce(restart);
        header.addView(restart, new LinearLayout.LayoutParams(dp(48), dp(48)));
        content.addView(header);
        content.addView(stack);
        section(pages[0], "Colors", 8);
        colorRow(pages[0], "Tile background", false);
        colorRow(pages[0], "Active tile icons", true);

        section(pages[0], "Large tile icons", 24);
        add(pages[0], text("Tap a card to choose a transparent PNG", 13, dimColor, false), -1, -2, 4);
        LinearLayout row = null;
        for (int i = 0; i < 4; i++) {
            if (i % 2 == 0) { row = box(LinearLayout.HORIZONTAL); add(pages[0], row, -1, -2, 10); }
            iconCard(row, i);
        }
        LinearLayout pair = box(LinearLayout.HORIZONTAL);
        add(pages[0], pair, -1, dp(48), 12);
        pair.addView(button("Built-in icons", false, new View.OnClickListener() { public void onClick(View v) { builtIn(); }}), half());
        pair.addView(button("Reset icons", false, new View.OnClickListener() { public void onClick(View v) {
            for (int i = 0; i < 4; i++) show(i, null);
            su("for k in qsred_wifi qsred_wifi_off qsred_cell qsred_cell_off; do settings delete global $k; done", null);
        }}), half());

        dpiCard(pages[0]);
        statusBarCard(pages[1]);
        iconsCard(pages[1]);
        batteryCard(pages[1]);
        bendCard(pages[2]);
        systemPage(pages[2]);
        settingsPage(pages[3]);
        for (LinearLayout pg : pages) Fold.apply(this, pg);

        scroll = new ScrollView(this);
        scroll.addView(content);
        source = new dev.qsred.glass.GlassSource(this);       // the page the glass bar frosts
        source.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        root.addView(source, new FrameLayout.LayoutParams(-1, -1));
        

        LinearLayout bottom = box(LinearLayout.VERTICAL);
        bottom.setPadding(dp(16), 0, dp(16), dp(14));
        apply = button("Apply changes", true, new View.OnClickListener() { public void onClick(View v) {
            su("settings put global qsred_tile '" + hex(tileColor) + "' && settings put global qsred_icon '" + hex(iconColor) + "' && settings put global qsred_dpi " + (dpiOn ? dpi : 0) + " && settings put global qsred_battery " + battery + " && settings put global qsred_sb " + (sbOn ? sbDp : 0) + " && settings put global qsred_clock " + clockPct + " && settings put global qsred_notif " + notifPct + " && settings put global qsred_black " + (blackOn ? 1 : 0) + " && settings put global qsred_wifi_std " + (wifiStdHide ? 1 : 0) + " && settings put global qsred_bend " + (bendOn ? bendAmt : 0) + " && settings put global qsred_bend_style " + bendStyle + " && killall com.android.systemui", null);
        }});
        apply.setBackground(press(round(accent, 28)));
        bounce(apply);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, dp(56));
        ap.gravity = Gravity.CENTER_HORIZONTAL;
        ap.bottomMargin = dp(10);
        apply.setPadding(dp(28), 0, dp(28), 0);
        bottom.addView(apply, ap);

        nav = new Dock(this, accent);
        GradientDrawable pill = round(cardColor, 36);
        pill.setStroke(dp(1), (dimColor & 0xFFFFFF) | 0x30000000);
        nav.setBackground(pill);
        nav.setElevation(dp(10));
        nav.setPadding(dp(8), dp(8), dp(8), dp(8));
        int[] icons = {R.drawable.nav_colors, R.drawable.nav_battery, R.drawable.nav_icons, R.drawable.nav_settings};
        String[] short_ = {"Control", "Status", "Gestures", "App"};
        for (int i = 0; i < 4; i++) {
            final int n = i;
            LinearLayout item = box(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER);
            ImageView icon = new ImageView(this);
            icon.setImageResource(icons[i]);
            item.addView(icon);
            TextView label = text(short_[i], 14, onAccent, true);
            label.setSingleLine(true);
            label.setPadding(dp(8), 0, 0, 0);
            item.addView(label);
            item.setContentDescription(TABS[i]);
            item.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                slideDir = Integer.signum(n - tab); select(n);
            }});
            bounce(item);
            items[i] = item;
            nav.addView(item, new LinearLayout.LayoutParams(0, dp(48), 1));
        }
        if (app().getBoolean("glass", true) && Build.VERSION.SDK_INT >= 31) {
            nav.setBackground(null);
            nav.setElevation(dp(14));          // keeps the icons above the glass and its shadow
            nav.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout wrap = new FrameLayout(this);
            glass = new dev.qsred.glass.GlassView(this);
            glass.setSource(source);
            glass.setShape(dp(32), true);
            glass.setTint((getResources().getConfiguration().uiMode & 48) == 32 ? 0x66121212 : 0x66FFFFFF);
            glass.setElevation(dp(8));
            wrap.addView(glass, new FrameLayout.LayoutParams(-1, -1));
            wrap.addView(nav, new FrameLayout.LayoutParams(-1, -1));
            bottom.addView(wrap, new LinearLayout.LayoutParams(-1, dp(64)));
        } else bottom.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
        select(b != null ? Math.min(3, b.getInt("tab")) : 0);
    }

    void confirmRestart() {
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Restart System UI?").setNegativeButton("Cancel", null)
            .setPositiveButton("Restart", new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int w) {
                su("killall com.android.systemui", null);
            }}).create();
        d.show();
        d.getWindow().setBackgroundDrawable(round(cardColor, 28));
        d.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(accent);
        d.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(accent);
    }

    // Swipe sideways anywhere to change tab (not when the touch starts on a slider)
    float swipeX, swipeY;
    long swipeT;
    boolean swipeOk;

    boolean onSlider(View v, int x, int y) {
        if (v.getVisibility() != View.VISIBLE) return false;
        int[] l = new int[2];
        v.getLocationOnScreen(l);
        if (x < l[0] || y < l[1] || x > l[0] + v.getWidth() || y > l[1] + v.getHeight()) return false;
        if (v instanceof SeekBar || v instanceof HorizontalScrollView) return true;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) if (onSlider(((ViewGroup) v).getChildAt(i), x, y)) return true;
        return false;
    }

    public boolean dispatchTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            swipeX = e.getRawX(); swipeY = e.getRawY(); swipeT = e.getEventTime();
            swipeOk = !onSlider(getWindow().getDecorView(), (int) e.getRawX(), (int) e.getRawY());
        } else if (a == MotionEvent.ACTION_UP && swipeOk) {
            float dx = e.getRawX() - swipeX, dy = e.getRawY() - swipeY;
            if (Math.abs(dx) > dp(90) && Math.abs(dx) > 2 * Math.abs(dy) && e.getEventTime() - swipeT < 700) {
                int to = tab + (dx < 0 ? 1 : -1);
                if (to >= 0 && to < 4) { slideDir = dx < 0 ? 1 : -1; select(to); }
            }
        } else if (a == MotionEvent.ACTION_CANCEL) swipeOk = false;
        return super.dispatchTouchEvent(e);
    }

    public void onBackPressed() {
        if (tab != 0) { slideDir = -1; select(0); } else super.onBackPressed();
    }

    void select(int n) {
        boolean changed = animate && n != tab;
        tab = n;
        title.setText(TABS[n]);
        title.setTextSize(30);
        String[] about = {"Colors, tile icons and size", "Height, clock and battery", "Recents and volume panel", "Theme, accent and backup"};
        subtitle.setText(about[n]);
        for (int i = 0; i < 4; i++) {
            pages[i].setVisibility(i == n ? View.VISIBLE : View.GONE);
            boolean on = i == n;
            ((ImageView) items[i].getChildAt(0)).setColorFilter(on ? onAccent : dimColor);
            items[i].getChildAt(1).setVisibility(on ? View.VISIBLE : View.GONE);
            ((LinearLayout.LayoutParams) items[i].getLayoutParams()).weight = on ? 2.4f : 1f;
            items[i].requestLayout();
        }
        final int at = n;
        nav.post(new Runnable() { public void run() { nav.move(at); }});
        apply.setVisibility(n <= 1 ? View.VISIBLE : View.GONE);
        scroll.scrollTo(0, 0);
        if (changed) {
            android.view.animation.Interpolator ease = new android.view.animation.DecelerateInterpolator(2.5f);
            title.setAlpha(0f); title.setTranslationY(dp(14));
            title.animate().alpha(1f).translationY(0).setDuration(360).setInterpolator(ease).start();
        }
        // Cards cascade in, from the side you travelled from
        for (int i = 0; i < pages[n].getChildCount(); i++) {
            View v = pages[n].getChildAt(i);
            v.animate().cancel();
            v.setAlpha(0f); v.setTranslationY(dp(36)); v.setTranslationX(slideDir * dp(50));
            v.setScaleX(0.96f); v.setScaleY(0.96f);
            v.animate().alpha(1f).translationX(0).translationY(0).scaleX(1f).scaleY(1f)
                .setStartDelay(Math.min(i, 8) * 40L).setDuration(420)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2.5f)).start();
        }
        animate = true;
        slideDir = 0;
    }

    static final String[] ACTIONS = {"None", "Play / pause", "Next track", "Previous track", "Flashlight"};
    static final String[][] GESTURES = {
        {"long_up", "Volume up: long press", "2"}, {"long_down", "Volume down: long press", "3"},
        {"dbl_up", "Volume up: double press", "0"}, {"dbl_down", "Volume down: double press", "0"},
        {"tpl_up", "Volume up: triple press", "0"}, {"tpl_down", "Volume down: triple press", "0"}};

    // The system hook reads one setting: on,screenOn,longMs,then the six actions
    void pushKeys() {
        SharedPreferences p = app();
        StringBuilder sb = new StringBuilder();
        sb.append(p.getBoolean("keys_on", false) ? 1 : 0).append(',').append(p.getBoolean("keys_screen_on", false) ? 1 : 0).append(',').append(p.getInt("keys_long_ms", 600));
        for (String[] g : GESTURES) sb.append(',').append(p.getInt(g[0], Integer.parseInt(g[2])));
        su("settings put global qsred_keys '" + sb + "'", null);
    }

    void switchRow(LinearLayout c, String label, final String key, boolean def) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextColor(fgColor);
        sw.setTextSize(15);
        sw.setChecked(app().getBoolean(key, def));
        sw.setThumbTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, dimColor}));
        sw.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{(accent & 0xFFFFFF) | 0x66000000, (dimColor & 0xFFFFFF) | 0x55000000}));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean checked) { app().edit().putBoolean(key, checked).apply(); pushKeys(); }
        });
        add(c, sw, -1, -2, 8);
    }

    void gestureRow(LinearLayout page, final String[] g) {
        final TextView value = text("", 15, accent, true);
        value.setText(ACTIONS[app().getInt(g[0], Integer.parseInt(g[2]))]);
        LinearLayout r = box(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(14), dp(18), dp(14));
        r.setBackground(press(round(cardColor, 22)));
        r.addView(text(g[1], 15, fgColor, false), new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(value);
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            AlertDialog d = new AlertDialog.Builder(Main.this).setTitle(g[1]).setItems(ACTIONS, new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int which) {
                app().edit().putInt(g[0], which).apply();
                value.setText(ACTIONS[which]);
                pushKeys();
            }}).create();
            d.show();
            d.getWindow().setBackgroundDrawable(round(cardColor, 28));
        }});
        bounce(r);
        add(page, r, -1, -2, 8);
    }

    void systemPage(LinearLayout page) {
        section(page, "Volume panel", 8);
        LinearLayout c = box(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(cardColor, 22));
        add(page, c, -1, -2, 10);
        switchRow(c, "Volume key shortcuts", "keys_on", false);
        switchRow(c, "Also work with the screen on", "keys_screen_on", false);
        final TextView ms = text("Long press time: " + app().getInt("keys_long_ms", 600) + " ms", 15, fgColor, false);
        add(c, ms, -1, -2, 12);
        SeekBar bar = new SeekBar(this);
        bar.setMax(600);
        bar.setProgress(app().getInt("keys_long_ms", 600) - 400);
        tint(bar);
        add(c, bar, -1, dp(40), 0);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { pushKeys(); }
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                app().edit().putInt("keys_long_ms", 400 + p).apply();
                ms.setText("Long press time: " + (400 + p) + " ms");
            }
        });
        add(c, text("Works through the system, so there is no accessibility service. Enable this module for System Framework in LSPosed and reboot once. Changes here apply immediately after that.", 13, dimColor, false), -1, -2, 10);
        add(page, text("Shortcuts", 18, fgColor, true), -1, -2, 24);
        for (String[] g : GESTURES) gestureRow(page, g);
        add(page, text("With the screen off, a single volume press is delayed by about a third of a second when a double or triple press is set for that key.", 13, dimColor, false), -1, -2, 12);
    }

    void settingsPage(LinearLayout page) {
        section(page, "Theme", 8);
        LinearLayout modes = box(LinearLayout.HORIZONTAL);
        modes.setBackground(round(cardColor, 30));
        modes.setPadding(dp(5), dp(5), dp(5), dp(5));
        String[] names = {"System", "Light", "Dark"};
        int mode = app().getInt("mode", 0);
        for (int i = 0; i < 3; i++) {
            final int m = i;
            TextView t = text(names[i], 15, i == mode ? onAccent : fgColor, i == mode);
            t.setGravity(Gravity.CENTER);
            t.setBackground(press(round(i == mode ? accent : Color.TRANSPARENT, 24)));
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                app().edit().putInt("mode", m).apply(); recreate();
            }});
            modes.addView(t, new LinearLayout.LayoutParams(0, dp(44), 1));
        }
        add(page, modes, -1, -2, 10);

        if (Build.VERSION.SDK_INT >= 31) {
            Switch gl = new Switch(this);
            gl.setText("Liquid glass navigation bar");
            gl.setTextSize(16);
            gl.setTextColor(fgColor);
            gl.setPadding(dp(18), dp(16), dp(18), dp(16));
            gl.setBackground(round(cardColor, 22));
            gl.setChecked(app().getBoolean("glass", true));
            gl.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
            gl.setTrackTintList(android.content.res.ColorStateList.valueOf((accent & 0xFFFFFF) | 0x66000000));
            gl.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                public void onCheckedChanged(CompoundButton v, boolean on) { app().edit().putBoolean("glass", on).apply(); recreate(); }
            });
            add(page, gl, -1, -2, 10);
        }
        section(page, "Color", 24);
        final boolean monet = app().getBoolean("monet", false);
        Switch sw = new Switch(this);
        sw.setText("Monet colors (from wallpaper)");
        sw.setTextSize(16);
        sw.setTextColor(fgColor);
        sw.setPadding(dp(18), dp(16), dp(18), dp(16));
        sw.setBackground(round(cardColor, 22));
        sw.setChecked(monet);
        sw.setThumbTintList(android.content.res.ColorStateList.valueOf(monet ? accent : dimColor));
        sw.setTrackTintList(android.content.res.ColorStateList.valueOf(((monet ? accent : dimColor) & 0xFFFFFF) | 0x66000000));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) { app().edit().putBoolean("monet", on).apply(); recreate(); }
        });
        add(page, sw, -1, -2, 10);
        if (!monet) settingRow(page, "Accent color", hex(accent), new View.OnClickListener() { public void onClick(View v) {
            pick("Accent color", accent, new Picked() { public void picked(int c) {
                app().edit().putInt("accent", c).apply(); recreate();
            }});
        }});

        if (!monet) {
            LinearLayout dots = box(LinearLayout.HORIZONTAL);
            for (final String h : new String[]{"#EB0013", "#FF9500", "#34C759", "#00BFA5", "#0A84FF", "#AF52DE", "#FF2D75"}) {
                final int c = Color.parseColor(h);
                View d = new View(this);
                GradientDrawable g = round(c, 40);
                if (c == accent) g.setStroke(dp(3), fgColor);
                d.setBackground(g);
                d.setContentDescription("Accent " + h);
                bounce(d);
                d.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                    app().edit().putInt("accent", c).apply(); recreate();
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                }});
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1); lp.setMargins(dp(3), 0, dp(3), 0);
                dots.addView(d, lp);
            }
            add(page, dots, -1, -2, 12);
        }
        section(page, "Backup", 24);
        settingRow(page, "Export settings", "Save to a file", new View.OnClickListener() { public void onClick(View v) {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE, "hyper-companion.json"), 10);
        }});
        settingRow(page, "Import settings", "Restore from a file", new View.OnClickListener() { public void onClick(View v) {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 11);
        }});
    }

    void settingRow(LinearLayout page, String name, String detail, View.OnClickListener l) {
        LinearLayout r = box(LinearLayout.VERTICAL);
        r.setPadding(dp(18), dp(14), dp(18), dp(14));
        r.setBackground(press(round(cardColor, 22)));
        r.addView(text(name, 16, fgColor, false));
        if (detail.length() > 0) r.addView(text(detail, 13, dimColor, false));
        r.setOnClickListener(l);
        bounce(r);
        add(page, r, -1, -2, 10);
    }

    void exportTo(android.net.Uri uri) {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("qsred_tile", hex(tileColor));
            o.put("qsred_icon", hex(iconColor));
            o.put("qsred_dpi", dpiOn ? dpi : 0);
            o.put("qsred_battery", battery);
            o.put("qsred_wifi_std", wifiStdHide ? 1 : 0);
            o.put("qsred_clock", clockPct);
            o.put("qsred_notif", notifPct);
            o.put("qsred_black", blackOn ? 1 : 0);
            o.put("qsred_sb", sbOn ? sbDp : 0);
            o.put("qsred_bend", bendOn ? bendAmt : 0);
            o.put("qsred_bend_style", bendStyle);
            for (String k : KEYS) {
                String v = Settings.Global.getString(getContentResolver(), k);
                if (v != null) o.put(k, v);
            }
            o.put("app_accent", app().getInt("accent", Hook.RED));
            o.put("app_mode", app().getInt("mode", 0));
            o.put("app_monet", app().getBoolean("monet", false));
            o.put("keys_on", app().getBoolean("keys_on", false));
            o.put("keys_screen_on", app().getBoolean("keys_screen_on", false));
            o.put("keys_long_ms", app().getInt("keys_long_ms", 600));
            for (String[] g : GESTURES) o.put(g[0], app().getInt(g[0], Integer.parseInt(g[2])));
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) { out.write(o.toString(2).getBytes("UTF-8")); }
            toast("Settings exported.");
        } catch (Exception e) { toast("Export failed."); }
    }

    // Every value is checked before it goes into a root command
    void importFrom(android.net.Uri uri) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                byte[] buf = new byte[4096];
                for (int n; (n = in.read(buf)) > 0;) {
                    bytes.write(buf, 0, n);
                    if (bytes.size() > 1000000) throw new IOException("too large");
                }
            }
            final org.json.JSONObject o = new org.json.JSONObject(bytes.toString("UTF-8"));
            String tile = o.getString("qsred_tile"), icon = o.getString("qsred_icon");
            if (!tile.matches("#[0-9a-fA-F]{6}") || !icon.matches("#[0-9a-fA-F]{6}")) throw new IOException("bad color");
            StringBuilder cmd = new StringBuilder("settings put global qsred_tile '" + tile + "' && settings put global qsred_icon '" + icon + "'");
            cmd.append(" && settings put global qsred_dpi ").append(o.getInt("qsred_dpi"));
            cmd.append(" && settings put global qsred_battery ").append(o.getInt("qsred_battery"));
            cmd.append(" && settings put global qsred_wifi_std ").append(o.optInt("qsred_wifi_std", 0) == 1 ? 1 : 0);
            cmd.append(" && settings put global qsred_clock ").append(Math.max(100, Math.min(160, o.optInt("qsred_clock", 100))));
            cmd.append(" && settings put global qsred_notif ").append(Math.max(100, Math.min(160, o.optInt("qsred_notif", 100))));
            cmd.append(" && settings put global qsred_black ").append(o.optInt("qsred_black", 0) == 1 ? 1 : 0);
            cmd.append(" && settings put global qsred_sb ").append(Math.max(0, Math.min(80, o.optInt("qsred_sb", 0))));
            cmd.append(" && settings put global qsred_bend ").append(o.optInt("qsred_bend", 0));
            cmd.append(" && settings put global qsred_bend_style ").append(o.optInt("qsred_bend_style", 0) == 1 ? 1 : 0);
            for (String k : KEYS) {
                String v = o.optString(k, "");
                if (v.length() == 0) cmd.append("; settings delete global ").append(k);
                else if (v.matches("[A-Za-z0-9+/=]+")) cmd.append("; settings put global ").append(k).append(" '").append(v).append("'");
                else throw new IOException("bad icon");
            }
            su(cmd.toString(), new Runnable() { public void run() {
                int a = o.optInt("app_accent", 0);
                app().edit().putInt("accent", a == 0 ? Hook.RED : a).putInt("mode", o.optInt("app_mode", 0)).putBoolean("monet", o.optBoolean("app_monet", false)).apply();
                SharedPreferences.Editor ke = app().edit();
                ke.putBoolean("keys_on", o.optBoolean("keys_on", false)).putBoolean("keys_screen_on", o.optBoolean("keys_screen_on", false));
                ke.putInt("keys_long_ms", Math.max(400, Math.min(1000, o.optInt("keys_long_ms", 600))));
                for (String[] g : GESTURES) ke.putInt(g[0], Math.max(0, Math.min(ACTIONS.length - 1, o.optInt(g[0], Integer.parseInt(g[2])))));
                ke.apply();
                pushKeys();
                toast("Imported. Restart System UI to see the changes.");
                reload();
            }});
        } catch (Exception e) { toast("That file isn't a valid backup."); }
    }

    // Start fresh so no old on-screen values survive an import
    void reload() {
        finish();
        startActivity(new Intent(this, Main.class));
    }

    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("tab", tab); b.putBoolean("wifiStdHide", wifiStdHide); b.putInt("clockPct", clockPct); b.putInt("notifPct", notifPct); b.putBoolean("blackOn", blackOn); b.putBoolean("sbOn", sbOn); b.putInt("sbDp", sbDp); b.putBoolean("bendOn", bendOn); b.putInt("bendAmt", bendAmt); b.putInt("bendStyle", bendStyle); b.putInt("battery", battery); b.putBoolean("dpiOn", dpiOn); b.putInt("dpi", dpi); b.putInt("tile", tileColor); b.putInt("icon", iconColor);
    }

    void dpiCard(LinearLayout root) {
        section(root, "Panel size", 24);
        LinearLayout c = box(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(cardColor, 22));
        add(root, c, -1, -2, 10);
        Switch on = new Switch(this);
        on.setText("Custom control center DPI");
        on.setTextColor(fgColor);
        on.setTextSize(16);
        on.setChecked(dpiOn);
        add(c, on, -1, -2, 0);
        final TextView value = text("", 32, accent, true);
        value.setGravity(Gravity.CENTER);
        add(c, value, -1, -2, 10);
        LinearLayout row = box(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        add(c, row, -1, -2, 6);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(200);
        tint(bar);
        on.setThumbTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, dimColor}));
        on.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{(accent & 0xFFFFFF) | 0x66000000, (dimColor & 0xFFFFFF) | 0x55000000}));
        bar.setProgress(dpi - 400);
        final Button minus = button("\u2212", false, new View.OnClickListener() { public void onClick(View v) { bar.setProgress(bar.getProgress() - 1); }});
        final Button plus = button("+", false, new View.OnClickListener() { public void onClick(View v) { bar.setProgress(bar.getProgress() + 1); }});
        row.addView(minus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        row.addView(bar, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(plus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        add(c, text("System DPI: " + getResources().getDisplayMetrics().densityDpi + ". Higher DPI makes the panel smaller.", 13, dimColor, false), -1, -2, 8);
        final Runnable refresh = new Runnable() { public void run() {
            value.setText(dpiOn ? dpi + " DPI" : "Off");
            bar.setEnabled(dpiOn); minus.setEnabled(dpiOn); plus.setEnabled(dpiOn);
        }};
        refresh.run();
        on.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean checked) { dpiOn = checked; refresh.run(); }
        });
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
            public void onProgressChanged(SeekBar s, int p, boolean user) { dpi = 400 + p; refresh.run(); }
        });
    }

    void saveBend() {
        su("settings put global qsred_bend " + (bendOn ? bendAmt : 0) + " && settings put global qsred_bend_style " + bendStyle, null);
    }

    void bendCard(LinearLayout root) {
        section(root, "Recents bend", 8);
        LinearLayout c = box(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(cardColor, 22));
        add(root, c, -1, -2, 10);
        Switch on = new Switch(this);
        on.setText("Bend recents cards");
        on.setTextColor(fgColor);
        on.setTextSize(16);
        on.setChecked(bendOn);
        on.setThumbTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, dimColor}));
        on.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{(accent & 0xFFFFFF) | 0x66000000, (dimColor & 0xFFFFFF) | 0x55000000}));
        add(c, on, -1, -2, 0);
        final TextView value = text("", 28, accent, true);
        value.setGravity(Gravity.CENTER);
        add(c, value, -1, -2, 10);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(175);
        bar.setProgress(bendAmt - 25);
        tint(bar);
        add(c, bar, -1, dp(40), 4);
        final LinearLayout styles = box(LinearLayout.HORIZONTAL);
        styles.setBackground(round(bgColor, 26));
        styles.setPadding(dp(4), dp(4), dp(4), dp(4));
        add(c, styles, -1, -2, 8);
        final TextView[] chips = new TextView[2];
        String[] names = {"Curtain", "Drop"};
        for (int i = 0; i < 2; i++) {
            final int n = i;
            chips[i] = text(names[i], 14, fgColor, false);
            chips[i].setGravity(Gravity.CENTER);
            chips[i].setOnClickListener(new View.OnClickListener() { public void onClick(View v) { bendStyle = n; refreshBend(value, chips, bar); saveBend(); }});
            styles.addView(chips[i], new LinearLayout.LayoutParams(0, dp(40), 1));
        }
        refreshBend(value, chips, bar);
        add(c, text("Cards bend as you swipe through recents. Enable the Launcher in LSPosed for this module, then restart it once.", 13, dimColor, false), -1, -2, 10);
        add(c, button("Restart launcher", false, new View.OnClickListener() { public void onClick(View v) { su("killall com.miui.home", null); }}), -1, dp(46), 10);
        on.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean checked) { bendOn = checked; refreshBend(value, chips, bar); saveBend(); }
        });
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { saveBend(); }
            public void onProgressChanged(SeekBar s, int p, boolean user) { bendAmt = 25 + p; value.setText(bendAmt + "%"); }
        });
    }

    void refreshBend(TextView value, TextView[] chips, SeekBar bar) {
        value.setText(bendOn ? bendAmt + "%" : "Off");
        bar.setEnabled(bendOn);
        for (int i = 0; i < 2; i++) {
            chips[i].setEnabled(bendOn);
            chips[i].setTextColor(i == bendStyle ? onAccent : fgColor);
            chips[i].setTypeface(i == bendStyle ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            chips[i].setBackground(round(i == bendStyle ? accent : Color.TRANSPARENT, 22));
            chips[i].setAlpha(bendOn ? 1f : 0.5f);
        }
    }

    // Soft press: shrinks under the finger and springs back
    void bounce(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() { public boolean onTouch(View view, MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).setInterpolator(null).start();
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                view.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(new android.view.animation.OvershootInterpolator(3.5f)).start();
            return false;
        }});
    }

    // Height of the stock status bar in dp, as this device reports it
    int systemBarDp() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        float d = getResources().getDisplayMetrics().density;
        return id == 0 ? 36 : Math.max(20, Math.min(60, Math.round(getResources().getDimensionPixelSize(id) / d)));
    }

    void statusBarCard(LinearLayout root) {
        section(root, "Status bar height", 8);
        LinearLayout c = box(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(cardColor, 22));
        add(root, c, -1, -2, 10);
        Switch on = new Switch(this);
        on.setText("Custom height");
        on.setTextColor(fgColor);
        on.setTextSize(16);
        on.setChecked(sbOn);
        on.setThumbTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, dimColor}));
        on.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{(accent & 0xFFFFFF) | 0x66000000, (dimColor & 0xFFFFFF) | 0x55000000}));
        add(c, on, -1, -2, 0);
        final TextView value = text("", 28, accent, true);
        value.setGravity(Gravity.CENTER);
        add(c, value, -1, -2, 10);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(48);
        bar.setProgress(Math.max(0, Math.min(48, sbDp - 12)));
        tint(bar);
        add(c, bar, -1, dp(40), 4);
        add(c, text("Overrides the theme's height. This device's stock height is " + systemBarDp() + " dp. The dynamic island is not resized; use HyperIsland for that. Tap Apply to restart System UI.", 13, dimColor, false), -1, -2, 8);
        final Runnable refresh = new Runnable() { public void run() {
            value.setText(sbOn ? sbDp + " dp" : "Off");
            bar.setEnabled(sbOn);
        }};
        refresh.run();
        on.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean checked) { sbOn = checked; refresh.run(); }
        });
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
            public void onProgressChanged(SeekBar s, int p, boolean user) { sbDp = 12 + p; refresh.run(); }
        });
    }

    void pctBar(LinearLayout c, final String label, int value, final boolean clock) {
        final TextView t = text(label + ": " + (value == 100 ? "stock" : value + "%"), 15, fgColor, false);
        add(c, t, -1, -2, 10);
        SeekBar bar = new SeekBar(this);
        bar.setMax(60);
        bar.setProgress(value - 100);
        tint(bar);
        add(c, bar, -1, dp(40), 0);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (clock) clockPct = 100 + p; else notifPct = 100 + p;
                t.setText(label + ": " + (p == 0 ? "stock" : (100 + p) + "%"));
            }
        });
    }

    void iconsCard(LinearLayout root) {
        section(root, "Clock and icons", 24);
        LinearLayout c = box(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(cardColor, 22));
        add(root, c, -1, -2, 10);
        pctBar(c, "Clock size", clockPct, true);
        pctBar(c, "Notification icon size", notifPct, false);
        Switch sw = new Switch(this);
        sw.setText("Pure black icons and clock");
        sw.setTextColor(fgColor);
        sw.setTextSize(15);
        sw.setChecked(blackOn);
        sw.setThumbTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, dimColor}));
        sw.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{(accent & 0xFFFFFF) | 0x66000000, (dimColor & 0xFFFFFF) | 0x55000000}));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean checked) { blackOn = checked; }
        });
        add(c, sw, -1, -2, 12);
        Switch ws = new Switch(this);
        ws.setText("Hide the Wi-Fi number (4, 5, 6)");
        ws.setTextColor(fgColor);
        ws.setTextSize(15);
        ws.setChecked(wifiStdHide);
        ws.setThumbTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, dimColor}));
        ws.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{(accent & 0xFFFFFF) | 0x66000000, (dimColor & 0xFFFFFF) | 0x55000000}));
        ws.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean checked) { wifiStdHide = checked; }
        });
        add(c, ws, -1, -2, 8);
        add(c, text("Black only replaces dark tints, so it applies on light backgrounds. Tap Apply to restart System UI.", 13, dimColor, false), -1, -2, 8);
    }

    void batteryCard(LinearLayout root) {
        section(root, "Battery icon", 24);
        LinearLayout c = box(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(cardColor, 22));
        add(root, c, -1, -2, 10);
        final TextView value = text(battery + "%", 32, accent, true);
        value.setGravity(Gravity.CENTER);
        add(c, value, -1, -2, 0);
        SeekBar bar = new SeekBar(this);
        bar.setMax(100);
        bar.setProgress(battery - 80);
        tint(bar);
        add(c, bar, -1, dp(40), 6);
        add(c, text("100% is the system size.", 13, dimColor, false), -1, -2, 4);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
            public void onProgressChanged(SeekBar s, int p, boolean user) { battery = 80 + p; value.setText(battery + "%"); }
        });
    }

    LinearLayout.LayoutParams half() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1); p.setMargins(dp(4), 0, dp(4), 0); return p;
    }
    GradientDrawable circle(int color) {
        GradientDrawable g = round(color, 24); g.setStroke(dp(2), 0x66888888); return g;
    }

    interface Picked { void picked(int color); }

    void colorRow(LinearLayout root, String label, final boolean icon) {
        LinearLayout row = box(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(18), dp(14));
        row.setBackground(press(round(cardColor, 22)));
        final View dot = new View(this);
        dot.setBackground(circle(icon ? iconColor : tileColor));
        row.addView(dot, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView name = text(label, 16, fgColor, false);
        name.setPadding(dp(14), 0, dp(8), 0);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        final TextView value = text(hex(icon ? iconColor : tileColor), 15, dimColor, false);
        value.setTypeface(Typeface.MONOSPACE);
        row.addView(value);
        row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pick(label(icon), icon ? iconColor : tileColor, new Picked() { public void picked(int c) {
            if (icon) iconColor = c; else tileColor = c;
            dot.setBackground(circle(c)); value.setText(hex(c));
        }}); }});
        bounce(row);
        add(root, row, -1, -2, 10);
    }
    String label(boolean icon) { return icon ? "Active tile icons" : "Tile background"; }

    void pick(String title, int initial, final Picked done) {
        final float[] hsv = new float[3];
        Color.colorToHSV(initial, hsv);
        LinearLayout l = box(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(12), dp(20), 0);
        final View preview = new View(this);
        add(l, preview, -1, dp(56), 0);
        final EditText code = new EditText(this);
        code.setSingleLine(true);
        code.setGravity(Gravity.CENTER);
        add(l, code, -1, -2, 6);
        final SeekBar[] bars = new SeekBar[3];
        final boolean[] syncing = {false};
        final Runnable refresh = new Runnable() { public void run() {
            int c = Color.HSVToColor(hsv);
            preview.setBackground(round(c, 18));
            gradient(bars[1], new int[]{Color.HSVToColor(new float[]{hsv[0], 0, hsv[2]}), Color.HSVToColor(new float[]{hsv[0], 1, hsv[2]})});
            gradient(bars[2], new int[]{Color.BLACK, Color.HSVToColor(new float[]{hsv[0], hsv[1], 1})});
        }};
        final Runnable setBars = new Runnable() { public void run() {
            syncing[0] = true;
            bars[0].setProgress(Math.round(hsv[0])); bars[1].setProgress(Math.round(hsv[1] * 100)); bars[2].setProgress(Math.round(hsv[2] * 100));
            syncing[0] = false;
        }};
        String[] names = {"Hue", "Saturation", "Brightness"};
        for (int i = 0; i < 3; i++) {
            add(l, text(names[i], 13, dimColor, false), -1, -2, 10);
            bars[i] = new SeekBar(this);
            bars[i].setMax(i == 0 ? 360 : 100);
            add(l, bars[i], -1, dp(32), 0);
        }
        int[] rainbow = new int[7];
        for (int i = 0; i < 7; i++) rainbow[i] = Color.HSVToColor(new float[]{i * 60, 1, 1});
        gradient(bars[0], rainbow);
        LinearLayout swatches = box(LinearLayout.HORIZONTAL);
        add(l, swatches, -1, -2, 14);
        setBars.run(); refresh.run(); code.setText(hex(Color.HSVToColor(hsv)));
        SeekBar.OnSeekBarChangeListener change = new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (syncing[0]) return;
                hsv[0] = bars[0].getProgress(); hsv[1] = bars[1].getProgress() / 100f; hsv[2] = bars[2].getProgress() / 100f;
                refresh.run(); code.setText(hex(Color.HSVToColor(hsv)));
            }
        };
        for (SeekBar s : bars) s.setOnSeekBarChangeListener(change);
        for (final String h : SWATCHES) {
            View d = new View(this);
            d.setBackground(circle(Color.parseColor(h)));
            d.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                Color.colorToHSV(Color.parseColor(h), hsv); setBars.run(); refresh.run(); code.setText(h);
            }});
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(34), 1); p.setMargins(dp(3), 0, dp(3), 0);
            swatches.addView(d, p);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(l);
        final AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(scroll).setNegativeButton("Cancel", null)
            .setPositiveButton("Select", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
                String s = code.getText().toString().trim();
                if (!s.startsWith("#")) s = "#" + s;
                if (!s.matches("#[0-9a-fA-F]{6}")) { toast("Use a color like #EB0013"); return; }
                int c = Color.parseColor(s);
                done.picked(c);
            }}).create();
        dialog.show();
        dialog.getWindow().setBackgroundDrawable(round(cardColor, 28));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(accent);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(accent);
    }

    void gradient(SeekBar bar, int[] colors) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors);
        g.setCornerRadius(dp(6)); g.setSize(-1, dp(10));
        bar.setProgressDrawable(new android.graphics.drawable.InsetDrawable(g, 0, dp(11), 0, dp(11)));
    }

    void iconCard(LinearLayout row, final int i) {
        LinearLayout c = box(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(12), dp(12), dp(12), dp(12));
        c.setBackground(press(round(cardColor, 22)));
        FrameLayout frame = new FrameLayout(this);
        previews[i] = new ImageView(this);
        previews[i].setPadding(dp(18), dp(18), dp(18), dp(18));
        hints[i] = text("+", 30, dimColor, false);
        hints[i].setGravity(Gravity.CENTER);
        frame.addView(previews[i], new FrameLayout.LayoutParams(-1, -1));
        frame.addView(hints[i], new FrameLayout.LayoutParams(-1, -1));
        add(c, frame, -1, dp(96), 0);
        add(c, text(NAMES[i], 14, fgColor, false), -2, -2, 8);
        bounce(c);
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/png"), i + 1);
        }});
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.setMargins(dp(4), 0, dp(4), 0);
        row.addView(c, p);
        Bitmap b = null;
        try {
            byte[] d = Base64.decode(Settings.Global.getString(getContentResolver(), KEYS[i]), Base64.DEFAULT);
            b = BitmapFactory.decodeByteArray(d, 0, d.length);
        } catch (Exception ignored) {}
        show(i, b);
    }

    // Light artwork gets a black backdrop, dark artwork a white one
    void show(int i, Bitmap b) {
        previews[i].setImageBitmap(b);
        hints[i].setVisibility(b == null ? View.VISIBLE : View.GONE);
        int bg = bgColor;
        if (b != null) {
            long sum = 0, weight = 0;
            for (int y = 0; y < b.getHeight(); y += 4) for (int x = 0; x < b.getWidth(); x += 4) {
                int c = b.getPixel(x, y), a = Color.alpha(c);
                sum += (long) a * (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10;
                weight += a;
            }
            bg = weight > 0 && sum / weight > 127 ? Color.BLACK : Color.WHITE;
        }
        GradientDrawable g = round(bg, 16); g.setStroke(dp(1), 0x33888888);
        previews[i].setBackground(g);
    }

    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        if (request == 10) { exportTo(data.getData()); return; }
        if (request == 11) { importFrom(data.getData()); return; }
        try {
            Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(data.getData())) { b = BitmapFactory.decodeStream(in); }
            float scale = 192f / Math.max(b.getWidth(), b.getHeight()), w = b.getWidth() * scale, h = b.getHeight() * scale;
            Bitmap square = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
            new Canvas(square).drawBitmap(b, null, new RectF((192 - w) / 2, (192 - h) / 2, (192 + w) / 2, (192 + h) / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            square.compress(Bitmap.CompressFormat.PNG, 100, out);
            show(request - 1, square);
            su("settings put global " + KEYS[request - 1] + " '" + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP) + "'", null);
        } catch (Exception e) { toast("Couldn't read that image."); }
    }

    void builtIn() {
        StringBuilder cmd = new StringBuilder();
        try {
            for (int i = 0; i < 4; i++) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = getAssets().open(FILES[i])) {
                    byte[] buf = new byte[4096];
                    for (int n; (n = in.read(buf)) > 0;) out.write(buf, 0, n);
                }
                byte[] d = out.toByteArray();
                show(i, BitmapFactory.decodeByteArray(d, 0, d.length));
                cmd.append("settings put global ").append(KEYS[i]).append(" '").append(Base64.encodeToString(d, Base64.NO_WRAP)).append("'; ");
            }
            su(cmd.toString(), null);
        } catch (Exception e) { toast("Couldn't load the built-in icons."); }
    }

    Button button(String label, boolean filled, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label); b.setAllCaps(false); b.setStateListAnimator(null);
        b.setTextColor(filled ? onAccent : accent);
        GradientDrawable g = round(filled ? accent : Color.TRANSPARENT, 28);
        if (!filled) g.setStroke(dp(2), accent);
        b.setBackground(g);
        b.setOnClickListener(l);
        return b;
    }

    void su(final String cmd, final Runnable then) {
        new Thread(new Runnable() { public void run() {
            boolean ok;
            try { ok = new ProcessBuilder("su", "-c", cmd).start().waitFor() == 0; }
            catch (Exception e) { ok = false; }
            final boolean success = ok;
            runOnUiThread(new Runnable() { public void run() {
                if (!success) toast("Failed. Allow root access for Hyper Companion.");
                else if (then != null) then.run();
            }});
        }}).start();
    }
}
