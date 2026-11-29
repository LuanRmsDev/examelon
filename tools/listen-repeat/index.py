"""Step 1b: find where every clip sits in the parquet files (the files are not in the metadata tables' order).
Reads only the small `path` column of each row group.

    python index.py OUT.json
"""
import json, os, sys
from concurrent.futures import ThreadPoolExecutor
import pyarrow.parquet as pq
from common import RangeFile, SPLITS

COUNTS = {"test": 19, "validation": 19, "train": 90}
names = [f"en/{s}-{k:05d}-of-{COUNTS[s]:05d}.parquet" for s in SPLITS for k in range(COUNTS[s])]
out = sys.argv[1]
index = json.load(open(out)) if os.path.exists(out) else {}  # file name -> list of row groups, each a list of clip names
todo = [n for n in names if n not in index]


def one(name):
    pf = pq.ParquetFile(RangeFile(name))
    groups = [[p.rsplit("/", 1)[-1] for p in pf.read_row_group(g, columns=["path"]).column("path").to_pylist()] for g in range(pf.num_row_groups)]
    return name, groups


with ThreadPoolExecutor(12) as pool:
    for n, (name, groups) in enumerate(pool.map(one, todo), 1):
        index[name] = groups
        json.dump(index, open(out, "w"))
        print(f"{n}/{len(todo)} files indexed", flush=True)
