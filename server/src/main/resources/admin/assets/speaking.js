// Speaking prompts in the admin dashboard: the list, the editor and the import of speaking.json.
// Like admin.js: no framework, and everything from the server goes on the page with textContent only.
const STATUSES = [['draft', 'Draft'], ['in_review', 'In review'], ['published', 'Published'], ['retired', 'Retired']];
const TASKS = [['read_aloud', 'Read aloud'], ['speak_topic', 'Speak on a topic'], ['interview', 'Interview question'], ['cue_card', 'Cue card (long turn)'],
  ['situation', 'Situation (role play)'], ['short_answer', 'Short answer'], ['opposite', 'Opposites'], ['sentence_build', 'Sentence build'], ['retell', 'Re-tell']];
const LEVELS = ['A2', 'B1', 'B2', 'C1', 'C2'];
const EXAMS = [['ielts_academic', 'IELTS Academic'], ['ielts_general', 'IELTS General Training'], ['det', 'Duolingo English Test'], ['toefl_ibt', 'TOEFL iBT'],
  ['pte_academic', 'PTE Academic'], ['toeic_speaking', 'TOEIC Speaking'], ['toeic_lr', 'TOEIC'], ['cambridge_b2_first', 'Cambridge B2 First'], ['cambridge_c1_advanced', 'Cambridge C1 Advanced'],
  ['cambridge_c2_proficiency', 'Cambridge C2 Proficiency'], ['svar', 'SVAR Spoken English']];
