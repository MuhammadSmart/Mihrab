package org.mihrab.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Integrity of the bundled Quran data and of the passage index.
 *
 * Reads the asset files from the source tree, so it runs on the JVM with no device,
 * no Android context and no network: if it passes, every passage resolves offline
 * from what the app ships.
 */
public class QuranDataTest {
    private static final File ASSETS = new File("src/main/assets");
    private static final int SURAHS = 114;
    private static final int AYAHS = 6236;

    private static JSONObject json(File f) throws Exception {
        return new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
    }

    private static List<JSONObject> surahs() throws Exception {
        List<JSONObject> out = new ArrayList<>();
        File[] parts = new File(ASSETS, "quran").listFiles((d, n) -> n.matches("part-\\d+\\.json"));
        assertTrue("no bundled quran parts found", parts != null && parts.length > 0);
        Arrays.sort(parts);
        for (File part : parts) {
            JSONArray arr = json(part).getJSONArray("surahs");
            for (int i = 0; i < arr.length(); i++) out.add(arr.getJSONObject(i));
        }
        return out;
    }

    @Test public void everySurahIsBundledOnce() throws Exception {
        List<JSONObject> all = surahs();
        assertEquals(SURAHS, all.size());
        for (int i = 0; i < all.size(); i++) assertEquals(i + 1, all.get(i).getInt("n"));
    }

    @Test public void ayahCountIsComplete() throws Exception {
        int total = 0;
        for (JSONObject s : surahs()) total += s.getJSONArray("ayahs").length();
        assertEquals(AYAHS, total);
    }

    @Test public void noAyahIsEmptyAndNoneStartsWithBasmala() throws Exception {
        for (JSONObject s : surahs()) {
            JSONArray ayahs = s.getJSONArray("ayahs");
            for (int i = 0; i < ayahs.length(); i++) {
                String text = ayahs.getString(i);
                assertFalse("empty ayah in surah " + s.getInt("n"), text.trim().isEmpty());
                if (i == 0 && s.getInt("n") != 1) {
                    assertFalse("basmala left inside ayah 1 of surah " + s.getInt("n"),
                            text.contains("بِسْمِ ٱللَّهِ"));
                }
            }
        }
    }

    @Test public void basmalaFlagMatchesTheData() throws Exception {
        for (JSONObject s : surahs()) {
            int n = s.getInt("n");
            boolean expected = n != 1 && n != 9;
            assertEquals("basmala flag for surah " + n, expected, s.optBoolean("basmala", false));
        }
    }

    @Test public void everyPassageResolvesOffline() throws Exception {
        List<JSONObject> all = surahs();
        JSONArray passages = new JSONArray(new String(
                Files.readAllBytes(new File(ASSETS, "passages.json").toPath()), StandardCharsets.UTF_8));
        assertTrue("no passages", passages.length() > 0);
        for (int i = 0; i < passages.length(); i++) {
            JSONObject p = passages.getJSONObject(i);
            int surah = p.getInt("surah");
            int from = p.getInt("start");
            int to = p.getInt("end");
            assertTrue("surah out of range: " + surah, surah >= 1 && surah <= SURAHS);
            JSONArray ayahs = all.get(surah - 1).getJSONArray("ayahs");
            assertTrue("start after end in passage " + i, from >= 1 && from <= to);
            assertTrue("end past surah " + surah + ": " + to, to <= ayahs.length());
            for (int a = from; a <= to; a++) {
                assertFalse("empty ayah " + surah + ":" + a, ayahs.getString(a - 1).trim().isEmpty());
            }
            assertFalse("passage still carries inline text: " + i, p.has("localText"));
        }
    }

    @Test public void passagesDoNotOverlapWithinASurah() throws Exception {
        JSONArray passages = new JSONArray(new String(
                Files.readAllBytes(new File(ASSETS, "passages.json").toPath()), StandardCharsets.UTF_8));
        List<int[]> ranges = new ArrayList<>();
        for (int i = 0; i < passages.length(); i++) {
            JSONObject p = passages.getJSONObject(i);
            ranges.add(new int[]{p.getInt("surah"), p.getInt("start"), p.getInt("end")});
        }
        ranges.sort((a, b) -> a[0] != b[0] ? a[0] - b[0] : a[1] - b[1]);
        for (int i = 1; i < ranges.size(); i++) {
            int[] prev = ranges.get(i - 1), cur = ranges.get(i);
            if (prev[0] == cur[0]) assertTrue("overlapping passages in surah " + cur[0], cur[1] > prev[2]);
        }
    }

    @Test public void surahIndexCoversEverySurahWithItsAyahCount() throws Exception {
        JSONArray all = new JSONArray(new String(
                Files.readAllBytes(new File(ASSETS, "surahs.json").toPath()), StandardCharsets.UTF_8));
        assertEquals(SURAHS, all.length());
        int total = 0;
        for (int i = 0; i < all.length(); i++) {
            JSONObject s = all.getJSONObject(i);
            assertEquals(i + 1, s.getInt("n"));
            assertFalse("empty surah name " + s.getInt("n"), s.getString("name").trim().isEmpty());
            assertTrue("surah " + s.getInt("n") + " has no ayat", s.getInt("ayahs") > 0);
            total += s.getInt("ayahs");
        }
        assertEquals(AYAHS, total);
    }
}
