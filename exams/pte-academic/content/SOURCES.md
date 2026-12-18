# PTE Academic content: sources and licenses

Everything in this folder is our own work, written for Examelon in December 2026, except where a row below says otherwise. It
imitates the *format* of PTE Academic question types (as described in Pearson's public score guide and format pages); no question,
text, recording or picture from Pearson or any other publisher was used.

| Folder | What | Source |
| --- | --- | --- |
| `exercises/` | Reading and Writing: Fill in the Blanks, Multiple Choice Multiple Answers, Reorder Paragraphs, Fill in the Blanks (drag and drop), Summarize Written Text | Own texts |
| `listening/` | Retell Lecture, Summarize Group Discussion, Summarize Spoken Text, the listening question types and Answer Short Question | Own texts. Answer Short Question reads the shared prompts in `content/speaking/short-answer-*.json` that are tagged `pte_academic` (each question's explanation names its shared prompt) |
| `images/` | Describe Image charts, tables and process diagrams | Own drawings from invented figures, see `images/images/SOURCES.md` |
| `speaking/` | Respond to a Situation prompts | Own texts |

Audio is generated with Kokoro-82M (Apache-2.0 model and code) by `tools/listening/build_kokoro_audio.py`; the build output is not
kept in git. Generated, then to be reviewed by a person before publishing (`exams/pte-academic/README.md`, "What the owner does").
