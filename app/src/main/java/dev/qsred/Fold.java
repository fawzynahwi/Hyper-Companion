package dev.qsred;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.content.res.ColorStateList;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.ArrayList;

/** Each tab is a list of sub-categories; tapping a row opens its own screen. */
final class Fold {
    private static String open;
    private static Runnable back;

    static boolean back() {
        if (back == null) return false;
        back.run();
        return true;
    }
    static void reset() { if (back != null) back.run(); }

    static void apply(final Main m, final LinearLayout page) {
        style(m, page);
        ArrayList<View> loose = new ArrayList<View>();
        ArrayList<String> names = new ArrayList<String>();
        ArrayList<LinearLayout> bodies = new ArrayList<LinearLayout>();
        LinearLayout body = null;
        View[] kids = new View[page.getChildCount()];
        for (int i = 0; i < kids.length; i++) kids[i] = page.getChildAt(i);
        page.removeAllViews();
        for (View k : kids) {
            if ("sec".equals(k.getTag())) {
                names.add(((TextView) k).getText().toString());
                bodies.add(body = m.box(LinearLayout.VERTICAL));
            } else if (body == null) loose.add(k);
            else body.addView(k);
        }
        for (View v : loose) page.addView(v);
        if (names.size() < 2) {                       // nothing to nest
            for (LinearLayout b : bodies) page.addView(b);
            return;
        }
        final LinearLayout hub = m.box(LinearLayout.VERTICAL);
        page.addView(hub);
        hub.setBackground(m.round(m.cardColor, 24));
        hub.setClipToOutline(true);
        for (int i = 0; i < names.size(); i++) {
            final String name = names.get(i);
            final LinearLayout detail = m.box(LinearLayout.VERTICAL);
            TextView up = m.text("\u2039   " + name, 22, m.fgColor, true);
            up.setPadding(m.dp(6), m.dp(14), 0, m.dp(8));
            detail.addView(up);
            detail.addView(bodies.get(i));
            detail.setVisibility(View.GONE);
            page.addView(detail);

            if (i > 0) {
                View line = new View(m);
                line.setBackgroundColor((m.fgColor & 0xFFFFFF) | 0x12000000);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 1);
                lp.leftMargin = m.dp(70);
                hub.addView(line, lp);
            }
            View tile = row(m, name, bodies.get(i));
            hub.addView(tile, new LinearLayout.LayoutParams(-1, -2));
            final Runnable close = new Runnable() { public void run() {
                back = null; open = null;
                detail.setVisibility(View.GONE);
                hub.setVisibility(View.VISIBLE);
                enter(hub, -m.dp(60));
            }};
            final Runnable show = new Runnable() { public void run() {
                back = close; open = name;
                hub.setVisibility(View.GONE);
                detail.setVisibility(View.VISIBLE);
                enter(detail, m.dp(90));
                m.scroll.scrollTo(0, 0);
            }};
            tile.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { show.run(); }});
            up.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { close.run(); }});
            if (name.equals(open)) { back = close; hub.setVisibility(View.GONE); detail.setVisibility(View.VISIBLE); }
        }
    }

    private static View row(Main m, String name, View body) {
        LinearLayout r = m.box(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(m.dp(16), m.dp(16), m.dp(18), m.dp(16));
        r.setBackground(m.press(new GradientDrawable()));
        TextView chip = m.text(name.substring(0, 1), 17, m.accent, true);
        chip.setGravity(Gravity.CENTER);
        chip.setBackground(m.round((m.accent & 0xFFFFFF) | 0x1C000000, 14));
        r.addView(chip, new LinearLayout.LayoutParams(m.dp(40), m.dp(40)));
        LinearLayout words = m.box(LinearLayout.VERTICAL);
        words.setPadding(m.dp(14), 0, m.dp(8), 0);
        words.addView(m.text(name, 17, m.fgColor, true));
        ArrayList<String> found = new ArrayList<String>();
        labels(body, found);
        if (!found.isEmpty()) {
            TextView about = m.text(android.text.TextUtils.join(" \u00B7 ", found), 13, m.dimColor, false);
            about.setSingleLine(true);
            about.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(about);
        }
        r.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(m.text("\u203A", 24, m.dimColor, false));
        return r;
    }

    private static void labels(View v, ArrayList<String> out) {
        if (out.size() >= 3) return;
        if (v instanceof TextView) {
            String s = ((TextView) v).getText().toString().trim();
            if (s.length() > 2 && s.length() < 24 && !s.startsWith("#")) out.add(s);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) labels(g.getChildAt(i), out);
        }
    }

    private static void enter(ViewGroup g, int from) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            v.animate().cancel();
            v.setAlpha(0); v.setTranslationX(from); 
            v.animate().alpha(1).translationX(0).setStartDelay(i * 55L).setDuration(460)
                .setInterpolator(new DecelerateInterpolator(2.5f)).start();
        }
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
            (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
            (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    /** Chunky gradient sliders, accent switches and soft card shadows. */
    private static void style(Main m, View v) {
        if (v instanceof SeekBar) {
            SeekBar s = (SeekBar) v;
            GradientDrawable track = m.round((m.accent & 0xFFFFFF) | 0x26000000, 12);
            GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{mix(m.accent, Color.BLACK, 0.3f), m.accent});
            fill.setCornerRadius(m.dp(12));
            LayerDrawable l = new LayerDrawable(new Drawable[]{track, new ClipDrawable(fill, Gravity.LEFT, ClipDrawable.HORIZONTAL)});
            l.setId(0, android.R.id.background);
            l.setId(1, android.R.id.progress);
            for (int i = 0; i < 2; i++) { l.setLayerHeight(i, m.dp(14)); l.setLayerGravity(i, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL); }
            int level = s.getProgress();
            s.setProgressTintList(null); s.setProgressBackgroundTintList(null); s.setThumbTintList(null);
            s.setProgressDrawable(l);
            s.setProgress(0); s.setProgress(level);
            GradientDrawable thumb = m.round(Color.WHITE, 8);
            thumb.setSize(m.dp(12), m.dp(28));
            thumb.setStroke(m.dp(2), m.accent);
            s.setThumb(thumb);
            s.setSplitTrack(false);
        } else if (v instanceof Switch) {
            Switch s = (Switch) v;
            int[][] states = {{android.R.attr.state_checked}, {}};
            s.setThumbTintList(new ColorStateList(states, new int[]{m.accent, 0xFFB8B8C0}));
            s.setTrackTintList(new ColorStateList(states, new int[]{m.accent, m.dimColor}));
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) style(m, g.getChildAt(i));
        }
    }
}
