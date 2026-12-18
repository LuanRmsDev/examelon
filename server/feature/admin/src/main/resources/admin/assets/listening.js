// Listening content in the admin dashboard: lists of tests and recordings, and the editors for both.
// Like admin.js: no framework, and everything from the server goes on the page with textContent only.
const STATUSES = [['draft', 'Draft'], ['in_review', 'In review'], ['published', 'Published'], ['retired', 'Retired']];
const ENGINES = [['MULTIPLE_CHOICE', 'Multiple choice'], ['TRUE_FALSE_NG', 'True / False / Not given'], ['FILL_BLANKS', 'Fill the gaps'], ['MATCHING', 'Matching'], ['DICTATION', 'Dictation (type the sentence)'], ['WRITTEN_RESPONSE', 'Written answer (mock tests only)'], ['SELECT_WORDS', 'Select the changed words (mock tests only)']];
// The names learners see in Practice (shared/.../exercise/TaskTypes.kt).
const TASK_TYPES = [['listen_comprehension', 'Conversations and talks'], ['choose_response', 'Choose the response'], ['dictation', 'Dictation'],
  ['conversation_scenario', 'Conversation scenarios'], ['photo_description', 'Photo descriptions']];
const LEVELS = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2'];
const ACCENTS = ['US', 'UK', 'Australia', 'Canada', 'Ireland', 'India', 'Scotland'];
const EXAMS = [['ielts_academic', 'IELTS Academic'], ['ielts_general', 'IELTS General Training'], ['toeic_lr', 'TOEIC Listening & Reading'],
  ['toefl_ibt', 'TOEFL iBT'], ['pte_academic', 'PTE Academic'], ['cambridge_b2_first', 'Cambridge B2 First'], ['cambridge_c1_advanced', 'Cambridge C1 Advanced'],
  ['cambridge_c2_proficiency', 'Cambridge C2 Proficiency'], ['svar', 'SVAR Spoken English']];
const ID = /^[a-z0-9][a-z0-9-]{0,63}$/;
const OPTION_IDS = 'abcdefghij';

