#!/usr/bin/env python3
"""Runs a whole mock test through the API of the local QA server (tools/qa/start.sh), with no browser, and prints the result.

Usage: mock.py EXAM_CODE EXAM_FOLDER [--answers right|wrong|blank] [--email E] [--speech FILE.wav] [--json]
  EXAM_CODE    e.g. cambridge_c1_advanced
  EXAM_FOLDER  e.g. exams/cambridge-c1: the answer keys are read from its content (and content/exercises for shared sets)
  --answers    right: the key (a model answer for writing); wrong: a wrong option or "xx"; blank: nothing (default right)
  --speech     a 16 kHz mono WAV sent for every speaking item (default: none, so speaking is left blank)
Use it to check scoring and the result's wording for many answer patterns in seconds; use the browser only for the screens.
"""
import argparse, json, sys, time, urllib.request
from pathlib import Path

API, AUTH = "http://localhost:8080", "http://localhost:54321"


def call(method, url, token=None, body=None, content_type="application/json"):
    data = body if isinstance(body, bytes) or body is None else json.dumps(body).encode()
    req = urllib.request.Request(url, data=data, method=method)
    if data is not None: req.add_header("content-type", content_type)
    if token: req.add_header("authorization", "Bearer " + token)
    for wait in (0, 30, 60):  # a test with many recordings goes faster than the per-minute limit a person never reaches
        time.sleep(wait)
        try:
            with urllib.request.urlopen(req, timeout=120) as r:
                text = r.read().decode()
                return json.loads(text) if text else None
        except urllib.error.HTTPError as e:
            if e.code == 429 and wait < 60:
                print(f"rate limited, waiting {30 if wait == 0 else 60} s", file=sys.stderr); continue
            sys.exit(f"{method} {url} -> {e.code} {e.read().decode()[:300]}")


def keys(repo, folder):
    """item keys by (set or passage id, item id), from the exam's content and the shared exercises."""
    out = {}
    files = list((repo / folder / "content").rglob("*.json")) + list((repo / "content" / "exercises").glob("*.json"))
    for f in files:
        try: d = json.loads(f.read_text())
        except (ValueError, UnicodeDecodeError): continue
        if not isinstance(d, dict): continue
        for s in d.get("sets", []):
            for it in s.get("items", []): out[(s["id"], it["id"])] = it
        for p in d.get("passages", []):
            for q in p.get("questions", []): out[(p["id"], q["id"])] = q
    return out


def answer(item, mode):
    if item is None or mode == "blank": return None
    key, engine = item.get("key", {}), item.get("engine")
    if engine in ("MULTIPLE_CHOICE", "MATCHING") or (key.get("correct") and item.get("options")):
        # A drag-and-drop text (MATCHING with gaps) keys each gap in slots; a plain matching keys the pairs in correct.
        right = key.get("correct") or [s[0] for s in key.get("slots", []) if s]
        if mode == "right": return right
        wrong = [o["id"] for o in item.get("options", []) if o["id"] not in right]
        return wrong[:1] or ["xx"]
    if engine == "WRITTEN_RESPONSE":  # before slots: a writing key's slots are its content points, not answers
        return [key.get("correct", [""])[0]] if mode == "right" else ["Parks are good."]
    if key.get("slots"):
        return [s[0] for s in key["slots"]] if mode == "right" else ["xx"] * len(key["slots"])
    return key.get("correct") if mode == "right" else ["xx"]


def main():
    a = argparse.ArgumentParser(); a.add_argument("exam"); a.add_argument("folder")
    a.add_argument("--answers", default="right", choices=["right", "wrong", "blank"]); a.add_argument("--email", default="api@example.test")
    a.add_argument("--speech"); a.add_argument("--json", action="store_true"); o = a.parse_args()
    repo = Path(__file__).resolve().parents[2]; ks = keys(repo, o.folder)
    token = call("POST", AUTH + "/auth/v1/token?grant_type=password", body={"email": o.email, "password": "x"})["access_token"]
    call("PUT", API + "/v1/me/profile", token, {"nativeLanguage": "pt", "goals": ["exam"], "dailyMinutes": 20, "displayName": "QA", "birthYear": 1990, "country": "other", "targetExam": o.exam})
    session = call("POST", f"{API}/v1/mock/{o.exam}/start", token)
    sid, missing = session["id"], 0
    for n, info in enumerate(session["sections"]):
        stage = call("POST", f"{API}/v1/mock/{sid}/sections/{n}/start", token)
        while stage:
            answers = []
            for pi, part in enumerate(stage.get("parts", [])):
                set_id = part["set"]["summary"]["id"]
                for it in part["set"]["items"]:
                    item = ks.get((set_id, it["id"]))
                    if item is None: missing += 1
                    given = answer(item, o.answers)
                    if given: answers.append({"part": pi, "itemId": it["id"], "answer": given})
            for sp in stage.get("speaking", []):
                if o.speech: call("POST", f"{API}/v1/mock/{sid}/speaking/{sp['index']}", token, Path(o.speech).read_bytes(), "audio/wav")
            stage = call("POST", f"{API}/v1/mock/{sid}/sections/{n}/submit", token, {"answers": answers}).get("next")
        print(f"section {n + 1} ({info['label']}): submitted", file=sys.stderr)
    result = call("POST", f"{API}/v1/mock/{sid}/finish", token)
    if missing: print(f"warning: {missing} item(s) had no key in {o.folder} or content/exercises", file=sys.stderr)
    if o.json: print(json.dumps(result, indent=2)); return
    ov = result.get("overall")
    print(f"{result['exam']}  answered {result['answered']} of {result['total']}  ({result['scale']})")
    print("overall:", f"{ov['best']} ({ov['low']}-{ov['high']}) {ov.get('grade', '')} {ov['cefr']}" if ov else "none")
    for s in result.get("sections", []): print(f"  {s['label']}: {s['best']} ({s['low']}-{s['high']}) {s.get('grade', '')} {s['cefr']}")


if __name__ == "__main__":
    main()
