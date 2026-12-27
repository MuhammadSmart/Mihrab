package org.mihrab.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * One page of the printed Madinah mushaf (1421 AH print, QCF v2), drawn on a canvas:
 * the page frame with its ornament bands and corner cartouches, the header cartouches,
 * the surah banner, the basmala row, justified lines in the page's own font, and the
 * page number in the print's place.
 *
 * Layout: which word sits on which line, from the QCF v2 page layout. Words: the app's
 * own bundled Uthmani text. Page font: the King Fahd Complex's own, unmodified. Each page
 * font numbers its glyphs from U+FC41 in reading order, so a word's glyph is counted from
 * the page's own lines rather than looked up in a word table.
 */
final class MushafPage extends View {
    private static final int CREAM = Color.parseColor("#CDE8C0");
    private static final int GREEN = Color.parseColor("#2E8B3D");
    private static final int DARK = Color.parseColor("#1B4D2B");
    private static final int INK = Color.parseColor("#14170F");
    private static final int PINK = Color.parseColor("#F093BC");
    private static final int PAPER = Color.WHITE;
    private static final int[] JUZ = {1, 22, 42, 62, 82, 102, 122, 142, 162, 182, 202, 222, 242, 262,
            282, 302, 322, 342, 362, 382, 402, 422, 442, 462, 482, 502, 522, 542, 562, 582, 602};

    private static JSONObject pages;
    private static final HashMap<Integer, Typeface> pageFonts = new HashMap<>();
    private static Typeface bsml;

    private final int page;
    private final float s;          // one print unit (700 wide paper) in pixels
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ui = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bs = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint digits = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ArrayList<String[]> lines = new ArrayList<>();
    private final ArrayList<Integer> kinds = new ArrayList<>();
    private final ArrayList<Boolean> centred = new ArrayList<>();
    private final ArrayList<String> headNames = new ArrayList<>();
    private int surahEnding;

