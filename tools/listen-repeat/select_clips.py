"""Step 2: choose the clips from the Common Voice metadata tables and the index (no audio is downloaded).

    python select_clips.py TSV_DIR INDEX.json OUT.json [--count 2000] [--share 0.7] [--stats]

TSV_DIR holds test.tsv, dev.tsv, train.tsv and clip_durations.tsv from the CC0 mirror's transcript/en folder.
OUT.json lists the chosen clips with where their audio sits in the parquet files (file, row group, row).
"""
import argparse, collections, csv, json, os, random, re, sys
from common import accent_label, usable_sentence

ap = argparse.ArgumentParser()
ap.add_argument("tsv_dir"); ap.add_argument("index", help="JSON from index.py"); ap.add_argument("out")
ap.add_argument("--count", type=int, default=2000)
ap.add_argument("--share", type=float, default=0.7, help="share that must be United States + England")
ap.add_argument("--spare", type=float, default=0.2, help="extra clips picked to cover ones rejected after trimming")
ap.add_argument("--per-accent", type=int, default=70, help="cap for each of the other accents")
ap.add_argument("--per-speaker", type=int, default=4, help="most clips from one speaker in one accent")
ap.add_argument("--stats", action="store_true")
ap.add_argument("--existing", default="../../server/src/main/resources/listen-repeat/clips.json")
args = ap.parse_args()
csv.field_size_limit(10**8)

TOP = {"United States", "England"}
SPLITS = [("test", "test", 19), ("dev", "validation", 19), ("train", "train", 90)]
import bisect  # noqa

existing = json.load(open(args.existing))
seen_clips = {c["sourceClip"] for c in existing}
norm = lambda s: re.sub(r"[^a-z ]", "", s.lower()).strip()
seen_text = {norm(c["text"]) for c in existing}

durations = {}
with open(os.path.join(args.tsv_dir, "clip_durations.tsv"), newline="") as f:
    for row in csv.DictReader(f, delimiter="\t"):
        durations[row["clip"]] = int(row["duration[ms]"])

cands = []
for tsv, split, nfiles in SPLITS:
    with open(os.path.join(args.tsv_dir, tsv + ".tsv"), newline="", encoding="utf-8") as f:
        for i, row in enumerate(csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE)):
            label = accent_label(row["accents"])
            if not label or row["path"] in seen_clips or int(row["up_votes"] or 0) < 2 or int(row["down_votes"] or 0) != 0:
                continue
            if not usable_sentence(row["sentence"]) or not 2200 <= durations.get(row["path"], 0) <= 6500:
                continue
            cands.append({"split": split, "clip": row["path"], "text": row["sentence"], "accent": label,
                          "speaker": row["client_id"]})
print(len(cands), "candidates before removing repeated sentences", file=sys.stderr)

# One clip per sentence, and no sentence the catalog already has.
random.seed(17)
random.shuffle(cands)
unique, used = [], set(seen_text)
for c in cands:
    k = norm(c["text"])
    if k not in used:
        used.add(k); unique.append(c)
cands = unique
by_accent = collections.Counter(c["accent"] for c in cands)
print("available per accent:", dict(by_accent.most_common()), file=sys.stderr)
if args.stats:
    sys.exit()


# Where each clip's audio sits (from index.py). The parquet files are not in the tables' order, so look it up by name.
index = json.load(open(args.index))
where = {clip: (name, g, r) for name, groups in index.items() for g, clips in enumerate(groups) for r, clip in enumerate(clips)}
cands = [c for c in cands if c["clip"] in where]
for c in cands:
    c["file"], c["rg"], c["row"] = where[c["clip"]]

# Fewer, fuller row groups mean less to download: see below.
# Quotas for the clips to extract (with a spare share for clips that fail the audio checks): "share" of them United
# States and England in equal parts, the rest spread over the other accents with a cap each.
want = int(args.count * (1 + args.spare))
top_want = int(want * args.share)
quota = {"United States": top_want - top_want // 2, "England": top_want // 2}
others = sorted({c["accent"] for c in cands} - TOP)
rest = want - top_want
for i, a in enumerate(others):
    quota[a] = min(args.per_accent, rest // len(others) + (1 if i < rest % len(others) else 0))

# Within an accent: many different speakers (a few voices would teach the ear nothing), and fewer, fuller row groups
# because every row group is a download.
density = collections.Counter((c["file"], c["rg"]) for c in cands)
cands.sort(key=lambda c: -density[(c["file"], c["rg"])])
chosen, per, speakers = [], collections.Counter(), collections.Counter()
for c in cands:
    if per[c["accent"]] < quota.get(c["accent"], 0) and speakers[(c["accent"], c["speaker"])] < args.per_speaker:
        chosen.append(c); per[c["accent"]] += 1; speakers[(c["accent"], c["speaker"])] += 1
print("chosen", len(chosen), dict(per), "from", len({(c["file"], c["rg"]) for c in chosen}), "row groups,",
      len({c["speaker"] for c in chosen}), "speakers", file=sys.stderr)
json.dump(chosen, open(args.out, "w"))
