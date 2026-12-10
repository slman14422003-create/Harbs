# Translation (task 6)

Order (`TranslationResolver`): reviewed translation (`assets/translations/reviewed_en.json` or the UI dictionary) -> cached on-device ML Kit translation -> original Arabic. The unofficial `translate_a/single` endpoint is gone.
- Machine output is `Provenance.MACHINE`; the herb/blend screens show a notice (stronger when warnings/harms are machine translated) and a "Show original" toggle; Semo chat bubbles show a label with the same toggle.
- Cache: SQLite (`translations.db`, WAL, row per text, 20k cap). The old `translation_cache_v2.json` is deleted on first run (unknown provenance).
- First use needs one ~30 MB model download per language; offline before that, the original text is shown.
- To add reviewed medical translations, add `{"source": "<exact Arabic>", "en": "<reviewed English>"}` entries to the asset.
