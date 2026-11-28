# Listen & repeat clips

200 short English clips (1.5–5 s) with their transcripts in `clips.json`.

- **Source:** [Mozilla Common Voice 17.0](https://commonvoice.mozilla.org/en/datasets), English test split.
- **License:** [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/): no attribution or permission needed.
- **Selection:** a self-reported accent, at least 2 up-votes and 0 down-votes, 3+ words, plain-text sentence. Large accent groups are capped so smaller ones stay represented.
- **Accent labels** are what each speaker reported, mapped to a country or region.

## How the server uses them

Production does not read this folder. The server serves the catalog from the `clips` table and the audio from the R2 bucket; these files are the seed that fills them ([how](../../../../../docs/engineering/environment-setup.md#load-the-catalog)) and the fallback when no database is configured (local development, tests).

- Bucket key: `listen-repeat/audio/<id>.mp3`, cached for a year (`immutable`). Never overwrite a clip with different audio: a changed file needs a new name, which the dashboard does when you replace audio.
- Each object also carries its metadata as `x-amz-meta-*` headers (`clip-id`, `accent`, `length`, `word-count`, `duration-ms`, `text`, `source`, `source-clip`, `license`, ...). The database is the source of truth; the headers only make a file self-describing. Non-ASCII values are percent-encoded.
- Once the catalog is loaded in a database, the `audio/` folder here is dead weight (5.7 MB in the jar) and can be deleted.