export function listeningViews({ h, api, shell, toast, dialog, fmtSeconds, cap, select, route }) {
  const player = new Audio();
  const label = (list, value) => (list.find(([v]) => v === value) || [value, value])[1];
  const statusChip = (s) => h('span', { class: 'chip ' + ({ published: 'ok', retired: 'bad', in_review: 'warn' }[s] || ''), text: label(STATUSES, s) });
  const seconds = (ms) => Math.round(ms) / 1000;
  const ms = (s) => Math.round(Number(s) * 1000);
  const field = (text, input, hint) => h('label', {}, text, input, hint ? h('span', { class: 'small muted', text: hint }) : null);
  const crumbs = (...parts) => h('div', { class: 'crumbs' }, h('a', { href: '#/', text: 'Features' }), ' / ', h('a', { href: '#/listening', text: 'Listening' }), parts.map((p) => [' / ', p]));

  function statusSelect(kind, item) {
    return h('select', { 'aria-label': 'Status of ' + item.id, onchange: async (e) => {
      try {
        await api(`/listening/${kind}/${item.id}/status`, { method: 'PATCH', json: { status: e.target.value } });
        toast(item.id + ' is now ' + label(STATUSES, e.target.value).toLowerCase());
      } catch (err) { toast(err.message, true); }
      route();
    } }, STATUSES.map(([v, t]) => h('option', { value: v, selected: v === item.status, text: t })));
  }

  function confirmDelete(kind, item, what, extra) {
    const go = h('button', { class: 'btn danger', type: 'submit', text: 'Delete for good' });
    const error = h('div', { class: 'error', role: 'alert', hidden: true });
    const d = dialog('Delete ' + item.id + '?', h('p', {}, extra), error,
      h('div', { class: 'row' }, go, h('button', { class: 'btn', type: 'button', text: 'Cancel', onclick: () => d.close() })));
    d.querySelector('form').addEventListener('submit', async (e) => {
      e.preventDefault(); go.disabled = true;
      try {
        const r = await api(`/listening/${kind}/${item.id}`, { method: 'DELETE', headers: { 'X-Confirm-Delete': item.id } });
        d.close(); toast(r.audioDeleted === false ? what + ' deleted, but its audio file could not be removed. Check the audit log' : what + ' deleted', r.audioDeleted === false); route();
      } catch (err) { error.textContent = err.message; error.hidden = false; go.disabled = false; }
    });
  }

  // ───────────── lists ─────────────

  async function viewListening(tab) {
    shell('features', h('p', { class: 'muted', text: 'Loading…' }));
    const [tests, passages, types] = await Promise.all([api('/listening/tests'), api('/listening/passages'), api('/exercises/task-types').catch(() => ({}))]);
    const typeName = (code) => (types.listening && types.listening[code] && types.listening[code].title) || label(TASK_TYPES, code);
    const published = tests.filter((t) => t.status === 'published').length;
    const tile = (value, text) => h('div', { class: 'tile' }, h('b', { text: value }), h('span', { text }));
    const isTests = tab === 'tests';
    const filter = { q: '', status: '', type: '', level: '', exam: '', page: 1, size: 50 };
    const body = h('div', {});

    const testRow = (t) => h('tr', { class: t.status === 'published' ? '' : 'off' },
      h('td', { class: 'mono', text: t.id }), h('td', { class: 'sentence', text: t.title }), h('td', { text: label(EXAMS, t.exam) }),
      h('td', { text: cap(t.kind) }), h('td', { text: t.parts + ' parts · ' + t.questions + ' questions' }), h('td', { text: t.timeLimitSec ? Math.round(t.timeLimitSec / 60) + ' min' : '—' }),
      h('td', {}, statusSelect('tests', t)),
      h('td', { class: 'actions' },
        h('a', { class: 'btn small', href: '#/listening/test/' + t.id, text: 'Edit' }),
        h('button', { class: 'btn small danger', text: 'Delete', onclick: () => confirmDelete('tests', t, 'Test', 'The test is removed. Its recordings stay. A published test cannot be deleted: retire it first.') })));
    const passageRow = (p) => h('tr', { class: p.status === 'published' ? '' : 'off' },
      h('td', { class: 'mono', text: p.id }), h('td', { class: 'sentence', text: p.title }), h('td', { text: typeName(p.taskType), title: p.taskType }),
      h('td', { text: p.cefrLevel + ' · ' + p.accent }), h('td', { text: fmtSeconds(p.durationMs) + ' · ' + p.questions + (p.questions === 1 ? ' question' : ' questions') }),
      h('td', { text: (p.usedBy || []).length ? (p.usedBy.length === 1 ? '1 test' : p.usedBy.length + ' tests') : '—', title: (p.usedBy || []).join('\n') }),
      h('td', {}, statusSelect('passages', p)),
      h('td', { class: 'actions' },
        h('button', { class: 'btn small', text: 'Play', onclick: (e) => togglePlay(p.audioUrl, e.target) }),
        h('a', { class: 'btn small', href: '#/listening/passage/' + p.id, text: 'Edit' }),
        h('button', { class: 'btn small danger', text: 'Delete', onclick: () => confirmDelete('passages', p, 'Recording',
          (p.usedBy || []).length ? 'These tests use it: ' + p.usedBy.join(', ') + '. Delete them, or remove it from them, first.'
            : 'The recording, its questions and its audio file are removed. A published recording cannot be deleted: retire it first.') })));

    const items = isTests ? tests : passages;
    const matches = () => items.filter((x) => (!filter.status || x.status === filter.status)
      && (isTests ? (!filter.exam || x.exam === filter.exam) : (!filter.type || x.taskType === filter.type) && (!filter.level || x.cefrLevel === filter.level))
      && (!filter.q || [x.id, x.title, isTests ? label(EXAMS, x.exam) : typeName(x.taskType) + ' ' + (x.usedBy || []).join(' ')].join(' ').toLowerCase().includes(filter.q)));

    // Deletes one by one: each keeps its own checks (a published item or a recording still in a test is refused).
    function deleteRetired(list) {
      const kind = isTests ? 'tests' : 'passages';
      const what = isTests ? 'tests' : 'recordings';
      const go = h('button', { class: 'btn danger', type: 'submit', text: 'Delete ' + list.length + ' ' + what });
      const error = h('div', { class: 'error', role: 'alert', hidden: true });
      const d = dialog('Delete ' + list.length + ' retired ' + what + '?',
        h('p', { text: isTests ? 'They are removed for good. Their recordings stay.' : 'They are removed for good, with their questions and audio files. A recording a test still uses is skipped: delete the test first.' }),
        h('p', { class: 'small muted mono', text: list.map((x) => x.id).join(', ') }), error,
        h('div', { class: 'row' }, go, h('button', { class: 'btn', type: 'button', text: 'Cancel', onclick: () => d.close() })));
      d.querySelector('form').addEventListener('submit', async (e) => {
        e.preventDefault(); go.disabled = true;
        const refused = [];
        for (const x of list) {
          go.textContent = 'Deleting ' + x.id + '…';
          try { await api(`/listening/${kind}/${x.id}`, { method: 'DELETE', headers: { 'X-Confirm-Delete': x.id } }); } catch (err) { refused.push(x.id + ': ' + err.message); }
        }
        if (refused.length) { error.textContent = (list.length - refused.length) + ' deleted. Not deleted: ' + refused.join(' · '); error.hidden = false; go.hidden = true; d.addEventListener('close', route, { once: true }); }
        else { d.close(); toast(list.length + ' ' + what + ' deleted'); route(); }
      });
    }

    function draw() {
      const all = matches();
      const pages = Math.max(1, Math.ceil(all.length / filter.size));
      filter.page = Math.min(filter.page, pages);
      const shown = all.slice((filter.page - 1) * filter.size, filter.page * filter.size);
      const retired = all.filter((x) => x.status === 'retired');
      const go = (n) => { filter.page = Math.min(Math.max(1, n), pages); draw(); };
      const sizeBox = h('select', { 'aria-label': 'Rows per page', onchange: (e) => { filter.size = Number(e.target.value); filter.page = 1; draw(); } },
        [25, 50, 100, 250, 500].map((n) => h('option', { value: String(n), selected: n === filter.size, text: n + ' per page' })));
      const pager = () => h('div', { class: 'pager' },
        h('button', { class: 'btn small', text: 'Previous', disabled: filter.page <= 1, onclick: () => go(filter.page - 1) }),
        h('span', { class: 'muted small', text: 'Page ' + filter.page + ' of ' + pages }),
        h('button', { class: 'btn small', text: 'Next', disabled: filter.page >= pages, onclick: () => go(filter.page + 1) }));
      const head = isTests ? ['Id', 'Title', 'Exam', 'Kind', 'Content', 'Time', 'Status', ''] : ['Id', 'Title', 'Type', 'Level', 'Content', 'Used by', 'Status', ''];
      const rows = shown.map(isTests ? testRow : passageRow);
      body.replaceChildren(
        h('div', { class: 'row between' },
          h('span', { class: 'muted small', text: all.length + ' of ' + items.length + (isTests ? ' tests' : ' recordings') + ' match' }),
          h('div', { class: 'row' }, sizeBox, pager(),
            h('button', { class: 'btn small danger', text: 'Delete the ' + retired.length + ' retired that match', disabled: retired.length === 0, onclick: () => deleteRetired(retired) }))),
        h('div', { class: 'scroll' }, h('table', {}, h('thead', {}, h('tr', {}, head.map((t) => h('th', { text: t })))),
          h('tbody', {}, rows.length ? rows : h('tr', {}, h('td', { colspan: String(head.length), class: 'muted',
            text: items.length ? 'Nothing matches.' : isTests ? 'No tests yet. Create one from recordings.' : 'No recordings yet.' }))))),
        h('div', { class: 'row' }, pager()));
    }

    const search = h('input', { type: 'search', placeholder: isTests ? 'Search id, title or exam' : 'Search id, title, type or test', 'aria-label': 'Search',
      oninput: (e) => { filter.q = e.target.value.trim().toLowerCase(); filter.page = 1; draw(); } });
    const pick = (name, options, key) => { const el = select(name, options, ''); el.addEventListener('change', () => { filter[key] = el.value; filter.page = 1; draw(); }); return el; };
    const usedTypes = [...new Set(passages.map((p) => p.taskType))].map((c) => [c, typeName(c)]).sort((a, b) => a[1].localeCompare(b[1]));
    const filters = isTests
      ? [search, pick('Exam', [['', 'All exams'], ...EXAMS.filter(([v]) => tests.some((t) => t.exam === v))], 'exam'), pick('Status', [['', 'Any status'], ...STATUSES], 'status')]
      : [search, pick('Type', [['', 'All types'], ...usedTypes], 'type'), pick('Level', [['', 'All levels'], ...LEVELS.map((l) => [l, l])], 'level'), pick('Status', [['', 'Any status'], ...STATUSES], 'status')];
    draw();

    shell('features',
      h('div', { class: 'crumbs' }, h('a', { href: '#/', text: 'Features' }), ' / Listening'),
      h('div', { class: 'row between' },
        h('div', {}, h('h1', { text: 'Listening' }), h('p', { class: 'muted', text: 'Tests and the recordings they use. Learners only see published tests whose recordings are all published.' })),
        h('div', { class: 'row' }, h('a', { class: 'btn', href: '#/listening/passage/new', text: 'New recording' }), h('a', { class: 'btn primary', href: '#/listening/test/new', text: 'New test' }))),
      h('section', { class: 'card' }, h('div', { class: 'tiles' }, tile(tests.length, 'Tests'), tile(published, 'Published tests'), tile(passages.length, 'Recordings'),
        tile(passages.reduce((n, p) => n + p.questions, 0), 'Questions'))),
      h('div', { class: 'tabs', role: 'tablist' },
        h('a', { href: '#/listening', 'aria-current': isTests ? 'page' : null, text: 'Tests' }),
        h('a', { href: '#/listening/passages', 'aria-current': isTests ? null : 'page', text: 'Recordings' })),
      h('section', { class: 'card' }, h('div', { class: 'filters' }, filters), body),
      unusedFilesCard());
  }

  // Files in the bucket that no recording points to: left by content removed in a migration, or by an upload whose save failed.
  function unusedFilesCard() {
    const out = h('div', {});
    const find = h('button', { class: 'btn', type: 'button', text: 'Find unused files' });
    const mb = (b) => (b / 1e6).toFixed(1) + ' MB';
    find.addEventListener('click', async () => {
      find.disabled = true; out.replaceChildren(h('p', { class: 'muted', text: 'Looking through the bucket…' }));
      try {
        const r = await api('/listening/unused-files');
        if (!r.files.length) { out.replaceChildren(h('p', { class: 'muted', text: 'No unused files. Every file under listening/ belongs to a recording.' })); return; }
        const del = h('button', { class: 'btn danger', type: 'button', text: 'Delete these ' + r.files.length + ' files' });
        del.addEventListener('click', () => {
          const go = h('button', { class: 'btn danger', type: 'submit', text: 'Delete for good' });
          const error = h('div', { class: 'error', role: 'alert', hidden: true });
          const d = dialog('Delete ' + r.files.length + ' unused files?', h('p', { text: 'They are removed from the bucket for good (' + mb(r.bytes) + '). The list is checked again first, so a file a recording uses now is kept.' }), error,
            h('div', { class: 'row' }, go, h('button', { class: 'btn', type: 'button', text: 'Cancel', onclick: () => d.close() })));
          d.querySelector('form').addEventListener('submit', async (e) => {
            e.preventDefault(); go.disabled = true;
            try {
              const res = await api('/listening/unused-files', { method: 'DELETE' });
              d.close(); toast(res.failed ? res.deleted + ' files deleted, ' + res.failed + ' could not be. Try again' : res.deleted + ' files deleted (' + mb(res.bytes) + ')', res.failed > 0);
              out.replaceChildren(); find.click();
            } catch (err) { error.textContent = err.message; error.hidden = false; go.disabled = false; }
          });
        });
        out.replaceChildren(h('p', { text: r.files.length + ' files, ' + mb(r.bytes) + '. Files uploaded in the last hour are not listed.' }),
          h('div', { class: 'scroll' }, h('table', {}, h('thead', {}, h('tr', {}, ['File', 'Size', 'Uploaded'].map((t) => h('th', { text: t })))),
            h('tbody', {}, r.files.map((f) => h('tr', {}, h('td', { class: 'mono', text: f.key }), h('td', { text: (f.bytes / 1000).toFixed(0) + ' KB' }),
              h('td', { text: new Date(f.lastModified).toLocaleString() })))))),
          h('div', { class: 'row' }, del));
      } catch (err) { out.replaceChildren(h('div', { class: 'error', role: 'alert', text: err.message })); } finally { find.disabled = false; }
    });
    return h('section', { class: 'card' }, h('h2', { text: 'Unused files' }),
      h('p', { class: 'muted', text: 'Audio and pictures in the bucket that no recording uses, such as files of content removed in an update. Deleting a recording here removes its own files already.' }),
      h('div', { class: 'row' }, find), out);
  }

  let playingUrl = null;
  player.addEventListener('ended', () => { playingUrl = null; document.querySelectorAll('[data-play]').forEach((b) => { b.textContent = 'Play'; }); });
  function togglePlay(url, button) {
    document.querySelectorAll('[data-play]').forEach((b) => { b.textContent = 'Play'; });
    if (playingUrl === url) { player.pause(); playingUrl = null; return; }
    button.dataset.play = '1'; button.textContent = 'Stop';
    player.src = url; playingUrl = url;
    player.play().catch(() => { toast('The browser could not play this file', true); button.textContent = 'Play'; playingUrl = null; });
  }

  // ───────────── recording editor ─────────────

  async function viewPassageEditor(id) {
    shell('features', h('p', { class: 'muted', text: 'Loading…' }));
    const old = id ? await api('/listening/passages/' + id) : null;
    const st = old ? fromDetail(old) : { id: '', title: '', taskType: 'listen_comprehension', accent: 'US', cefr: 'B1', topics: '', durationMs: 0,
      lines: [{ speaker: '', text: '', start: 0, end: 0 }], questions: [] };
    let newFile = null;
    let previewUrl = old ? old.audioUrl : null;

    const error = h('div', { class: 'error', role: 'alert', hidden: true });
    const idInput = h('input', { value: st.id, maxlength: '64', pattern: '[a-z0-9][a-z0-9\\-]{0,63}', required: true, readonly: !!old, placeholder: 'ls-ielts-example', oninput: (e) => { st.id = e.target.value.trim(); } });
    const title = h('input', { value: st.title, maxlength: '120', required: true, oninput: (e) => { st.title = e.target.value; } });
    const type = select('Type', TASK_TYPES, st.taskType); type.addEventListener('change', () => { st.taskType = type.value; });
    const accent = h('input', { value: st.accent, list: 'accents', maxlength: '64', required: true, oninput: (e) => { st.accent = e.target.value.trim(); } });
    const level = select('Level', LEVELS.map((l) => [l, l]), st.cefr); level.addEventListener('change', () => { st.cefr = level.value; });
    const topics = h('input', { value: st.topics, maxlength: '300', placeholder: 'workplace, travel', oninput: (e) => { st.topics = e.target.value; } });

    const preview = h('audio', { controls: true, preload: 'metadata' });
    if (previewUrl) preview.src = previewUrl;
    const length = h('span', { class: 'small muted', text: st.durationMs ? 'Length ' + fmtSeconds(st.durationMs) : 'No audio chosen yet' });
    const fileInput = h('input', { type: 'file', accept: '.mp3,.m4a,audio/mpeg,audio/mp4', 'aria-label': 'Audio file' });
    fileInput.addEventListener('change', () => {
      const f = fileInput.files[0];
      if (!f) return;
      if (!/\.(mp3|m4a)$/i.test(f.name)) { toast('Choose an .mp3 or .m4a file', true); fileInput.value = ''; return; }
      if (f.size > 8_000_000) { toast('The file is larger than 8 MB', true); fileInput.value = ''; return; }
      newFile = f;
      if (previewUrl && newFile) URL.revokeObjectURL(previewUrl);
      previewUrl = URL.createObjectURL(f);
      preview.src = previewUrl;
      preview.addEventListener('loadedmetadata', () => {
        st.durationMs = Math.round(preview.duration * 1000);
        length.textContent = 'Length ' + fmtSeconds(st.durationMs) + ' · new file ' + f.name;
      }, { once: true });
    });

    const linesBox = h('div', { class: 'stack' });
    const questionsBox = h('div', { class: 'stack' });

    function moveItem(list, i, d, redraw) {
      const j = i + d;
      if (j < 0 || j >= list.length) return;
      [list[i], list[j]] = [list[j], list[i]]; redraw();
    }

    function drawLines() {
      linesBox.replaceChildren(
        h('div', { class: 'line-head small muted' }, h('span', { text: '#' }), h('span', { text: 'Speaker' }), h('span', { text: 'Text' }), h('span', { text: 'Start (s)' }), h('span', { text: 'End (s)' }), h('span', {})),
        ...st.lines.map((l, i) => {
          const start = h('input', { type: 'number', step: '0.01', min: '0', value: String(l.start), 'aria-label': 'Start of line ' + (i + 1), oninput: (e) => { l.start = e.target.value; } });
          const end = h('input', { type: 'number', step: '0.01', min: '0', value: String(l.end), 'aria-label': 'End of line ' + (i + 1), oninput: (e) => { l.end = e.target.value; } });
          const now = (input, key) => () => { l[key] = Math.round(preview.currentTime * 100) / 100; input.value = String(l[key]); };
          return h('div', { class: 'line-row' },
            h('span', { class: 'mono', text: String(i + 1) }),
            h('input', { value: l.speaker, maxlength: '40', placeholder: '(none)', 'aria-label': 'Speaker of line ' + (i + 1), oninput: (e) => { l.speaker = e.target.value; } }),
            h('textarea', { rows: '2', maxlength: '800', 'aria-label': 'Text of line ' + (i + 1), value: l.text, oninput: (e) => { l.text = e.target.value; } }),
            h('div', { class: 'time' }, start, h('button', { class: 'btn small', type: 'button', text: 'Now', title: 'Use the player\'s current time', onclick: now(start, 'start') })),
            h('div', { class: 'time' }, end, h('button', { class: 'btn small', type: 'button', text: 'Now', title: 'Use the player\'s current time', onclick: now(end, 'end') })),
            h('div', { class: 'actions' },
              h('button', { class: 'btn small', type: 'button', text: '↑', 'aria-label': 'Move up', onclick: () => moveItem(st.lines, i, -1, redrawAll) }),
              h('button', { class: 'btn small', type: 'button', text: '↓', 'aria-label': 'Move down', onclick: () => moveItem(st.lines, i, 1, redrawAll) }),
              h('button', { class: 'btn small danger', type: 'button', text: '×', 'aria-label': 'Remove line', disabled: st.lines.length === 1, onclick: () => { st.lines.splice(i, 1); fixEvidence(); redrawAll(); } })));
        }));
    }

    const fixEvidence = () => st.questions.forEach((q) => { q.from = Math.min(q.from, st.lines.length - 1); q.to = Math.min(Math.max(q.to, q.from), st.lines.length - 1); });
    const redrawAll = () => { drawLines(); drawQuestions(); };

    function estimateTimings() {
      if (!st.durationMs) { toast('Choose the audio first, so the length is known', true); return; }
      const total = st.lines.reduce((n, l) => n + Math.max(1, l.text.length), 0);
      const gap = Math.min(0.5, (st.durationMs / 1000) * 0.03);
      const usable = st.durationMs / 1000 - gap * st.lines.length;
      let t = 0;
      for (const l of st.lines) {
        const d = (Math.max(1, l.text.length) / total) * usable;
        l.start = Math.round(t * 100) / 100; l.end = Math.round((t + d) * 100) / 100; t += d + gap;
      }
      drawLines();
      toast('Timings estimated from the text length. Fine-tune them with the player and the Now buttons.');
    }

    function newQuestionId() {
      for (let n = 1; ; n++) { const c = (st.id || 'q') + '-' + n; if (!st.questions.some((q) => q.id === c)) return c; }
    }

    function addQuestion() {
      st.questions.push({ id: newQuestionId(), engine: 'MULTIPLE_CHOICE', prompt: '', options: [{ id: 'a', text: '' }, { id: 'b', text: '' }, { id: 'c', text: '' }],
        correct: [], slots: [{ label: '', answers: '' }], matches: [{ label: '', answer: '' }], dictation: '', explanation: '', from: 0, to: 0 });
      drawQuestions();
    }

    function drawQuestions() {
      questionsBox.replaceChildren(...st.questions.map((q, i) => questionCard(q, i)),
        h('div', { class: 'row' }, h('button', { class: 'btn', type: 'button', text: 'Add a question', onclick: addQuestion })));
    }

    function questionCard(q, i) {
      const lineOptions = st.lines.map((l, n) => [String(n), (n + 1) + '. ' + l.text.slice(0, 50)]);
      const from = select('First line with the answer', lineOptions, String(q.from)); from.addEventListener('change', () => { q.from = Number(from.value); if (q.to < q.from) q.to = q.from; drawQuestions(); });
      const to = select('Last line with the answer', lineOptions, String(q.to)); to.addEventListener('change', () => { q.to = Number(to.value); if (q.to < q.from) q.from = q.to; drawQuestions(); });
      const engine = select('Question type', ENGINES, q.engine);
      engine.addEventListener('change', () => {
        q.engine = engine.value;
        if (q.engine === 'TRUE_FALSE_NG') { q.options = [{ id: 'a', text: 'True' }, { id: 'b', text: 'False' }, { id: 'c', text: 'Not given' }]; q.correct = []; }
        if (q.engine === 'DICTATION') q.prompt ||= 'Type the sentence you hear.';
        drawQuestions();
      });
      const body = [];
      const words = q.engine === 'SELECT_WORDS';
      const long = words || q.engine === 'FILL_BLANKS';
      const numbered = h('p', { class: 'small muted mono' });
      const number = () => { numbered.textContent = q.prompt.split(/\s+/).filter(Boolean).map((w, n) => n + ':' + w).join('  '); };
      body.push(field(words ? 'The transcript as shown, with the changed words in it' : 'Question',
        h('textarea', { rows: words ? '5' : '2', maxlength: long ? '1500' : '500', value: q.prompt, oninput: (e) => { q.prompt = e.target.value; if (words) number(); } })));
      if (words) {
        number();
        body.push(numbered, field('Positions of the changed words (numbers above, separated by commas)',
          h('input', { value: q.correct.join(', '), oninput: (e) => { q.correct = e.target.value.split(',').map((x) => x.trim()).filter(Boolean); } }),
          'Each right word earns a point and each wrong one costs a point. A recording with this question can only be used by mock tests.'));
      }
      if (q.engine === 'MULTIPLE_CHOICE' || q.engine === 'TRUE_FALSE_NG' || q.engine === 'MATCHING') body.push(optionsEditor(q));
      if (q.engine === 'MULTIPLE_CHOICE' || q.engine === 'TRUE_FALSE_NG') {
        body.push(h('p', { class: 'small muted', text: 'Tick every correct option. Learners are told how many to pick.' }));
      }
      if (q.engine === 'FILL_BLANKS') body.push(slotsEditor(q));
      if (q.engine === 'MATCHING') body.push(matchesEditor(q));
      if (q.engine === 'DICTATION') body.push(field('The sentence (one accepted version per line)', h('textarea', { rows: '2', maxlength: '600', value: q.dictation, oninput: (e) => { q.dictation = e.target.value; } }),
        'Spelling and capital letters do not change the score.'));
      if (q.engine === 'WRITTEN_RESPONSE') body.push(field('Points a good answer covers (one per line; words that show it separated by |)', h('textarea', { rows: '3', maxlength: '1200', value: q.dictation, oninput: (e) => { q.dictation = e.target.value; } }),
        'Optional. A recording with a written answer can only be used by mock tests, not by a listening test.'));
      body.push(field('Explanation shown after answering', h('textarea', { rows: '2', maxlength: '1500', value: q.explanation, oninput: (e) => { q.explanation = e.target.value; } })));
      body.push(h('div', { class: 'upfields' }, from, to));
      return h('div', { class: 'qcard' },
        h('div', { class: 'row between' }, h('b', { text: 'Question ' + (i + 1) }),
          h('div', { class: 'actions' },
            h('button', { class: 'btn small', type: 'button', text: '↑', 'aria-label': 'Move up', onclick: () => moveItem(st.questions, i, -1, drawQuestions) }),
            h('button', { class: 'btn small', type: 'button', text: '↓', 'aria-label': 'Move down', onclick: () => moveItem(st.questions, i, 1, drawQuestions) }),
            h('button', { class: 'btn small danger', type: 'button', text: 'Remove', onclick: () => { st.questions.splice(i, 1); drawQuestions(); } }))),
        h('div', { class: 'upfields' },
          field('Id', h('input', { value: q.id, maxlength: '64', pattern: '[a-z0-9][a-z0-9\\-]{0,63}', required: true, oninput: (e) => { q.id = e.target.value.trim(); } })), field('Type', engine)),
        body);
    }

    function optionsEditor(q) {
      const box = h('div', { class: 'stack' });
      const draw = () => box.replaceChildren(...q.options.map((o, n) => h('div', { class: 'opt-row' },
        q.engine === 'MATCHING' ? h('span', { class: 'mono', text: o.id }) : h('input', { type: 'checkbox', 'aria-label': 'Option ' + o.id + ' is correct', checked: q.correct.includes(o.id),
          onchange: (e) => { q.correct = e.target.checked ? [...q.correct, o.id] : q.correct.filter((x) => x !== o.id); } }),
        h('input', { value: o.text, maxlength: '300', 'aria-label': 'Text of option ' + o.id, placeholder: 'Option ' + o.id.toUpperCase(), oninput: (e) => { o.text = e.target.value; } }),
        h('button', { class: 'btn small danger', type: 'button', text: '×', 'aria-label': 'Remove option', disabled: q.options.length <= 2, onclick: () => {
          const [gone] = q.options.splice(n, 1); q.correct = q.correct.filter((x) => x !== gone.id); q.matches.forEach((m) => { if (m.answer === gone.id) m.answer = ''; }); drawQuestions();
        } }))),
        h('div', {}, h('button', { class: 'btn small', type: 'button', text: 'Add an option', disabled: q.options.length >= 10, onclick: () => {
          const next = [...OPTION_IDS].find((c) => !q.options.some((o) => o.id === c)); q.options.push({ id: next, text: '' }); drawQuestions();
        } })));
      draw();
      return h('div', {}, h('b', { class: 'small', text: q.engine === 'MATCHING' ? 'Options to match with' : 'Options' }), box);
    }

    function slotsEditor(q) {
      const box = h('div', { class: 'stack' });
      box.replaceChildren(h('b', { class: 'small', text: 'Gaps' }), ...q.slots.map((s, n) => h('div', { class: 'upfields' },
        field('Label ' + (n + 1), h('input', { value: s.label, maxlength: '120', placeholder: 'Surname', oninput: (e) => { s.label = e.target.value; } })),
        field('Accepted answers (one per line)', h('textarea', { rows: '2', maxlength: '600', value: s.answers, oninput: (e) => { s.answers = e.target.value; } })),
        h('div', {}, h('button', { class: 'btn small danger', type: 'button', text: 'Remove gap', disabled: q.slots.length <= 1, onclick: () => { q.slots.splice(n, 1); drawQuestions(); } })))),
        h('div', {}, h('button', { class: 'btn small', type: 'button', text: 'Add a gap', disabled: q.slots.length >= 20, onclick: () => { q.slots.push({ label: '', answers: '' }); drawQuestions(); } })));
      return box;
    }

    function matchesEditor(q) {
      const choices = [['', 'Choose…'], ...q.options.map((o) => [o.id, o.id.toUpperCase() + '. ' + o.text.slice(0, 40)])];
      return h('div', { class: 'stack' }, h('b', { class: 'small', text: 'Items to match' }), ...q.matches.map((m, n) => h('div', { class: 'upfields' },
        field('Item ' + (n + 1), h('input', { value: m.label, maxlength: '120', oninput: (e) => { m.label = e.target.value; } })),
        (() => { const s = select('Correct option', choices, m.answer); s.addEventListener('change', () => { m.answer = s.value; }); return field('Correct option', s); })())),
        h('div', { class: 'row' },
          h('button', { class: 'btn small', type: 'button', text: 'Add an item', onclick: () => { q.matches.push({ label: '', answer: '' }); drawQuestions(); } }),
          h('button', { class: 'btn small', type: 'button', text: 'Remove last item', disabled: q.matches.length <= 1, onclick: () => { q.matches.pop(); drawQuestions(); } })));
    }

    function payload() {
      if (!ID.test(st.id)) throw new Error('The id must be lowercase letters, digits and hyphens.');
      if (!newFile && !old) throw new Error('Choose the audio file.');
      if (!st.durationMs) throw new Error('The length of the audio is not known yet. Wait for the file to load, or choose it again.');
      const lines = st.lines.map((l, i) => {
        if (!l.text.trim()) throw new Error('Line ' + (i + 1) + ' has no text.');
        const startMs = ms(l.start), endMs = ms(l.end);
        if (!(endMs > startMs)) throw new Error('Line ' + (i + 1) + ' must end after it starts. Use "Estimate timings" or the Now buttons.');
        const line = { text: l.text.trim(), startMs, endMs };
        if (l.speaker.trim()) line.speaker = l.speaker.trim();
        return line;
      });
      const questions = st.questions.map((q, i) => {
        const at = 'Question ' + (i + 1);
        const base = { id: q.id, engine: q.engine, prompt: q.prompt.trim(), explanation: q.explanation.trim(),
          evidenceLines: [q.from, q.to], evidence: { startMs: lines[q.from].startMs, endMs: lines[q.to].endMs } };
        if (q.engine === 'MULTIPLE_CHOICE' || q.engine === 'TRUE_FALSE_NG') {
          if (!q.correct.length) throw new Error(at + ' needs at least one correct option ticked.');
          if (q.options.some((o) => !o.text.trim())) throw new Error(at + ' has an empty option.');
          return { ...base, options: q.options.map((o) => ({ id: o.id, text: o.text.trim() })), selectCount: q.correct.length, key: { correct: q.correct } };
        }
        if (q.engine === 'FILL_BLANKS') {
          const slots = q.slots.map((s) => s.answers.split('\n').map((a) => a.trim()).filter(Boolean));
          if (slots.some((s) => !s.length)) throw new Error(at + ' has a gap with no accepted answer.');
          return { ...base, slotLabels: q.slots.map((s) => s.label.trim() || 'Gap'), key: { slots }, maxScore: slots.length };
        }
        if (q.engine === 'MATCHING') {
          if (q.matches.some((m) => !m.answer || !m.label.trim())) throw new Error(at + ' has an item without a label or a correct option.');
          if (q.options.some((o) => !o.text.trim())) throw new Error(at + ' has an empty option.');
          return { ...base, options: q.options.map((o) => ({ id: o.id, text: o.text.trim() })), slotLabels: q.matches.map((m) => m.label.trim()),
            key: { slots: q.matches.map((m) => [m.answer]) }, maxScore: q.matches.length };
        }
        if (q.engine === 'SELECT_WORDS') {
          if (!q.correct.length || q.correct.some((x) => !/^\d+$/.test(x))) throw new Error(at + ' needs the positions of the changed words, as numbers.');
          return { ...base, key: { correct: q.correct }, maxScore: q.correct.length };
        }
        if (q.engine === 'WRITTEN_RESPONSE') {
          const points = q.dictation.split('\n').map((l) => l.split('|').map((w) => w.trim()).filter(Boolean)).filter((p) => p.length);
          return { ...base, key: { slots: points } };
        }
        const answers = q.dictation.split('\n').map((a) => a.trim()).filter(Boolean);
        if (!answers.length) throw new Error(at + ' needs the sentence.');
        return { ...base, key: { slots: [answers] } };
      });
      const name = newFile ? newFile.name.replace(/[^A-Za-z0-9._-]/g, '_') : 'keep.m4a';
      const passage = { id: st.id, taskType: st.taskType, title: st.title.trim(), accent: st.accent, cefrLevel: st.cefr,
        topics: st.topics.split(',').map((t) => t.trim()).filter(Boolean), transcript: lines, audio: name, durationMs: st.durationMs, questions };
      return { json: JSON.stringify({ passages: [passage], tests: [] }), name };
    }

    const save = h('button', { class: 'btn primary', type: 'submit', text: old ? 'Save changes' : 'Create recording' });
    const form = h('form', { class: 'stack', onsubmit: async (e) => {
      e.preventDefault(); error.hidden = true; save.disabled = true;
      try {
        const { json, name } = payload();
        const data = new FormData();
        data.append('bundle', new Blob([json], { type: 'application/json' }), 'recording.json');
        if (newFile) data.append('audio', newFile, name);
        await api(old ? '/listening/passages/' + st.id : '/listening/passages', { method: old ? 'PUT' : 'POST', form: data });
        toast(st.id + (old ? ' saved' : ' created as a draft'));
        location.hash = '#/listening/passages';
      } catch (err) { error.textContent = err.message; error.hidden = false; error.scrollIntoView({ block: 'center' }); save.disabled = false; }
    } },
      h('datalist', { id: 'accents' }, ACCENTS.map((a) => h('option', { value: a }))),
      h('section', { class: 'card' }, h('h2', { text: 'The recording' }),
        h('div', { class: 'upfields' }, field('Id', idInput, old ? 'The id cannot change.' : 'Lowercase letters, digits and hyphens.'), field('Title', title),
          field('Type', type), field('Accent', accent), field('Level', level), field('Topics', topics, 'Separate with commas.'))),
      h('section', { class: 'card' }, h('h2', { text: 'Audio' }),
        h('p', { class: 'small muted', text: 'MP3 or M4A, up to 8 MB. ' + (old ? 'Leave this empty to keep the current file.' : '') }),
        fileInput, preview, length),
      h('section', { class: 'card' }, h('h2', { text: 'Transcript' }),
        h('p', { class: 'small muted', text: 'One line per sentence or turn. Start and end are seconds in the audio; play the audio and press Now on the right line. They drive the highlighted transcript and the "listen to the answer" button.' }),
        linesBox,
        h('div', { class: 'row' },
          h('button', { class: 'btn', type: 'button', text: 'Add a line', onclick: () => { const last = st.lines[st.lines.length - 1]; st.lines.push({ speaker: '', text: '', start: last ? last.end : 0, end: last ? last.end : 0 }); drawLines(); } }),
          h('button', { class: 'btn', type: 'button', text: 'Estimate timings from the text', onclick: estimateTimings }))),
      h('section', { class: 'card' }, h('h2', { text: 'Questions' }), questionsBox),
      error,
      h('div', { class: 'row' }, save, h('a', { class: 'btn', href: '#/listening/passages', text: 'Cancel' })));
    drawLines(); drawQuestions();
    shell('features', crumbs(old ? 'Edit ' + old.id : 'New recording'),
      h('div', {}, h('h1', { text: old ? 'Edit recording' : 'New recording' }),
        old ? h('p', { class: 'muted' }, 'Status: ', statusChip(old.status), old.usedBy.length ? ' · used by ' + old.usedBy.join(', ') : ' · not used by any test yet') : h('p', { class: 'muted', text: 'It starts as a draft. Publish it from the list when you are happy with it.' })),
      form);
  }

  function fromDetail(d) {
    return { id: d.id, title: d.title, taskType: d.taskType, accent: d.accent, cefr: d.cefrLevel, topics: d.topics.join(', '), durationMs: d.durationMs,
      lines: d.transcript.map((l) => ({ speaker: l.speaker || '', text: l.text, start: seconds(l.startMs), end: seconds(l.endMs) })),
      questions: d.questions.map((q) => {
        const slots = q.key.slots || [];
        return { id: q.id, engine: q.engine, prompt: q.prompt, explanation: q.explanation,
          options: q.options.length ? q.options.map((o) => ({ id: o.id, text: o.text })) : [{ id: 'a', text: '' }, { id: 'b', text: '' }],
          correct: q.key.correct || [],
          slots: q.engine === 'FILL_BLANKS' ? slots.map((s, i) => ({ label: q.slotLabels[i] || '', answers: s.join('\n') })) : [{ label: '', answers: '' }],
          matches: q.engine === 'MATCHING' ? slots.map((s, i) => ({ label: q.slotLabels[i] || '', answer: s[0] || '' })) : [{ label: '', answer: '' }],
          dictation: q.engine === 'DICTATION' ? (slots[0] || []).join('\n') : q.engine === 'WRITTEN_RESPONSE' ? slots.map((p) => p.join(' | ')).join('\n') : '',
          from: q.evidenceLines ? q.evidenceLines[0] : 0, to: q.evidenceLines ? q.evidenceLines[1] : 0 };
      }) };
  }

  // ───────────── test editor ─────────────

  async function viewTestEditor(id) {
    shell('features', h('p', { class: 'muted', text: 'Loading…' }));
    const [old, passages] = await Promise.all([id ? api('/listening/tests/' + id) : null, api('/listening/passages')]);
    const st = old ? { id: old.id, exam: old.exam, title: old.title, kind: old.kind, minutes: old.timeLimitSec ? String(Math.round(old.timeLimitSec / 6) / 10) : '', formatVersion: old.formatVersion,
      parts: old.parts.map((p) => ({ passageId: p.passageId, title: p.title, instructions: p.instructions || '', replay: p.replayLimit == null ? '' : String(p.replayLimit) })) }
      : { id: '', exam: 'ielts_academic', title: '', kind: 'mini', minutes: '10', formatVersion: '2026-11', parts: [] };
    const known = new Map(passages.map((p) => [p.id, p]));
    const error = h('div', { class: 'error', role: 'alert', hidden: true });
    const partsBox = h('div', { class: 'stack' });

    const exam = h('input', { value: st.exam, list: 'exams', maxlength: '40', required: true, oninput: (e) => { st.exam = e.target.value.trim(); } });
    const kind = select('Kind', [['mini', 'Mini (one part, 5–10 minutes)'], ['full', 'Full (a whole section)']], st.kind); kind.addEventListener('change', () => { st.kind = kind.value; });

    function drawParts() {
      const choices = [['', 'Choose a recording…'], ...passages.map((p) => [p.id, p.title + ' (' + p.id + ', ' + p.status.replace('_', ' ') + ')'])];
      partsBox.replaceChildren(...st.parts.map((p, i) => {
        const pick = select('Recording', choices, p.passageId);
        pick.addEventListener('change', () => { p.passageId = pick.value; if (!p.title.trim() && known.has(pick.value)) p.title = 'Part ' + (i + 1); drawParts(); });
        const info = known.get(p.passageId);
        return h('div', { class: 'qcard' },
          h('div', { class: 'row between' }, h('b', { text: 'Part ' + (i + 1) }),
            h('div', { class: 'actions' },
              h('button', { class: 'btn small', type: 'button', text: '↑', 'aria-label': 'Move up', onclick: () => { if (i > 0) { [st.parts[i - 1], st.parts[i]] = [st.parts[i], st.parts[i - 1]]; drawParts(); } } }),
              h('button', { class: 'btn small', type: 'button', text: '↓', 'aria-label': 'Move down', onclick: () => { if (i < st.parts.length - 1) { [st.parts[i + 1], st.parts[i]] = [st.parts[i], st.parts[i + 1]]; drawParts(); } } }),
              h('button', { class: 'btn small danger', type: 'button', text: 'Remove', onclick: () => { st.parts.splice(i, 1); drawParts(); } }))),
          h('div', { class: 'upfields' }, field('Recording', pick),
            field('Part title', h('input', { value: p.title, maxlength: '80', required: true, oninput: (e) => { p.title = e.target.value; } })),
            field('Instructions', h('textarea', { rows: '2', maxlength: '300', value: p.instructions, oninput: (e) => { p.instructions = e.target.value; } })),
            field('Replays allowed', h('input', { type: 'number', min: '1', max: '9', value: p.replay, placeholder: 'unlimited', oninput: (e) => { p.replay = e.target.value; } }), 'Empty means unlimited. Exams usually allow 1.')),
          info ? h('p', { class: 'small muted', text: info.questions + ' questions · ' + fmtSeconds(info.durationMs) + ' · ' + info.accent }) : null);
      }), h('div', { class: 'row' }, h('button', { class: 'btn', type: 'button', text: 'Add a part', onclick: () => { st.parts.push({ passageId: '', title: 'Part ' + (st.parts.length + 1), instructions: '', replay: '1' }); drawParts(); } })));
    }

    const save = h('button', { class: 'btn primary', type: 'submit', text: old ? 'Save changes' : 'Create test' });
    const form = h('form', { class: 'stack', onsubmit: async (e) => {
      e.preventDefault(); error.hidden = true; save.disabled = true;
      try {
        if (!ID.test(st.id)) throw new Error('The id must be lowercase letters, digits and hyphens.');
        if (!st.parts.length) throw new Error('Add at least one part.');
        if (st.parts.some((p) => !p.passageId)) throw new Error('Choose a recording for every part.');
        const minutes = st.minutes === '' ? null : Math.round(Number(st.minutes) * 60);
        const body = { id: st.id, exam: st.exam, title: st.title.trim(), kind: st.kind, timeLimitSec: minutes, formatVersion: st.formatVersion || '2026-11',
          parts: st.parts.map((p) => ({ passageId: p.passageId, title: p.title.trim(), instructions: p.instructions.trim(), replayLimit: p.replay === '' ? null : Number(p.replay) })) };
        await api(old ? '/listening/tests/' + st.id : '/listening/tests', { method: old ? 'PUT' : 'POST', json: body });
        toast(st.id + (old ? ' saved' : ' created as a draft'));
        location.hash = '#/listening';
      } catch (err) { error.textContent = err.message; error.hidden = false; save.disabled = false; }
    } },
      h('datalist', { id: 'exams' }, EXAMS.map(([v, t]) => h('option', { value: v, label: t }))),
      h('section', { class: 'card' }, h('h2', { text: 'The test' }),
        h('div', { class: 'upfields' },
          field('Id', h('input', { value: st.id, maxlength: '64', required: true, readonly: !!old, placeholder: 'toeic-listening-set-2', oninput: (e) => { st.id = e.target.value.trim(); } }), old ? 'The id cannot change.' : 'Lowercase letters, digits and hyphens.'),
          field('Title', h('input', { value: st.title, maxlength: '120', required: true, oninput: (e) => { st.title = e.target.value; } })),
          field('Exam', exam, 'The code the app filters by, such as ielts_academic or toeic_lr.'), field('Kind', kind),
          field('Time limit (minutes)', h('input', { type: 'number', min: '0.5', max: '240', step: '0.5', value: st.minutes, placeholder: 'none', oninput: (e) => { st.minutes = e.target.value; } })))),
      h('section', { class: 'card' }, h('h2', { text: 'Parts' }), h('p', { class: 'small muted', text: 'Each part plays one recording and asks its questions, in this order.' }), partsBox),
      error, h('div', { class: 'row' }, save, h('a', { class: 'btn', href: '#/listening', text: 'Cancel' })));
    drawParts();
    shell('features', crumbs(old ? 'Edit ' + old.id : 'New test'),
      h('div', {}, h('h1', { text: old ? 'Edit test' : 'New test' }),
        old ? h('p', { class: 'muted' }, 'Status: ', statusChip(old.status), ' · change it from the list.') : h('p', { class: 'muted', text: 'It starts as a draft. Publish the recordings first, then the test.' })),
      form);
  }

  return { viewListening, viewPassageEditor, viewTestEditor };
}
