package org.mihrab.app;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Offline Quran text, read from assets/quran/part-NN.json.
 *
 * The text is the Uthmani edition (quran-uthmani) with the basmala removed from the
 * first ayah of each surah and recorded as a per-surah flag, so no ayah is altered.
 * Nothing here edits Quranic text: it only reads what ships in the assets.
 */
final class QuranText {
    private static final String DIR = "quran/";
    private static final HashMap<Integer, String[]> cache = new HashMap<>();
    private static int[][] ranges; // {part, from, to}

    private QuranText() {}

    /** Ayahs of one surah, 1-based by index in the returned array. */
    static String[] surah(Context context, int surah) throws IOException, JSONException {
        String[] hit = cache.get(surah);
        if (hit != null) return hit;
        int part = partOf(context, surah);
        JSONArray surahs = new JSONObject(read(context, DIR + String.format(Locale.US, "part-%02d.json", part)))
                .getJSONArray("surahs");
        for (int i = 0; i < surahs.length(); i++) {
            JSONObject s = surahs.getJSONObject(i);
            JSONArray ayahs = s.getJSONArray("ayahs");
            String[] texts = new String[ayahs.length()];
            for (int j = 0; j < ayahs.length(); j++) texts[j] = ayahs.getString(j);
            cache.put(s.getInt("n"), texts);
        }
        hit = cache.get(surah);
        if (hit == null) throw new IOException("surah missing from assets: " + surah);
        return hit;
    }

    /** The surah's name as the bundled text gives it. */
    static String nameOf(Context context, int surah) {
        try {
            JSONArray all = new JSONArray(read(context, "surahs.json"));
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                if (o.getInt("n") == surah) return o.getString("name");
            }
        } catch (Exception ignored) {
        }
        return "سورة " + surah;
    }

    /** Whether the surah carries a basmala rendered separately from ayah 1. */
    static boolean hasBasmala(Context context, int surah) {
        try {
            int part = partOf(context, surah);
            JSONArray surahs = new JSONObject(read(context, DIR + String.format(Locale.US, "part-%02d.json", part)))
                    .getJSONArray("surahs");
            for (int i = 0; i < surahs.length(); i++) {
                JSONObject s = surahs.getJSONObject(i);
                if (s.getInt("n") == surah) return s.optBoolean("basmala", false);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static int partOf(Context context, int surah) throws IOException, JSONException {
        if (ranges == null) {
            JSONArray parts = new JSONObject(read(context, DIR + "index.json")).getJSONArray("parts");
            ranges = new int[parts.length()][];
            for (int i = 0; i < parts.length(); i++) {
                JSONObject p = parts.getJSONObject(i);
                ranges[i] = new int[]{p.getInt("part"), p.getInt("from"), p.getInt("to")};
            }
        }
        for (int[] r : ranges) if (surah >= r[1] && surah <= r[2]) return r[0];
        throw new IOException("no part holds surah " + surah);
    }

    private static String read(Context context, String path) throws IOException {
        try (InputStream in = context.getAssets().open(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
