#!/usr/bin/env python3
"""Turns an authored content folder (content/listening/<name>/listening.json) into a loadable one.

For every passage it speaks each transcript line, joins the lines with a short pause into one recording,
and writes the line timings, the recording's duration and each question's evidence span into a copy of
listening.json. Output: OUT_DIR/listening.json and OUT_DIR/audio/<passage-id>.m4a.

DEVELOPMENT ONLY. It uses the macOS voices (`say`, `afconvert`), whose licence does not allow shipping
the audio in a product. Real content uses the open-source TTS step planned in docs/11 (Phase 3).

    python3 build_sample_audio.py ../../content/listening/sample /path/to/out
"""
import json, subprocess, sys, tempfile, wave
from pathlib import Path

VOICES = {  # accent -> (voice for the first speaker, voice for the second)
    "US": ("Samantha", "Alex"),
    "UK": ("Daniel", "Kate"),
}
PAUSE_MS = 450
RATE = 22050


def speak(text, voice, tmp, n):
    aiff, wav = tmp / f"{n}.aiff", tmp / f"{n}.wav"
    subprocess.run(["say", "-v", voice, "-o", str(aiff), text], check=True)
    subprocess.run(["afconvert", "-f", "WAVE", "-d", f"LEI16@{RATE}", "-c", "1", str(aiff), str(wav)], check=True)
    with wave.open(str(wav)) as w:
        return w.readframes(w.getnframes())


def main(src, out):
    src, out = Path(src), Path(out)
    data = json.loads((src / "listening.json").read_text())
    (out / "audio").mkdir(parents=True, exist_ok=True)
    for p in data["passages"]:
        voices = VOICES[p["accent"]]
        speakers = {}
        silence = b"\0\0" * int(RATE * PAUSE_MS / 1000)
        pcm, t_ms, n = b"", 0, 0
        with tempfile.TemporaryDirectory() as d:
            for line in p["transcript"]:
                who = line.get("speaker")
                voice = voices[speakers.setdefault(who, len(speakers) % 2)]
                chunk = speak(line["text"], voice, Path(d), n); n += 1
                ms = len(chunk) // 2 * 1000 // RATE
                line["startMs"], line["endMs"] = t_ms, t_ms + ms
                pcm += chunk + silence
                t_ms += ms + PAUSE_MS
            wav_path = Path(d) / "all.wav"
            with wave.open(str(wav_path), "wb") as w:
                w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE); w.writeframes(pcm)
            name = f"{p['id']}.m4a"
            subprocess.run(["afconvert", "-f", "m4af", "-d", "aac", "-b", "48000", str(wav_path), str(out / "audio" / name)], check=True)
        p["audio"], p["durationMs"] = name, t_ms
        for q in p["questions"]:
            a, b = q["evidenceLines"]
            q["evidence"] = {"startMs": p["transcript"][a]["startMs"], "endMs": p["transcript"][b]["endMs"]}
    (out / "listening.json").write_text(json.dumps(data, indent=2, ensure_ascii=False))
    print(f"{len(data['passages'])} recordings written to {out}")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(*sys.argv[1:])
