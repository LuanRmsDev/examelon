# Building the listen & repeat catalog

Scripts that picked the clips beyond the 200 bundled ones. Source: [Mozilla Common Voice 17.0](https://commonvoice.mozillafoundation.org) English, **CC0** (no attribution or permission needed), through the public parquet mirror `fixie-ai/common_voice_17_0` and the tables of `fsicoli/common_voice_17_0`. Common Voice itself is only distributed through the Mozilla Data Collective since October 2025; these mirrors need no account.

Needs Python 3.9+ with `pyarrow mutagen requests imageio-ffmpeg` (ffmpeg comes with the last one).

1. Download `test.tsv`, `dev.tsv`, `train.tsv` and `clip_durations.tsv` from `https://huggingface.co/datasets/fsicoli/common_voice_17_0/resolve/main/transcript/en/` into one folder.
2. `python index.py index.json`: where each clip's audio sits in the parquet files (they are not in the tables' order). Reads only the small `path` column; takes a few minutes.
3. `python select_clips.py TSV_DIR index.json selection.json --share 0.75`: picks the clips. No audio is downloaded.
   - Criteria: a self-reported accent made only of recognised accents that agree, 2+ up-votes and 0 down-votes, 4 to 12 words, plain text, 2.2 to 6.5 s raw, a sentence the catalog does not have yet.
   - 75% United States and England (half each), the rest spread over the other accents (capped each), at most 4 clips per speaker per accent, and a spare 20% for clips that fail the audio checks.
4. `python extract.py selection.json mp3/`: downloads only the needed row groups, cuts silence at both ends and encodes MP3 32 kHz mono 48 kbit/s, like the first 200. It checks that the audio at each position is the clip it expects and keeps 1.5 to 5.5 s. Safe to stop and run again.
5. `python build_catalog.py selection.json mp3/ OUT_DIR`: writes `OUT_DIR/clips.json` and `OUT_DIR/audio/lr-NNN.mp3`.
6. Load it: `./gradlew :server:migrateAudio -Pdir=OUT_DIR` (add `-PdryRun` first), or on the server `app.examelon.server.tools.MigrateAudioKt --dir OUT_DIR`. See `docs/engineering/environment-setup.md`.

Keep `OUT_DIR` outside the repository: 2,256 clips are about 53 MB and would bloat the server's jar.
