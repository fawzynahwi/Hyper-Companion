package dev.qsred;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.ArrayList;
import java.util.HashMap;

/** Splits a category into sub-categories switched by a segmented control. */
final class Fold {
    private static final HashMap<String, Integer> chosen = new HashMap<String, Integer>();

    private static String shorten(String s) {
        if (s.equals("Large tile icons")) return "Tile icons";
        if (s.equals("Status bar height")) return "Height";
        if (s.equals("Clock and icons")) return "Clock";
        if (s.equals("Battery icon")) return "Battery";
        if (s.equals("Recents bend")) return "Recents";
        if (s.equals("Volume key shortcuts")) return "Volume keys";
        if (s.equals("Color")) return "Accent";
        return s;
    }

    static void apply(final Main m, LinearLayout page) {
        style(m, page);
        View[] kids = new View[page.getChildCount()];
        for (int i = 0; i < kids.length; i++) kids[i] = page.getChildAt(i);
        page.removeAllViews();
        ArrayList<String> names = new ArrayList<String>();
        final ArrayList<LinearLayout> bodies = new ArrayList<LinearLayout>();
        for (View k : kids) {
            if ("sec".equals(k.getTag())) {
                names.add(((TextView) k).getText().toString());
                bodies.add(m.box(LinearLayout.VERTICAL));
            } else if (bodies.isEmpty()) page.addView(k);
            else bodies.get(bodies.size() - 1).addView(k);
        }
        if (names.isEmpty()) return;
        final Dock bar = new Dock(m, m.accent);
        bar.setBackground(m.round(m.cardColor, 26));
        bar.setPadding(m.dp(4), m.dp(4), m.dp(4), m.dp(4));
        m.add(page, bar, -1, -2, 0);
        final String key = names.get(0);
        final TextView[] chips = new TextView[names.size()];
        for (int i = 0; i < names.size(); i++) {
            final int n = i;
            TextView c = m.text(shorten(names.get(i)), 14, m.dimColor, true);
            c.setGravity(Gravity.CENTER);
            c.setSingleLine(true);
            chips[i] = c;
            bar.addView(c, new LinearLayout.LayoutParams(0, m.dp(42), 1));
            page.addView(bodies.get(i), new LinearLayout.LayoutParams(-1, -2));
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                Integer was = chosen.get(key);
                int old = was == null ? 0 : was;
                if (old == n) return;
                chosen.put(key, n);
                show(m, bar, chips, bodies, n);
                LinearLayout b = bodies.get(n);
                b.setAlpha(0);
                b.setTranslationX(m.dp(n > old ? 70 : -70));
                b.animate().alpha(1).translationX(0).setDuration(340).setInterpolator(new DecelerateInterpolator(2.5f)).start();
            }});
        }
        Integer saved = chosen.get(key);
        show(m, bar, chips, bodies, saved == null ? 0 : saved);
    }

    private static void show(Main m, Dock bar, TextView[] chips, ArrayList<LinearLayout> bodies, int n) {
        for (int i = 0; i < chips.length; i++) {
            chips[i].setTextColor(i == n ? m.onAccent : m.dimColor);
            bodies.get(i).setVisibility(i == n ? View.VISIBLE : View.GONE);
        }
        bar.move(n);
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
