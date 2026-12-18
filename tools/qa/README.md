# Local QA harness

Runs the whole app on this machine for testing, with one command and no credentials. It is used by the `qa` agent (`.claude/agents/qa.md`) and works the same by hand. Nothing in the repository changes. The web app is built from a copy with the local settings, so `USE_LOCAL_API` stays false.

```sh
tools/qa/start.sh exams/cambridge-c1          # one exam, or several, or "all"
python3 tools/qa/mock.py cambridge_c1_advanced exams/cambridge-c1 --answers wrong   # a whole test by API, about 3 s
tools/qa/stop.sh                              # --clean also deletes the database and the builds
```

What `start.sh` starts:

| Port | What | Notes |
| --- | --- | --- |
| 54329 | Throwaway PostgreSQL | It also creates the Supabase pieces the migrations expect: the roles, `auth.users` and `auth.uid()`. |
| 54321 | Fake sign-in (`fakeauth.mjs`) | Any e-mail and any password sign in. The same e-mail always gives the same user. Every user has an authenticator: any 6-digit code passes. |
| 54322 | Local CDN | Serves the audio and pictures, the way R2 does. |
| 54323 | Fake S3 (`fakeauth.mjs`) | The bucket, over the CDN folder: the dashboard's uploads and deletes land there (`R2_ENDPOINT`). |

**Admin dashboard:** http://localhost:8080/admin, e-mail `qa-admin@example.com` (`ADMIN_EMAILS`), any password, any 6-digit code.
| 8080 | Server | Loaded with the shared content and the named exams' content, published. Recordings use the macOS voices (QA only, never shipped). |
| 3000 | Web app | Built with the local API and the local sign-in. |
| 9333 | Headless Chrome (`browser.mjs`) | Controlled over HTTP, see below. Its microphone plays a short sentence in a loop, given to the pages through `getUserMedia` (Chrome's sandbox cannot read a fake-capture file). |

The first run takes about 3 minutes for one exam (and 9 for `all`, because of the audio). Later runs reuse the database, the audio and the build: about 20 s, plus a web rebuild when the client changed. Running `start.sh` again with everything up only reloads content. Files go to `$QA_DIR`, which defaults to `$CLAUDE_JOB_DIR/tmp/qa-harness`, or `/tmp/examelon-qa` when that is not set. Logs are in `$QA_DIR/logs` and screenshots in `$QA_DIR/shots`.

Speaking is marked only if `~/.examelon/ggml-base.en.bin` (or `WHISPER_MODEL`) and `whisper-cli` exist.

## Driving the browser

Every command is a GET to `localhost:9333`:

| Command | Does |
| --- | --- |
| `/signin?email=E&exam=CODE` | Creates the learner profile through the API, then signs in. The app opens on Home, with no onboarding. |
| `/short?on=1` | **Short sections.** Mock test sections show one question each, and the server counts the rest as unanswered. A whole test reaches the result screen in about a minute. `on=types` keeps one question of every kind instead (every part with its first question, one speaking question per kind and timing), to see each screen of an exam. `on=0` turns it off. |
| `/go?url=U` | Opens a URL. |
| `/click?x=&y=` | Clicks at a point of the 1280×900 page. |
| `/insert?text=` | Types into the focused field. |
| `/key?k=Enter\|Tab\|Backspace\|Escape\|End\|PageDown` | Presses a key. |
| `/scroll?x=&y=&dy=` | Scrolls with the mouse wheel. |
| `/next` | Clicks the lowest wide green button: Next, Start, Finish. Returns `NONE` when there is none, which is how to check that Next is hidden until an answer is given. |
| `/green` | Lists the green buttons that are visible. |
| `/shot?name=N` | Saves a screenshot to `$QA_DIR/shots/N.png`. |
| `/eval?js=` | Runs JavaScript in the page. `window.__plays` lists the audio played. |
| `/logs?clear=1` | Shows the console errors, the failed requests and the `/v1` responses, then clears them. |
| `/quit` | Closes Chrome. |

The app draws on a canvas, so there is no page text or DOM to query. Read the screenshots instead.

Coordinates that hold at 1280×900:
- Menu items: x 90, y 100 + 52 × n (Exams is y 152).
- An exam card: x 430 / 760 / 1090, y 164 + 91 × row.
- Confirm dialog: Send is at x 769, y 496.
- First option of a question: x 900, y 254.
- Writing text box: x 900, y 630.
- Play button: x 900, y 227.
- Microphone: x 900, y 372.

## Limits

- The macOS voices and the fake microphone are not what a learner hears or says. Real audio quality is checked by listening to the Kokoro build before an import.
- Only the 200 Listen & Repeat clips bundled with the server are loaded. Questions built on other clips of the production catalog (the shared dictation sets, for example) show no play button here.
- Android and iOS are not covered.
- Production settings (CORS, the proxy, R2) are not covered.
