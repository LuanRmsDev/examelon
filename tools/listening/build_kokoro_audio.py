#!/usr/bin/env python3
"""Turns an authored content folder (content/listening/<name>/listening.json) into a loadable one, with Kokoro voices.

Same job and same output as build_sample_audio.py (OUT_DIR/listening.json with timings and OUT_DIR/audio/<id>.m4a), but the
voices are Kokoro-82M (Apache-2.0 model and code, open weights), which can be shipped in a product, unlike the macOS voices.
Listen to the result before you load it: the plan (docs/11, Phase 3) is generated, then human reviewed.

Setup, once (outside the repository; Python 3.10 to 3.12; espeak-ng for unknown words):
    brew install python@3.12 espeak-ng
    /opt/homebrew/bin/python3.12 -m venv ~/kokoro-venv && ~/kokoro-venv/bin/pip install kokoro soundfile
Run (macOS: it turns the WAV into AAC with `afconvert`; elsewhere change that one call to ffmpeg):
    ~/kokoro-venv/bin/python build_kokoro_audio.py ../../exams/toefl-ibt/content/listening /path/to/out [only-id-prefix]
"""
import json, shutil, subprocess, sys, tempfile, wave
from pathlib import Path

import numpy as np
from kokoro import KPipeline

# accent -> (language code of the pipeline, voices: first speaker, second speaker, third speaker). The first two alternate as
# before; the third is only for a recording with three speakers (PTE Summarize Group Discussion).
VOICES = {
    "US": ("a", ("af_heart", "am_michael", "af_bella")),
    "UK": ("b", ("bf_emma", "bm_george", "bf_isabella")),
}
# A line spoken by TONE is not spoken: it is a short beep (PTE Select Missing Word replaces the last words with one).
TONE = "Tone"
TONE_MS = 1000
RATE = 24000
PAUSE_MS = 500
SPEED = 0.95  # a little slower than natural: these are exam recordings


def main(src, out, only=""):
    src, out = Path(src), Path(out)
    data = json.loads((src / "listening.json").read_text())
    (out / "audio").mkdir(parents=True, exist_ok=True)
    pipelines = {}
    for p in data["passages"]:
        if not p["id"].startswith(only):
            continue
        lang, voices = VOICES[p["accent"]]
        pipe = pipelines.setdefault(lang, KPipeline(lang_code=lang))
        speakers = {}
        silence = np.zeros(int(RATE * PAUSE_MS / 1000), dtype=np.float32)
        # A monologue alternates between a woman and a man from one recording to the next.
        start = sum(map(ord, p["id"])) % 2
        chunks, t_ms = [], 0
        for line in p["transcript"]:
            who = line.get("speaker")
            if who == TONE:
                n = np.arange(int(RATE * TONE_MS / 1000))
                audio = (0.3 * np.sin(2 * np.pi * 1000 * n / RATE)).astype(np.float32)
            else:
                index = speakers.setdefault(who, len(speakers))
                voice = voices[(start + index) % 2] if index < 2 else voices[2 + (index - 2) % (len(voices) - 2)]
                audio = np.concatenate([np.asarray(a, dtype=np.float32) for _, _, a in pipe(line["text"], voice=voice, speed=SPEED)])
            ms = len(audio) * 1000 // RATE
            line["startMs"], line["endMs"] = t_ms, t_ms + ms
            chunks += [audio, silence]
            t_ms += ms + PAUSE_MS
        pcm = (np.clip(np.concatenate(chunks), -1, 1) * 32767).astype("<i2").tobytes()
        with tempfile.TemporaryDirectory() as d:
            wav_path = Path(d) / "all.wav"
            with wave.open(str(wav_path), "wb") as w:
                w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE); w.writeframes(pcm)
            name = f"{p['id']}.m4a"
            subprocess.run(["afconvert", "-f", "m4af", "-d", "aac", "-b", "48000", str(wav_path), str(out / "audio" / name)], check=True)
        p["audio"], p["durationMs"] = name, t_ms
        for q in p["questions"]:
            a, b = q["evidenceLines"]
            q["evidence"] = {"startMs": p["transcript"][a]["startMs"], "endMs": p["transcript"][b]["endMs"]}
        print(p["id"], t_ms // 1000, "s", flush=True)
    data["passages"] = [p for p in data["passages"] if p["id"].startswith(only)]
    (out / "listening.json").write_text(json.dumps(data, indent=2, ensure_ascii=False))
    # Pictures named by the recordings go along, so the output folder is ready for import.sh.
    if (src / "images").is_dir():
        shutil.copytree(src / "images", out / "images", dirs_exist_ok=True)
    print(f"{len(data['passages'])} recordings written to {out}")


if __name__ == "__main__":
    if len(sys.argv) not in (3, 4):
        sys.exit(__doc__)
    main(*sys.argv[1:])