    static boolean available(Context context) {
        try (InputStream in = context.getAssets().open("mushaf/pages.json")) {
            return in != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static JSONObject layout(Context context) {
        if (pages == null) {
            try (InputStream in = context.getAssets().open("mushaf/pages.json")) {
                pages = new JSONObject(readAll(in));
            } catch (Exception e) {
                pages = new JSONObject();
            }
        }
        return pages;
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) != -1) out.write(b, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static Typeface pageFont(Context context, int page) {
        Typeface cached = pageFonts.get(page);
        if (cached != null) return cached;
        try {
            Typeface t = Typeface.createFromAsset(context.getAssets(), String.format(Locale.US, "mushaf/p%03d.ttf", page));
            pageFonts.put(page, t);
            return t;
        } catch (Exception e) {
            return null;
        }
    }

    private static Typeface bsmlFont(Context context) {
        if (bsml == null) {
            try {
                bsml = Typeface.createFromAsset(context.getAssets(), "mushaf/QPC2BSML.ttf");
            } catch (Exception e) {
                bsml = Typeface.SANS_SERIF;
            }
        }
        return bsml;
    }

    /** Words of an ayah as the page counts them. */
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

    private static JSONObject fixTable(Context context) {
        try (InputStream in = context.getAssets().open("mushaf/glyph-fix.json")) {
            return new JSONObject(readAll(in));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    MushafPage(Context context, int page, int inkColor, int accent) {
        super(context);
        this.page = page;
        this.s = 1f;
        Typeface pageType = pageFont(context, page);
        if (pageType == null) pageType = Typeface.SERIF;
        body.setTypeface(pageType);
        bs.setTypeface(bsmlFont(context));
        digits.setTypeface(bsmlFont(context));
        ui.setTypeface(Typeface.SANS_SERIF);
        ink.setColor(inkColor);
        setBackgroundColor(Color.TRANSPARENT);
        build(context, accent);
    }

    private void build(Context context, int accent) {
        JSONObject fix = fixTable(context);
        int cursor = 0xFC41;
        JSONArray all = layout(context).optJSONArray(String.valueOf(page));
        if (all == null) return;
        for (int i = 0; i < all.length(); i++) {
            JSONArray entry = all.optJSONArray(i);
            if (entry == null || entry.length() == 0) continue;
            String kind = entry.optString(0, "t");
            if ("h".equals(kind)) {
                kinds.add(1);
                headNames.add(QuranText.nameOf(context, entry.optInt(1, 0)));
                centred.add(true);
                lines.add(new String[0]);
                continue;
            }
            if ("b".equals(kind)) {
                kinds.add(2);
                centred.add(true);
                lines.add(new String[0]);
                headNames.add("");
                continue;
            }
            kinds.add(0);
            centred.add(entry.optBoolean(2, false));
            headNames.add("");
            ArrayList<String> segs = new ArrayList<>();
            JSONArray spans = entry.optJSONArray(3);
            if (spans != null) {
                for (int j = 0; j < spans.length(); j++) {
                    JSONArray span = spans.optJSONArray(j);
                    if (span == null || span.length() < 4) continue;
                    int surah = span.optInt(0), ayah = span.optInt(1), from = span.optInt(2), to = span.optInt(3);
                    int marker = span.length() > 4 ? span.optInt(4) : 0;
                    surahEnding = surah;
                    ArrayList<String> words;
                    try {
                        words = layoutWords(QuranText.surah(context, surah)[ayah - 1]);
                    } catch (Exception e) {
                        continue;
                    }
                    for (int k = Math.max(0, from); k < Math.min(to, words.size()); k++) {
                        int count = words.get(k).split(" ").length + fix.optInt(surah + ":" + ayah + ":" + k, 0);
                        StringBuilder codes = new StringBuilder();
                        for (int c = 0; c < count; c++) codes.append((char) cursor++);
                        segs.add(codes.toString());
                    }
                    if (to == words.size() && marker != 0) segs.add(String.valueOf((char) cursor++));
                }
            }
            lines.add(segs.toArray(new String[0]));
        }
    }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        if (w == 0) w = 700;
        int h = Math.round(w * 10f / 7f);
        setMeasuredDimension(w, h);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float u = w / 700f;                 // one print unit
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);

        // the paper and the stacked-sheet shadow of the binding
        fill.setColor(Color.parseColor("#A7A89E"));
        c.drawRect(w - 6 * u, 4 * u, w, h, fill);
        fill.setColor(Color.parseColor("#F4F3EC"));
        c.drawRect(w - 8 * u, 2 * u, w - 2 * u, h - 2 * u, fill);
        fill.setColor(PAPER);
        c.drawRect(0, 0, w - 8 * u, h - 6 * u, fill);

        // ornament bands
        band(c, 10 * u, 44 * u, w - 10 * u, 78 * u, true, u);
        band(c, 10 * u, h - 70 * u, w - 10 * u, h - 36 * u, true, u);
        band(c, 10 * u, 44 * u, 44 * u, h - 36 * u, false, u);
        band(c, w - 44 * u, 44 * u, w - 10 * u, h - 36 * u, false, u);
        corner(c, 10 * u, 44 * u, 1, 1, u);
        corner(c, w - 49 * u, 44 * u, -1, 1, u);
        corner(c, w - 49 * u, h - 70 * u, -1, -1, u);
        corner(c, 10 * u, h - 70 * u, 1, -1, u);

        // inner double rule
        stroke.setColor(DARK);
        stroke.setStrokeWidth(Math.max(2f, 2.5f * u));
        c.drawRect(44 * u, 78 * u, w - 44 * u, h - 78 * u, stroke);
        stroke.setStrokeWidth(Math.max(1f, u));
        c.drawRect(48 * u, 82 * u, w - 52 * u, h - 82 * u, stroke);

        // header cartouches: juz, and the surah the page ends in
        cartouche(c, 50 * u, 46 * u, 180 * u, 30 * u, u);
        ui.setColor(INK);
        ui.setTextSize(17 * u);
        c.drawText("الجزء " + digits(juzOf(page)), 60 * u, 66 * u, ui);
        if (surahEnding > 0) {
            cartouche(c, w - 230 * u, 46 * u, 180 * u, 30 * u, u);
            bs.setColor(INK);
            bs.setTextSize(20 * u);
            String code = String.valueOf((char) (surahEnding <= 37 ? 0xfb8c + surahEnding : 0xfbd3 + surahEnding - 38));
            c.drawText(code, w - 60 * u - bs.measureText(code), 68 * u, bs);
        }

        // the text column
        float left = 56 * u, right = w - 56 * u;
        float lineH = 55.7f * u;
        float y = 85 * u;
        body.setTextSize(27 * u);
        bs.setTextSize(26 * u);
        for (int i = 0; i < lines.size(); i++) {
            int kind = kinds.get(i);
            if (kind == 1) {                       // surah banner
                banner(c, left, y + 4 * u, right, y + 50 * u, headNames.get(i), u);
                y += 62 * u;
                continue;
            }
            if (kind == 2) {                       // basmala row in the Complex's own glyphs
                String g = "\uFB51\uFB52\uFB53";
                bs.setColor(INK);
                c.drawText(g, (left + right) / 2f - bs.measureText(g) / 2f, y + 38 * u, bs);
                y += lineH;
                continue;
            }
            String[] segs = lines.get(i);
            if (segs.length == 0) { y += lineH; continue; }
            body.setColor(INK);
            if (centred.get(i)) {
                StringBuilder sb = new StringBuilder();
                for (String g : segs) { if (sb.length() > 0) sb.append(' '); sb.append(g); }
                float tw = body.measureText(sb.toString());
                c.drawText(sb.toString(), (left + right) / 2f - tw / 2f, y + 40 * u, body);
            } else {
                float total = 0;
                for (String g : segs) total += body.measureText(g);
                float gap = segs.length > 1 ? ((right - left) - total) / (segs.length - 1) : 0;
                float x = right;
                for (String g : segs) {
                    float gw = body.measureText(g);
                    c.drawText(g, x - gw, y + 40 * u, body);
                    x -= gw + gap;
                }
            }
            y += lineH;
        }

        // the page number, in the print's place, in a cartouche
        cartouche(c, w / 2f - 30 * u, h - 70 * u, 60 * u, 32 * u, u);
        digits.setColor(INK);
        digits.setTextSize(17 * u);
        String num = digits(page);
        c.drawText(num, w / 2f - digits.measureText(num) / 2f, h - 47 * u, digits);
    }

    private void band(Canvas c, float x0, float y0, float x1, float y1, boolean horizontal, float u) {
        fill.setColor(CREAM);
        c.drawRect(x0, y0, x1, y1, fill);
        float step = 40 * u;
        fill.setColor(GREEN);
        stroke.setColor(DARK);
        stroke.setStrokeWidth(Math.max(1f, u));
        if (horizontal) {
            for (float x = x0; x + step <= x1 + 1; x += step) {
                RectF r = new RectF(x + 2 * u, y0 + 2 * u, x + step - 2 * u, y1 - 2 * u);
                c.drawArc(r, 180, 180, true, fill);
                c.drawArc(r, 180, 180, false, stroke);
                fill.setColor(PINK);
                c.drawCircle(x + step / 2f, y0 + 11 * u, 3.2f * u, fill);
                fill.setColor(GREEN);
            }
        } else {
            for (float y = y0; y + step <= y1 + 1; y += step) {
                RectF r = new RectF(x0 + 2 * u, y + 2 * u, x1 - 2 * u, y + step - 2 * u);
                c.drawArc(r, 270, 180, true, fill);
                c.drawArc(r, 270, 180, false, stroke);
                fill.setColor(PINK);
                c.drawCircle(x0 + 11 * u, y + step / 2f, 3.2f * u, fill);
                fill.setColor(GREEN);
            }
        }
    }

    private void corner(Canvas c, float x, float y, int sx, int sy, float u) {
        fill.setColor(CREAM);
        c.drawRect(x, y, x + 39 * u * sx, y + 34 * u * sy, fill);
        fill.setColor(GREEN);
        float l = Math.min(x, x + 39 * u * sx), r = Math.max(x, x + 39 * u * sx);
        float t = Math.min(y, y + 34 * u * sy), b = Math.max(y, y + 34 * u * sy);
        c.drawRect(l + 3 * u, t + 3 * u, r - 3 * u, b - 3 * u, fill);
        fill.setColor(PINK);
        c.drawCircle((l + r) / 2f, (t + b) / 2f, 8 * u, fill);
        fill.setColor(CREAM);
        c.drawCircle((l + r) / 2f, (t + b) / 2f, 3.4f * u, fill);
    }

    private void cartouche(Canvas c, float x, float y, float w, float h, float u) {
        fill.setColor(Color.parseColor("#F7FBF4"));
        c.drawRect(x, y, x + w, y + h, fill);
        stroke.setColor(DARK);
        stroke.setStrokeWidth(Math.max(1f, u));
        c.drawRect(x, y, x + w, y + h, stroke);
    }

    private void banner(Canvas c, float x0, float y0, float x1, float y1, String name, float u) {
        fill.setColor(GREEN);
        c.drawRect(x0, y0, x1, y1, fill);
        stroke.setColor(DARK);
        stroke.setStrokeWidth(Math.max(2f, 2 * u));
        c.drawRect(x0, y0, x1, y1, stroke);
        stroke.setColor(Color.parseColor("#F4FBEF"));
        stroke.setStrokeWidth(Math.max(1f, 2 * u));
        c.drawRect(x0 + 6 * u, y0 + 5 * u, x1 - 6 * u, y1 - 5 * u, stroke);
        bs.setColor(INK);
        bs.setTextSize(24 * u);
        int n = 0;
        try {
            JSONArray all = new JSONArray();
            for (int i = 0; i < 114; i++) all.put(i);
        } catch (Exception ignored) {
        }
        for (int i = 1; i <= 114; i++) if (QuranText.nameOf(getContext(), i).equals(name)) { n = i; break; }
        String code = n > 0
                ? String.valueOf((char) (n <= 37 ? 0xfb8c + n : 0xfbd3 + n - 38))
                : name;
        float tw = bs.measureText(code);
        c.drawText(code, (x0 + x1) / 2f - tw / 2f, y1 - 8 * u, bs);
    }

    private static int juzOf(int page) {
        int j = 1;
        for (int i = 0; i < JUZ.length; i++) if (page >= JUZ[i]) j = i + 1;
        return j;
    }

    static String digits(int n) {
        StringBuilder b = new StringBuilder();
        for (char ch : Integer.toString(n).toCharArray()) b.append((char) ('٠' + ch - '0'));
        return b.toString();
    }
}