const ID = /^[a-z0-9][a-z0-9-]{0,63}$/;
// The same limits as the server's quality gate (SpeakingContent); the server has the last word.
const RULES = {
  read_aloud: { words: [8, 80], answers: [0, 0], prep: [0, 60], resp: [10, 120], start: [0, 45], text: 'The passage the learner reads aloud.' },
  speak_topic: { words: [5, 60], answers: [0, 0], prep: [0, 60], resp: [10, 120], start: [15, 45], text: 'The question the learner talks about.' },
  interview: { words: [5, 40], answers: [0, 0], prep: [0, 10], resp: [15, 60], start: [0, 30], text: 'One interview question (IELTS part 1, TOEFL interview).' },
  cue_card: { words: [20, 80], answers: [0, 0], prep: [30, 60], resp: [60, 120], start: [60, 120], text: 'The topic and what the learner should say about it (IELTS part 2, long turn).' },
  situation: { words: [15, 70], answers: [0, 0], prep: [10, 60], resp: [20, 90], start: [30, 60], text: 'A situation the learner responds to, such as a problem to solve or a request to make.' },
  short_answer: { words: [3, 25], answers: [1, 8], prep: [0, 0], resp: [5, 30], start: [0, 10], text: 'A short question with a clear answer.',
    answersHint: 'One accepted answer per line (add the digit form too, such as 7).' },
  opposite: { words: [1, 3], answers: [1, 8], prep: [0, 0], resp: [5, 20], start: [0, 8], text: 'The word the learner reverses.',
    answersHint: 'One accepted opposite per line.' },
  sentence_build: { words: [4, 25], answers: [1, 4], prep: [0, 0], resp: [10, 40], start: [0, 20], text: 'The sentence parts in a scrambled order, separated by " / ".',
    answersHint: 'One correct sentence per line. It must use exactly the words of the parts.' },
  retell: { words: [25, 80], answers: [3, 8], prep: [15, 60], resp: [20, 90], start: [20, 45], text: 'The text the learner reads, then retells. It disappears after the preparation time.',
    answersHint: 'One key idea per line, written: what it says :: keyword|another keyword' },
};
const wordCount = (text) => (text.toLowerCase().match(/[\p{L}\p{N}']+/gu) || []).length;

export function speakingViews({ h, api, shell, toast, dialog, select, route, runWithProgress }) {
  const label = (list, value) => (list.find(([v]) => v === value) || [value, value])[1];
  const field = (text, input, hint) => h('label', {}, text, input, hint ? h('span', { class: 'small muted', text: hint }) : null);
  const crumbs = (...parts) => h('div', { class: 'crumbs' }, h('a', { href: '#/', text: 'Features' }), ' / ', h('a', { href: '#/speaking', text: 'Speaking' }), parts.map((p) => [' / ', p]));

  function statusSelect(item) {
    return h('select', { 'aria-label': 'Status of ' + item.id, onchange: async (e) => {
      try {
        await api(`/speaking/prompts/${item.id}/status`, { method: 'PATCH', json: { status: e.target.value } });
        toast(item.id + ' is now ' + label(STATUSES, e.target.value).toLowerCase());
      } catch (err) { toast(err.message, true); }
      route();
    } }, STATUSES.map(([v, t]) => h('option', { value: v, selected: v === item.status, text: t })));
  }

  function confirmDelete(item) {
    const confirmBox = h('input', { autocomplete: 'off', placeholder: item.id, 'aria-label': 'Type the id to confirm' });
    const go = h('button', { class: 'btn danger', type: 'submit', text: 'Delete for good', disabled: true });
    const error = h('div', { class: 'error', role: 'alert', hidden: true });
    confirmBox.addEventListener('input', () => { go.disabled = confirmBox.value !== item.id; });
    const d = dialog('Delete ' + item.id + '?', h('p', { text: 'The prompt is removed. A published prompt, or one that learners have answered, cannot be deleted: retire it instead.' }),
      h('label', {}, 'Type ' + item.id + ' to confirm', confirmBox), error,
      h('div', { class: 'row' }, go, h('button', { class: 'btn', type: 'button', text: 'Cancel', onclick: () => d.close() })));
    d.querySelector('form').addEventListener('submit', async (e) => {
      e.preventDefault(); go.disabled = true;
      try {
        await api('/speaking/prompts/' + item.id, { method: 'DELETE', headers: { 'X-Confirm-Delete': item.id } });
        d.close(); toast('Prompt deleted'); route();
      } catch (err) { error.textContent = err.message; error.hidden = false; go.disabled = false; }
    });
  }

  function importButton() {
    const file = h('input', { type: 'file', accept: '.json,application/json', multiple: true, hidden: true, 'aria-label': 'Choose speaking JSON files' });
    file.addEventListener('change', async () => {
      let created = 0; let updated = 0;
      try {
        // One file at a time: each is checked as a whole and stored all or nothing.
        for (const chosen of file.files) {
          if (chosen.size > 400000) throw new Error(chosen.name + ' is too large (400 KB at most)');
          const bundle = JSON.parse(await chosen.text());
          const r = await api('/speaking/import', { method: 'POST', json: bundle });
          created += r.created; updated += r.updated;
        }
        if (file.files.length) toast(`Imported: ${created} new, ${updated} updated. New prompts are drafts`);
        route();
      } catch (err) {
        toast(err instanceof SyntaxError ? 'A file is not valid JSON' : err.message, true);
        if (created + updated) route();
      }
      file.value = '';
    });
    return h('span', {}, file, h('button', { class: 'btn', type: 'button', text: 'Import JSON files', onclick: () => file.click() }));
  }

  const PAGE_SIZE = 50;

  async function viewSpeaking() {
    shell('features', h('p', { class: 'muted', text: 'Loading…' }));
    const prompts = await api('/speaking/prompts');
    const filter = { task: '', level: '', status: '', q: '', page: 1, size: 50 };
    const body = h('section', { class: 'card' });
    const tile = (value, text) => h('div', { class: 'tile' }, h('b', { text: value }), h('span', { text }));
    const published = prompts.filter((p) => p.status === 'published');

    const matches = () => prompts.filter((p) => (!filter.task || p.task === filter.task) && (!filter.level || p.level === filter.level)
      && (!filter.status || p.status === filter.status) && (!filter.q || (p.id + ' ' + p.title + ' ' + p.text).toLowerCase().includes(filter.q)));

    async function bulk(ids, status) {
      const word = label(STATUSES, status).toLowerCase();
      const r = await runWithProgress('Setting ' + ids.length.toLocaleString() + ' prompts to ' + word, ids,
        (batch) => api('/speaking/prompts/status', { method: 'POST', json: { ids: batch, status } }));
      toast(r.failure ? r.failure : r.done.toLocaleString() + ' prompts are now ' + word, !!r.failure);
      route();
    }

    function draw() {
      const all = matches();
      const pages = Math.max(1, Math.ceil(all.length / filter.size));
      filter.page = Math.min(filter.page, pages);
      const shown = all.slice((filter.page - 1) * filter.size, filter.page * filter.size);
      const rows = shown.map((p) => h('tr', { class: p.status === 'published' ? '' : 'off' },
        h('td', { class: 'mono', text: p.id }), h('td', { class: 'sentence', text: p.title }), h('td', { text: label(TASKS, p.task) }),
        h('td', { text: p.level }), h('td', { text: p.attempts }),
        h('td', {}, statusSelect(p)),
        h('td', { class: 'actions' },
          h('a', { class: 'btn small', href: '#/speaking/prompt/' + p.id, text: 'Open' }),
          h('button', { class: 'btn small danger', text: 'Delete', onclick: () => confirmDelete(p) }))));
      const head = ['Id', 'Title', 'Task', 'Level', 'Answers', 'Status', ''];
      const drafts = all.filter((p) => p.status === 'draft' || p.status === 'in_review');
      const go = (n) => { filter.page = Math.min(Math.max(1, n), pages); draw(); };
      const sizeBox = h('select', { 'aria-label': 'Rows per page', onchange: (e) => { filter.size = Number(e.target.value); filter.page = 1; draw(); } },
        [25, 50, 100, 250, 500].map((n) => h('option', { value: String(n), selected: n === filter.size, text: n + ' per page' })));
      const jump = h('input', { type: 'number', min: '1', max: String(pages), value: String(filter.page), 'aria-label': 'Go to page', size: '4',
        onchange: (e) => go(parseInt(e.target.value, 10) || 1) });
      const pager = () => h('div', { class: 'row' },
        h('button', { class: 'btn small', text: 'First', disabled: filter.page <= 1, onclick: () => go(1) }),
        h('button', { class: 'btn small', text: 'Previous', disabled: filter.page <= 1, onclick: () => go(filter.page - 1) }),
        h('button', { class: 'btn small', text: 'Next', disabled: filter.page >= pages, onclick: () => go(filter.page + 1) }),
        h('button', { class: 'btn small', text: 'Last', disabled: filter.page >= pages, onclick: () => go(pages) }));
      const onPage = shown.filter((p) => p.status === 'draft' || p.status === 'in_review');
      const publishDialog = (list) => {
        const d = dialog('Publish ' + list.length + ' prompts?', h('p', { text: 'Learners will see them straight away. Only do this for prompts you have read. You can retire them again from the list.' }),
          h('div', { class: 'row' },
            h('button', { class: 'btn primary', type: 'button', text: 'Publish', onclick: () => { d.close(); bulk(list.map((p) => p.id), 'published'); } }),
            h('button', { class: 'btn', type: 'button', text: 'Cancel', onclick: () => d.close() })));
      };
      const bar = h('div', { class: 'row between' },
        h('span', { class: 'muted small', text: all.length + ' prompts match · page ' }, jump, ' of ' + pages),
        h('div', { class: 'row' }, sizeBox, pager(),
          h('button', { class: 'btn small', text: 'Publish the ' + onPage.length + ' drafts on this page', disabled: onPage.length === 0, onclick: () => publishDialog(onPage) }),
          h('button', { class: 'btn small', text: 'Publish all ' + drafts.length + ' drafts that match', disabled: drafts.length === 0, onclick: () => publishDialog(drafts) })));

      body.replaceChildren(bar, h('div', { class: 'scroll' }, h('table', {}, h('thead', {}, h('tr', {}, head.map((t) => h('th', { text: t })))),
        h('tbody', {}, rows.length ? rows : h('tr', {}, h('td', { colspan: String(head.length), class: 'muted',
          text: prompts.length ? 'No prompts match.' : 'No prompts yet. Import content/speaking/*.json, or create one.' }))))), h('div', { class: 'row' }, pager()));
    }

    const taskFilter = select('Task', [['', 'All tasks'], ...TASKS], '');
    taskFilter.addEventListener('change', () => { filter.task = taskFilter.value; filter.page = 1; draw(); });
    const levelFilter = select('Level', [['', 'All levels'], ...LEVELS.map((l) => [l, l])], '');
    levelFilter.addEventListener('change', () => { filter.level = levelFilter.value; filter.page = 1; draw(); });
    const statusFilter = select('Status', [['', 'Any status'], ...STATUSES], '');
    statusFilter.addEventListener('change', () => { filter.status = statusFilter.value; filter.page = 1; draw(); });
    const search = h('input', { type: 'search', placeholder: 'Search id, title or text', 'aria-label': 'Search prompts', oninput: (e) => { filter.q = e.target.value.trim().toLowerCase(); filter.page = 1; draw(); } });
    draw();
    shell('features',
      h('div', { class: 'crumbs' }, h('a', { href: '#/', text: 'Features' }), ' / Speaking'),
      h('div', { class: 'row between' },
        h('div', {}, h('h1', { text: 'Speaking' }), h('p', { class: 'muted', text: 'Prompts for nine task types. Learners only see published prompts.' })),
        h('div', { class: 'row' }, importButton(), h('a', { class: 'btn primary', href: '#/speaking/prompt/new', text: 'New prompt' }))),
      h('section', { class: 'card' }, h('div', { class: 'tiles' }, tile(prompts.length, 'Prompts'), tile(published.length, 'Published'),
        tile(published.filter((p) => p.task === 'read_aloud').length, 'Read aloud live'), tile(published.filter((p) => p.task !== 'read_aloud').length, 'Other tasks live'),
        tile(prompts.reduce((n, p) => n + p.attempts, 0), 'Answers'))),
      h('div', { class: 'row' }, taskFilter, levelFilter, statusFilter, search),
      body);
  }

  async function viewPromptEditor(id) {
    shell('features', h('p', { class: 'muted', text: 'Loading…' }));
    const old = id ? await api('/speaking/prompts/' + id) : null;
    const st = old ? { ...old, exams: old.exams.slice() }
      : { id: '', task: 'read_aloud', title: '', text: '', level: 'B1', exams: [], prepSeconds: 0, responseSeconds: 45, answers: [] };
    st.answers = (st.answers || []).slice();
    const error = h('div', { class: 'error', role: 'alert', hidden: true });

    const counter = h('span', { class: 'small muted' });
    const textHint = h('span', { class: 'small muted' });
    const answersHint = h('span', { class: 'small muted' });
    const answers = h('textarea', { rows: '4', value: st.answers.join('\n'), oninput: (e) => { st.answers = e.target.value.split('\n'); } });
    const answersBox = h('label', {}, 'Answer key (never shown to learners before they answer)', answers, answersHint);
    const preview = h('p', { class: 'sentence' });
    function refresh() {
      const [min, max] = RULES[st.task].words;
      const n = wordCount(st.text);
      textHint.textContent = RULES[st.task].text;
      answersBox.hidden = RULES[st.task].answers[1] === 0;
      answersHint.textContent = RULES[st.task].answersHint || '';
      counter.textContent = `${n} words (${min} to ${max} needed)`;
      counter.className = 'small ' + (n >= min && n <= max ? 'muted' : 'bad');
      preview.textContent = st.text.trim() || 'The text appears here as the learner sees it.';
    }

    const task = select('Task', TASKS, st.task);
    const prep = h('input', { type: 'number', min: '0', max: '60', value: String(st.prepSeconds), oninput: (e) => { st.prepSeconds = e.target.value; } });
    const resp = h('input', { type: 'number', min: '5', max: '120', value: String(st.responseSeconds), required: true, oninput: (e) => { st.responseSeconds = e.target.value; } });
    task.addEventListener('change', () => {
      st.task = task.value;
      // A new task type brings its usual times; the author can still change them.
      [st.prepSeconds, st.responseSeconds] = RULES[st.task].start;
      prep.value = String(st.prepSeconds); resp.value = String(st.responseSeconds);
      refresh();
    });
    const level = select('Level', LEVELS.map((l) => [l, l]), st.level);
    level.addEventListener('change', () => { st.level = level.value; });
    const text = h('textarea', { rows: '5', maxlength: '1000', required: true, value: st.text, oninput: (e) => { st.text = e.target.value; refresh(); } });
    const examBoxes = EXAMS.map(([code, name]) => h('label', { class: 'row' },
      h('input', { type: 'checkbox', checked: st.exams.includes(code), onchange: (e) => { st.exams = e.target.checked ? [...st.exams, code] : st.exams.filter((x) => x !== code); } }), name));

    const save = h('button', { class: 'btn primary', type: 'submit', text: old ? 'Save changes' : 'Create prompt' });
    const form = h('form', { class: 'stack', onsubmit: async (e) => {
      e.preventDefault(); error.hidden = true; save.disabled = true;
      try {
        if (!ID.test(st.id)) throw new Error('The id must be lowercase letters, digits and hyphens.');
        const [min, max] = RULES[st.task].words;
        const n = wordCount(st.text);
        if (n < min || n > max) throw new Error(`The text needs ${min} to ${max} words (it has ${n}).`);
        const keys = RULES[st.task].answers[1] === 0 ? [] : st.answers.map((a) => a.trim()).filter(Boolean);
        const body = { id: st.id, task: st.task, title: st.title.trim(), text: st.text.trim(), level: st.level, exams: st.exams,
          prepSeconds: Number(st.prepSeconds), responseSeconds: Number(st.responseSeconds), answers: keys };
        await api(old ? '/speaking/prompts/' + st.id : '/speaking/prompts', { method: old ? 'PUT' : 'POST', json: body });
        toast(st.id + (old ? ' saved' : ' created as a draft'));
        location.hash = '#/speaking';
      } catch (err) { error.textContent = err.message; error.hidden = false; save.disabled = false; }
    } },
      h('section', { class: 'card' }, h('h2', { text: 'The prompt' }),
        h('div', { class: 'upfields' },
          field('Id', h('input', { value: st.id, maxlength: '64', required: true, readonly: !!old, placeholder: 'read-library-hours', oninput: (e) => { st.id = e.target.value.trim(); } }), old ? 'The id cannot change.' : 'Lowercase letters, digits and hyphens.'),
          field('Title', h('input', { value: st.title, maxlength: '120', required: true, oninput: (e) => { st.title = e.target.value; } })),
          field('Task', task), field('Level', level),
          field('Preparation (seconds)', prep, 'Time before recording. For a re-tell: how long the text stays on screen. Each task type has its own range.'),
          field('Time to answer (seconds)', resp, 'Read aloud needs at least half a second per word.')),
        h('label', {}, 'Text', text, textHint), counter, answersBox),
      h('section', { class: 'card' }, h('h2', { text: 'Exams where this task type appears' }), h('div', { class: 'stack' }, examBoxes)),
      h('section', { class: 'card' }, h('h2', { text: 'Preview' }), h('p', { class: 'small muted', text: 'What the learner sees. Read it through for typos before publishing: a typo changes the score.' }), preview),
      error, h('div', { class: 'row' }, save, h('a', { class: 'btn', href: '#/speaking', text: 'Cancel' })));
    refresh();
    shell('features', crumbs(old ? 'Edit ' + old.id : 'New prompt'),
      h('div', {}, h('h1', { text: old ? 'Edit prompt' : 'New prompt' }),
        old ? h('p', { class: 'muted' }, 'Status: ' + label(STATUSES, old.status) + ' · ' + old.attempts + ' answers · change the status from the list.')
          : h('p', { class: 'muted', text: 'It starts as a draft. Review the text, then publish it from the list.' })),
      form);
  }

  return { viewSpeaking, viewPromptEditor };
}
