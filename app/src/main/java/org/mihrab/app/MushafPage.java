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
    private static Typeface harmattan;
    private static Typeface amiri;
    private static android.graphics.Bitmap frameBmp;
    private static android.graphics.Bitmap bannerBmp;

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
    private final ArrayList<boolean[]> inPassage = new ArrayList<>();
    private final Paint faint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean anyOutside = false;
    private final int pSurah, pFrom, pTo;
    private final ArrayList<String> headNames = new ArrayList<>();
    private final HashSet<String> emptyAyahs = new HashSet<>();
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

    private static Typeface harmattanFont(Context context) {
        if (harmattan == null) {
            try { harmattan = Typeface.createFromAsset(context.getAssets(), "mushaf/Harmattan.ttf"); }
            catch (Exception e) { harmattan = Typeface.SANS_SERIF; }
        }
        return harmattan;
    }

    private static Typeface amiriFont(Context context) {
        if (amiri == null) {
            try { amiri = Typeface.createFromAsset(context.getAssets(), "mushaf/AmiriQuran.ttf"); }
            catch (Exception e) { amiri = Typeface.SANS_SERIF; }
        }
        return amiri;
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

    private static android.graphics.Bitmap bitmap(Context context, String path) {
        try (InputStream in = context.getAssets().open(path)) {
            return android.graphics.BitmapFactory.decodeStream(in);
        } catch (Exception e) {
            return null;
        }
    }

    private static JSONObject fixTable(Context context) {
        try (InputStream in = context.getAssets().open("mushaf/glyph-fix.json")) {
            return new JSONObject(readAll(in));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    MushafPage(Context context, int page, int inkColor, int accent, int dimColor, int pSurah, int pFrom, int pTo) {
        super(context);
        this.page = page;
        this.pSurah = pSurah; this.pFrom = pFrom; this.pTo = pTo;
        faint.setColor(dimColor);
        this.s = 1f;
        Typeface pageType = pageFont(context, page);
        if (pageType == null) pageType = Typeface.SERIF;
        body.setTypeface(pageType);
        bs.setTypeface(bsmlFont(context));
        digits.setTypeface(bsmlFont(context));
        ui.setTypeface(Typeface.SANS_SERIF);
        ink.setColor(inkColor);
        setBackgroundColor(Color.TRANSPARENT);
        if (frameBmp == null) frameBmp = bitmap(context, "mushaf/frame.png");
        if (bannerBmp == null) bannerBmp = bitmap(context, "mushaf/banner.png");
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
                inPassage.add(new boolean[0]);
                continue;
            }
            if ("b".equals(kind)) {
                kinds.add(2);
                centred.add(true);
                lines.add(new String[0]);
                inPassage.add(new boolean[0]);
                headNames.add("");
                continue;
            }
            kinds.add(0);
            centred.add(entry.optInt(2, 0) == 1);   // the flag is a JSON number, not a boolean
            headNames.add("");
            emptyAyahs.clear();
            JSONArray allSpans = entry.optJSONArray(3);
            if (allSpans != null) {
                for (int j = 0; j < allSpans.length(); j++) {
                    JSONArray sp = allSpans.optJSONArray(j);
                    if (sp != null && sp.length() >= 4 && sp.optInt(2) == sp.optInt(3)) {
                        emptyAyahs.add(sp.optInt(0) + ":" + sp.optInt(1));
                    }
                }
            }
            ArrayList<String> segs = new ArrayList<>();
            ArrayList<Boolean> mine = new ArrayList<>();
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
                        boolean inside = pSurah > 0 && surah == pSurah && ayah >= pFrom && ayah <= pTo;
                        mine.add(inside);
                        if (pSurah > 0 && !inside) anyOutside = true;
                    }
                    boolean opensNextLine = from == to;
                    if (to == words.size() && (opensNextLine || !emptyAyahs.contains(surah + ":" + ayah))) {
                        segs.add(String.valueOf((char) cursor++));
                        boolean insideMark = pSurah > 0 && surah == pSurah && ayah >= pFrom && ayah <= pTo;
                        mine.add(insideMark);
                        if (pSurah > 0 && !insideMark) anyOutside = true;
                    }
                }
            }
            lines.add(segs.toArray(new String[0]));
            boolean[] flags = new boolean[mine.size()];
            for (int q = 0; q < flags.length; q++) flags[q] = mine.get(q);
            inPassage.add(flags);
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
        if (frameBmp != null) {
            c.drawBitmap(frameBmp, null, new RectF(0, 0, w, h), null);
        } else {
            fill.setColor(PAPER);
            c.drawRect(0, 0, w, h, fill);
        }
        ui.setColor(INK);
        // .ph { top: .3%; height: 4%; left: 4%; right: 4%; align-items: center }, font 3.1cqw, .bf 4.6cqw
        ui.setTextSize(21.7f * u);
        // .ph is a row-reverse in an RTL page: the juz sits at the right edge, the surah name at the left
        String juzText = "الجزء " + digits(juzOf(page));
        c.drawText(juzText, w - 28 * u - ui.measureText(juzText), 23 * u, ui);
        if (surahEnding > 0) {
            bs.setColor(INK);
            bs.setTextSize(32 * u);
            String code = String.valueOf((char) (surahEnding <= 37 ? 0xfb8c + surahEnding : 0xfbd3 + surahEnding - 38));
            c.drawText(code, 28 * u, 23 * u, bs);
        }
        float left = 56 * u, right = w - 56 * u;
        float lineH = 55.7f * u;
        float y = 85 * u;
        if (lines.size() < 15) {
            // .pl.few { height: 119.4cqw; justify-content: center } — the banner row is .l.hd (10.4cqw), not a text row
            float content = 0;
            for (int i = 0; i < lines.size(); i++) content += kinds.get(i) == 1 ? 72.8f * u : lineH;
            y = 85 * u + (119.4f * 7f * u - content) / 2f;
        }
        body.setTextSize(35.7f * u);   // .pl.pf { font-size: 5.1cqw }
        for (int i = 0; i < lines.size(); i++) {
            int kind = kinds.get(i);
            if (kind == 1) {
                float bh = 72.8f * u;
                if (bannerBmp != null) c.drawBitmap(bannerBmp, null, new RectF(left, y, right, y + bh), null);
                float sx = (right - left) / 680f, sy = bh / 76f;
                int surahNo = surahNumber(headNames.get(i));
                Paint namePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                namePaint.setTypeface(harmattanFont(getContext()));
                namePaint.setColor(Color.parseColor("#07200F"));
                namePaint.setTextSize(24 * sy);
                namePaint.setTextAlign(Paint.Align.CENTER);
                String nm = headNames.get(i);
                String phrase = nm.replaceAll("[\u064B-\u0652\u0670]", "").startsWith("سورة") ? nm : "سُورَةُ " + nm;
                c.drawText(phrase, left + 340 * sx, y + 44 * sy, namePaint);
                Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                numPaint.setTypeface(amiriFont(getContext()));
                numPaint.setColor(Color.parseColor("#F6E6BB"));
                numPaint.setTextSize(15 * sy);
                numPaint.setTextAlign(Paint.Align.CENTER);
                if (surahNo > 0) {
                    c.drawText(digits(surahNo), left + 112 * sx, y + 36 * sy, numPaint);
                    c.drawText(digits(ayahCount(surahNo)), left + 568 * sx, y + 40 * sy, numPaint);
                }
                y += bh;
                continue;
            }
            if (kind == 2) {
                bs.setColor(INK);
                bs.setTextSize(39.2f * u);
                String g = "\uFB51\uFB52\uFB53";
                c.drawText(g, (left + right) / 2f - bs.measureText(g) / 2f, y + lineH / 2f + 13 * u, bs);
                y += lineH;
                continue;
            }
            String[] segs = lines.get(i);
            if (segs.length == 0) { y += lineH; continue; }
            body.setColor(INK);
            boolean[] flags = inPassage.size() > i ? inPassage.get(i) : new boolean[0];
            boolean dimThisLine = pSurah > 0 && anyOutside && segs.length > 0;
            if (centred.get(i)) {
                float gap = 3.57f * u;   // .1em of the page-font size
                float total = gap * (segs.length - 1);
                for (String g : segs) total += body.measureText(g);
                float x = (left + right) / 2f + total / 2f;
                int n = 0;
                for (String g : segs) {
                    float gw = body.measureText(g);
                    Paint pt = dimThisLine && n < flags.length && !flags[n] ? faint : body;
                    c.drawText(g, x - gw, y + lineH / 2f + 13 * u, pt);
                    x -= gw + gap; n++;
                }
            } else {
                float total = 0;
                for (String g : segs) total += body.measureText(g);
                float gap = segs.length > 1 ? ((right - left) - total) / (segs.length - 1) : 0;
                float x = right;
                int n = 0;
                for (String g : segs) {
                    float gw = body.measureText(g);
                    Paint pt = dimThisLine && n < flags.length && !flags[n] ? faint : body;
                    c.drawText(g, x - gw, y + lineH / 2f + 13 * u, pt);
                    x -= gw + gap; n++;
                }
            }
            y += lineH;
        }
        ui.setColor(INK);
        ui.setTextSize(22.4f * u);   // .pn { font-size: 3.2cqw; top: 96.5% }
        String num = digits(page);
        c.drawText(num, w / 2f - ui.measureText(num) / 2f, 973 * u, ui);
    }

    private int surahNumber(String name) {
        for (int i = 1; i <= 114; i++) if (QuranText.nameOf(getContext(), i).equals(name)) return i;
        return 0;
    }

    private int ayahCount(int surah) {
        try {
            JSONArray all = new JSONArray(readAll(getContext().getAssets().open("surahs.json")));
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                if (o.getInt("n") == surah) return o.getInt("ayahs");
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private String surahGlyph(String name) {
        for (int i = 1; i <= 114; i++) {
            if (QuranText.nameOf(getContext(), i).equals(name)) {
                return String.valueOf((char) (i <= 37 ? 0xfb8c + i : 0xfbd3 + i - 38));
            }
        }
        return name;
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
