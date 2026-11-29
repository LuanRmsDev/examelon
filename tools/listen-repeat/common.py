"""Shared helpers for building the listen & repeat catalog from Mozilla Common Voice (CC0)."""
import re

REPO = "fixie-ai/common_voice_17_0"  # public parquet mirror of Common Voice 17.0 (CC0), with audio
SPLITS = ("test", "validation", "train")

# What the speaker reported, as Common Voice words it, mapped to the labels the app shows.
ACCENTS = {
    "United States English": "United States",
    "England English": "England",
    "India and South Asia (India, Pakistan, Sri Lanka)": "India / South Asia",
    "Australian English": "Australia",
    "Canadian English": "Canada",
    "Scottish English": "Scotland",
    "Irish English": "Ireland",
    "Welsh English": "Wales",
    "New Zealand English": "New Zealand",
    "Southern African (South Africa, Zimbabwe, Namibia)": "South Africa",
    "Hong Kong English": "Hong Kong",
    "Malaysian English": "Malaysia",
    "Singaporean English": "Singapore",
    "Filipino": "Philippines",
    "West Indies and Bermuda (Bahamas, Bermuda, Jamaica, Trinidad)": "Caribbean",
    "German English": "Germany",
}

PLAIN = re.compile(r"^[A-Za-z][A-Za-z ,.'!?;:\-]*[.!?]$")


def accent_label(raw):
    """One label when the answer is made only of recognised accents that agree, otherwise None.
    Free text ("Scandinavian", "Non native speaker") or two different countries make it ambiguous, so the clip is skipped."""
    rest = raw or ""
    labels = set()
    for name in sorted(ACCENTS, key=len, reverse=True):  # longest first: some names contain commas
        if name in rest:
            labels.add(ACCENTS[name])
            rest = rest.replace(name, "")
    return labels.pop() if len(labels) == 1 and not rest.replace(",", "").strip() else None


def usable_sentence(text):
    words = (text or "").split()
    return 4 <= len(words) <= 12 and PLAIN.match(text) is not None


import io
import time
import requests


class RangeFile(io.RawIOBase):
    """A read-only file backed by HTTP Range requests, so pyarrow fetches exactly the column chunks it asks for
    (huggingface_hub's own file object reads far more, and the audio sits right next to the columns we want)."""

    def __init__(self, name):
        self.page = f"https://huggingface.co/datasets/{REPO}/resolve/main/{name}"
        self.http = requests.Session()
        self.pos = 0
        self.bytes_read = 0
        self._resolve()

    def _resolve(self):
        """Follow the redirect once: later reads go straight to the CDN's (temporary) address, which is not rate limited."""
        for attempt in range(8):
            r = self.http.get(self.page, headers={"Range": "bytes=0-0"}, timeout=60)
            if r.status_code == 429:
                time.sleep(5 * (attempt + 1)); continue
            r.raise_for_status()
            self.url = r.url
            self.size = int(r.headers["Content-Range"].split("/")[1])
            return
        raise RuntimeError("rate limited: " + self.page)

    def readable(self): return True
    def seekable(self): return True
    def tell(self): return self.pos

    def seek(self, offset, whence=io.SEEK_SET):
        self.pos = offset if whence == io.SEEK_SET else self.pos + offset if whence == io.SEEK_CUR else self.size + offset
        return self.pos

    def read(self, n=-1):
        if n is None or n < 0:
            n = self.size - self.pos
        n = min(n, self.size - self.pos)
        if n <= 0:
            return b""
        for attempt in range(6):
            try:
                r = self.http.get(self.url, headers={"Range": f"bytes={self.pos}-{self.pos + n - 1}"}, timeout=120)
                if r.status_code in (403, 429):  # the CDN address expired or we were too quick: ask again
                    time.sleep(2 * (attempt + 1)); self._resolve(); continue
                r.raise_for_status()
                break
            except requests.RequestException:
                if attempt == 5:
                    raise
                time.sleep(1)
        self.pos += len(r.content)
        self.bytes_read += len(r.content)
        return r.content

    def readinto(self, b):
        data = self.read(len(b))
        b[:len(data)] = data
        return len(data)
