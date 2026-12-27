# The printed Mushaf page

Tapping a passage opens its page of the printed Madinah mushaf (1421 AH print, QCF v2), drawn from the page's own layout and its own page font.

## Where each piece comes from

- **Layout** — which word sits on which line: `mushaf/pages.json`, from [zonetecde/mushaf-layout](https://github.com/zonetecde/mushaf-layout) (commit `d826d1b`, `mushaf/QPC2`), which takes Quran.com's page and line numbers for the QCF v2 mushaf. Only word positions come from it. Verified: 957 word spans across the 41 pages the index touches, and every span falls inside its ayah's word count in the bundled text.
- **Text** — the app's own bundled Uthmani text (see `docs/QURAN_DATA.md`). No page images are used, and no Quranic text is edited to fit the page: the same words are placed on the page's lines.
- **Fonts** — the King Fahd Glorious Quran Printing Complex's QCF v2 page fonts, one per page, plus `QPC2BSML.ttf` for surah names and the basmala. Taken unmodified from zonetecde/mushaf-layout (`fonts/QPC2`), which took them from Quran.com. Each page font numbers its glyphs from U+FC41 in reading order: one per word, one per pause sign written apart from its word, one per ayah end marker, so a word's glyph is counted from the page's own lines rather than looked up in a word table.
- **Glyph corrections** — `mushaf/glyph-fix.json` records the few words where the print's pause signs differ from the bundled text (+1 or -1 code).

## Licence

The Complex's page for its digital mushaf (qurancomplex.gov.sa/mushaf-printing, read 23 Dec 2026) says the digital copy may be used free of charge in all personal and individual work, and by government bodies, private institutions, printing, desktop and media publishing, **websites and software**, inside and outside Saudi Arabia, and that the Complex is not responsible for technical or programming errors from its use. Its older copyright page named the TrueType fonts among those files. For paid use, ask info@qurancomplex.gov.sa first.

Consequences for this project:

- The fonts must stay **unmodified**, with this notice, and must not be sold.
- The app is free and is not made or endorsed by the Complex.
- The page fonts, the layout and the glyph corrections are **not committed to this public repository**. They live in `app/src/main/assets/mushaf/`, which `.gitignore` excludes, and are added only when building the personal APK.

## Building a build that has the page

1. Put `pages.json`, `glyph-fix.json`, `QPC2BSML.ttf` and one `pNNN.ttf` per page you need into `app/src/main/assets/mushaf/`. The QCF v2 fonts are distributed as WOFF2; Android cannot load WOFF2, so convert them to TrueType first (`fonttools`: load the WOFF2, set `flavor = None`, save).
2. `gradle :app:assembleDebug`.

Without that directory the app still builds and runs: tapping a passage shows the page number, the ayat on that page, and a line saying this build has no page fonts, instead of drawing something that is not the printed page.

## What is verified and what is not

- Verified: the layout matches the bundled text word for word (957 spans, no mismatch); the glyph counting reproduces the printed page — page 49 (Al-Baqarah 283-286) was rendered from `p049.ttf` and `pages.json` and shows the correct lines, ayah markers and line breaks.
- Not verified: the rendering inside the Android view has not been seen on a device or emulator. The layout, the fonts and the glyph codes are proven outside Android; the view needs one look on a phone before it is called done.
- The page is drawn line by line, centred, not justified to the print's exact line widths.
