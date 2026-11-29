"""Step 4: put the extracted clips in the layout the loader reads: OUT_DIR/clips.json and OUT_DIR/audio/<id>.mp3.

    python build_catalog.py SELECTION.json MP3_DIR OUT_DIR [--first 201]
"""
import argparse, json, os, random, shutil

ap = argparse.ArgumentParser()
ap.add_argument("selection"); ap.add_argument("mp3_dir"); ap.add_argument("out")
ap.add_argument("--first", type=int, default=201, help="number of the first new id (lr-201 follows the 200 bundled clips)")
args = ap.parse_args()

meta = json.load(open(os.path.join(args.mp3_dir, "meta.json")))
chosen = [c for c in json.load(open(args.selection)) if meta.get(c["clip"])]
random.Random(3).shuffle(chosen)  # ids carry no meaning, so do not let them follow the selection order
os.makedirs(os.path.join(args.out, "audio"), exist_ok=True)

clips = []
for n, c in enumerate(chosen, args.first):
    clip_id = f"lr-{n:04d}" if n >= 1000 else f"lr-{n:03d}"
    shutil.copyfile(os.path.join(args.mp3_dir, c["clip"]), os.path.join(args.out, "audio", clip_id + ".mp3"))
    clips.append({"id": clip_id, "text": c["text"], "accent": c["accent"], "durationMs": meta[c["clip"]],
                  "source": "common-voice-17.0-en", "sourceClip": c["clip"]})
json.dump(clips, open(os.path.join(args.out, "clips.json"), "w"), indent=1, ensure_ascii=False)
print(len(clips), "clips written to", args.out)
