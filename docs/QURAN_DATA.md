# Bundled Quran text and provenance

The app ships its own copy of the Quran text. Nothing in the app fetches Quranic text at runtime.

## Source

- Text: Uthmani script, Hafs reading, edition identifier `quran-uthmani`.
- Retrieved 2026-12-27 from Al Quran Cloud: `https://api.alquran.cloud/v1/quran/quran-uthmani`.
- The underlying text is the Tanzil project text (tanzil.net), distributed under Creative Commons Attribution 3.0 (CC BY 3.0). Attribution is shown inside the app, in the sources dialog.
- Re-check Tanzil's current terms and the Al Quran Cloud terms before any public release.

## What was verified when the dataset was built

- 114 surahs, 6236 ayahs, in order, no empty ayah.
- The basmala is not part of ayah 1 in this edition's presentation: it is prepended to the first ayah of 112 surahs. The build strips it from ayah 1 and records `basmala: true` per surah, so no ayah text is altered and the app can show the basmala as a heading. Surahs 95 and 97 spell the ba with a shadda, so the strip matches on the unvowelled form.
- Ayat are stored exactly as the source returns them. No character, vowel or pause mark was edited.
- Surahs that carry a rub-el-hizb sign (U+06DE) keep it at the start of the ayah, as the source has it.

## Layout

`app/src/main/assets/quran/part-01.json` ... `part-08.json`, plus `index.json`.

`index.json` maps a surah to the part that holds it. Each part is
`{"part":N,"surahs":[{"n":1,"name":"...","ayahs":["...","..."],"basmala":true}]}`.

The text is split across parts only because a single asset file could not be added through the tooling used to build this branch; the app merges them transparently. Parts are 100-192 KB each.

## Passage index

`app/src/main/assets/passages.json` holds 28 passages over 10 surahs. Their boundaries follow the published ruku divisions (gaitco/quran-database, MIT licence), and each passage records its ruku number. The titles and topics are editorial and provisional; no scholarly review of any passage as a prayer passage is claimed anywhere in the app.

## Rendering difference that was removed

Two passages (Al-Baqarah 284-286, Al-Hashr 18-24) previously carried their text inline, taken from a different orthographic rendering that writes a tatweel (U+0640) before the superscript alef where this edition does not. Ten of those fourteen ayahs differed from the bundled edition by that single character. The inline copies have been removed so that all 28 passages render from one edition. No Quranic wording changed.
