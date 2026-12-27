package org.mihrab.app;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Draws one page of the printed Madinah mushaf (1421 AH print, QCF v2).
 *
 * The layout (which word sits on which line) is the QCF v2 page layout; the words
 * themselves are the app's own bundled Uthmani text. The page font is the King Fahd
 * Complex's own page font for that page, unmodified. Nothing here edits Quranic text:
 * it splits the ayah into words and places the same words on the page's lines.
 *
 * If the page fonts or the layout are not in the build, {@link #available} is false and
 * the caller must fall back to the text reader rather than draw a lookalike.
 */
final class MushafPage {
    private static JSONObject pages;
    private static final HashMap<Integer, Typeface> fonts = new HashMap<>();

    private MushafPage() {}

    static boolean available(Context context) {
        try (InputStream in = context.getAssets().open("mushaf/pages.json")) {
            return in != null;
        } catch (Exception e) {
            return false;
        }
    }

    static JSONObject layout(Context context) {
        if (pages == null) {
            try (InputStream in = context.getAssets().open("mushaf/pages.json")) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) != -1) out.write(b, 0, n);
                pages = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            } catch (Exception e) {
                pages = new JSONObject();
            }
        }
        return pages;
    }

    private static Typeface pageFont(Context context, int page) {
        Typeface cached = fonts.get(page);
        if (cached != null) return cached;
        try {
            Typeface t = Typeface.createFromAsset(context.getAssets(),
                    String.format(Locale.US, "mushaf/p%03d.ttf", page));
            fonts.put(page, t);
            return t;
        } catch (Exception e) {
            return null;
        }
    }

    /** Words of an ayah as the page counts them: a pause or sajda mark joins the word before it,
     *  a quarter mark the word after. Mirrors the reference implementation. */
    static ArrayList<String> layoutWords(String text) {
        ArrayList<String> out = new ArrayList<>();
        String pre = "";
        for (String x : text.trim().split("\\s+")) {
            if (x.isEmpty()) continue;
            if (!out.isEmpty() && out.get(out.size() - 1).equals("إِلْ")) {
                out.set(out.size() - 1, out.get(out.size() - 1) + " " + x);
            } else if (x.matches(".*[\\u0621-\\u064a\\u0671].*")) {
                out.add(pre + x);
                pre = "";
            } else if (!out.isEmpty()) {
                out.set(out.size() - 1, out.get(out.size() - 1) + " " + x);
            } else {
                pre = x + " ";
            }
        }
        return out;
    }

    /** The page font numbers its glyphs from U+FC41 in reading order: one per word, one per pause sign
     *  written apart from its word, one per ayah end marker. A word's glyph is counted from the page's
     *  own lines, not looked up in a table. */
    static String[] lineGlyphs(Context context, int page, JSONArray line, JSONObject fix, int[] cursor) {
        ArrayList<String> parts = new ArrayList<>();
        JSONArray spans = line.optJSONArray(3);
        if (spans == null) return new String[0];
        for (int i = 0; i < spans.length(); i++) {
            JSONArray span = spans.optJSONArray(i);
            if (span == null || span.length() < 4) continue;
            int surah = span.optInt(0), ayah = span.optInt(1), from = span.optInt(2), to = span.optInt(3);
            int marker = span.length() > 4 ? span.optInt(4) : 0;
            ArrayList<String> words;
            try {
                words = layoutWords(QuranText.surah(context, surah)[ayah - 1]);
            } catch (Exception e) {
                continue;
            }
            for (int k = Math.max(0, from); k < Math.min(to, words.size()); k++) {
                int count = words.get(k).split(" ").length + fix.optInt(surah + ":" + ayah + ":" + k, 0);
                StringBuilder codes = new StringBuilder();
                for (int c = 0; c < count; c++) codes.append((char) (cursor[0]++));
                parts.add(codes.toString());
            }
            if (to == words.size() && marker != 0) parts.add(String.valueOf((char) (cursor[0]++)));
        }
        return parts.toArray(new String[0]);
    }

    private static JSONObject fixTable(Context context) {
        try (InputStream in = context.getAssets().open("mushaf/glyph-fix.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) != -1) out.write(b, 0, n);
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    /** Builds the page view, or returns null when this build has no page assets. */
    static View build(Context context, int page, int paper, int ink, int muted, int accent, int line,
                      float density, Runnable onBack, Runnable onText) {
        if (!available(context)) return null;
        Typeface font = pageFont(context, page);
        if (font == null) return null;

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(paper);
        root.setPadding(dp(density, 14), dp(density, 10), dp(density, 14), dp(density, 14));

        TextView head = new TextView(context);
        head.setText("صفحة " + digits(page));
        head.setTextSize(13);
        head.setTextColor(muted);
        head.setGravity(Gravity.CENTER);
        root.addView(head);

        LinearLayout paperBox = new LinearLayout(context);
        paperBox.setOrientation(LinearLayout.VERTICAL);
        paperBox.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        paperBox.setPadding(dp(density, 10), dp(density, 8), dp(density, 10), dp(density, 8));
        LinearLayout.LayoutParams boxParams =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(paperBox, boxParams);

        JSONArray lines = layout(context).optJSONArray(String.valueOf(page));
        if (lines == null) return null;

        JSONObject fix = fixTable(context);
        int[] cursor = new int[]{0xFC41};
        for (int i = 0; i < lines.length(); i++) {
            JSONArray entry = lines.optJSONArray(i);
            if (entry == null || entry.length() == 0) continue;
            String kind = entry.optString(0, "t");
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams rowParams =
                    new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
            paperBox.addView(row, rowParams);

            if ("h".equals(kind)) {
                int surah = entry.optInt(1, 0);
                TextView name = new TextView(context);
                name.setText("سورة " + QuranText.nameOf(context, surah));
                name.setTextSize(15);
                name.setTextColor(accent);
                name.setGravity(Gravity.CENTER);
                name.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                row.addView(name);
                continue;
            }
            if ("b".equals(kind)) {
                TextView basmala = new TextView(context);
                basmala.setText("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ");
                basmala.setTextSize(15);
                basmala.setTextColor(ink);
                basmala.setGravity(Gravity.CENTER);
                row.addView(basmala);
                continue;
            }

            String[] glyphs = lineGlyphs(context, page, entry, fix, cursor);
            if (glyphs.length == 0) continue;
            StringBuilder joined = new StringBuilder();
            for (String g : glyphs) {
                if (joined.length() > 0) joined.append(' ');
                joined.append(g);
            }
            TextView text = new TextView(context);
            text.setText(joined.toString());
            text.setTypeface(font);
            text.setTextSize(19);
            text.setTextColor(ink);
            text.setGravity(Gravity.CENTER);
            text.setSingleLine(true);
            row.addView(text);
        }

        TextView foot = new TextView(context);
        foot.setText("صفحة المصحف · خطوط صفحات مصحف المدينة من مجمع الملك فهد لطباعة المصحف الشريف، غير معدَّلة.");
        foot.setTextSize(10);
        foot.setTextColor(muted);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(density, 4), 0, 0);
        root.addView(foot);
        return root;
    }

    static String digits(int n) {
        String s = Integer.toString(n);
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append((char) ('٠' + c - '0'));
        return b.toString();
    }

    private static int dp(float density, int value) {
        return Math.round(value * density);
    }
}
