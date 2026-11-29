"""Step 3: download the audio of the chosen clips (only their row groups), trim, and encode like the existing ones
(MP3, 32 kHz mono, 48 kbit/s).

    python extract.py SELECTION.json OUT_DIR
Writes OUT_DIR/<clip>.mp3 and OUT_DIR/meta.json (clip -> durationMs). Safe to stop and run again.
"""
import json, os, subprocess, sys
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor
import imageio_ffmpeg
import pyarrow.parquet as pq
from mutagen.mp3 import MP3
from common import RangeFile

FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()
MIN_MS, MAX_MS = 1500, 5500
selection = json.load(open(sys.argv[1]))
out = sys.argv[2]
os.makedirs(out, exist_ok=True)
meta_path = os.path.join(out, "meta.json")
meta = json.load(open(meta_path)) if os.path.exists(meta_path) else {}

# Cut silence from both ends, keep a little air, and encode the same way as the clips already in the catalog.
FILTER = ("silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.08,"
          "areverse,silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.12,areverse")


def encode(data, dest):
    p = subprocess.run([FFMPEG, "-v", "error", "-y", "-i", "pipe:0", "-af", FILTER, "-ar", "32000", "-ac", "1", "-c:a", "libmp3lame", "-b:a", "48k", "-f", "mp3", dest],
                       input=data, capture_output=True)
    if p.returncode != 0:
        return None
    return int(MP3(dest).info.length * 1000)


groups = defaultdict(list)
for c in selection:
    if c["clip"] not in meta:
        groups[(c["file"], c["rg"])].append(c)


def work(item):
    (name, rg), clips = item
    for attempt in range(4):
        try:
            t = pq.ParquetFile(RangeFile(name)).read_row_group(rg, columns=["audio", "path"])
            audio = t.column("audio").to_pylist()
            paths = [p.rsplit("/", 1)[-1] for p in t.column("path").to_pylist()]
            break
        except Exception as e:
            err = e
    else:
        print("FAILED", name, rg, err, file=sys.stderr)
        return {}
    done = {}
    for c in clips:
        dest = os.path.join(out, c["clip"])
        if paths[c["row"]] != c["clip"]:  # the table and the audio disagree on order: never guess
            done[c["clip"]] = None
            continue
        ms = encode(audio[c["row"]]["bytes"], dest)
        if ms is None or not MIN_MS <= ms <= MAX_MS:
            if os.path.exists(dest):
                os.remove(dest)
            done[c["clip"]] = None  # tried and rejected, so it is not tried again
        else:
            done[c["clip"]] = ms
    return done


total = len(groups)
with ThreadPoolExecutor(8) as pool:
    for n, done in enumerate(pool.map(work, groups.items()), 1):
        meta.update(done)
        json.dump(meta, open(meta_path, "w"))
        print(f"{n}/{total} row groups, {sum(1 for v in meta.values() if v)} clips kept", flush=True)
