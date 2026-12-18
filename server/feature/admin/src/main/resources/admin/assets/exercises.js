// Exercise sets (grammar, vocabulary, reading, writing) in the admin dashboard: the list, the editor and the import of
// content/exercises JSON files. Like admin.js: no framework, and everything from the server goes on the page with textContent only.
const STATUSES = [['draft', 'Draft'], ['in_review', 'In review'], ['published', 'Published'], ['retired', 'Retired']];
const SKILLS = [['grammar', 'Grammar'], ['vocabulary', 'Vocabulary'], ['reading', 'Reading'], ['writing', 'Writing'], ['listen_write', 'Listening & writing'], ['read_write', 'Reading & writing']];
const LEVELS = ['A2', 'B1', 'B2', 'C1', 'C2'];
const EXAMS = [['ielts_academic', 'IELTS Academic'], ['ielts_general', 'IELTS General Training'], ['toefl_ibt', 'TOEFL iBT'],
  ['pte_academic', 'PTE Academic'], ['toeic_speaking', 'TOEIC Speaking'], ['toeic_lr', 'TOEIC'], ['cambridge_b2_first', 'Cambridge B2 First'], ['cambridge_c1_advanced', 'Cambridge C1 Advanced'],
  ['cambridge_c2_proficiency', 'Cambridge C2 Proficiency'], ['svar', 'SVAR Spoken English']];
const ID = /^[a-z0-9][a-z0-9-]{0,63}$/;
const TOPIC = /^[a-z0-9_]{1,40}$/;

export function exercisesViews({ h, api, shell, toast, dialog, select, route, runWithProgress }) {
  const label = (list, value) => (list.find(([v]) => v === value) || [value, value])[1];
  const field = (text, input, hint) => h('label', {}, text, input, typeof hint === 'string' ? h('span', { class: 'small muted', text: hint }) : hint || null);
  // The names learners see for each topic (Practice lists topics as task types), by skill. Loaded once; codes stand in if it fails.
  let taskTypes = null;
  const loadTaskTypes = async () => { if (!taskTypes) taskTypes = await api('/exercises/task-types').catch(() => ({})); return taskTypes; };
  const typeName = (skill, code) => (taskTypes && taskTypes[skill] && taskTypes[skill][code] && taskTypes[skill][code].title) || code;
  const crumbs = (skill, ...parts) => h('div', { class: 'crumbs' }, h('a', { href: '#/', text: 'Features' }), ' / ', h('a', { href: '#/' + skill, text: label(SKILLS, skill) }), parts.map((p) => [' / ', p]));

  function statusSelect(item) {
    return h('select', { 'aria-label': 'Status of ' + item.id, onchange: async (e) => {
      try {
        await api(`/exercises/sets/${item.id}/status`, { method: 'PATCH', json: { status: e.target.value } });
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
    const d = dialog('Delete ' + item.id + '?', h('p', { text: 'The set is removed. A published set, or one that learners have answered, cannot be deleted: retire it instead.' }),
      h('label', {}, 'Type ' + item.id + ' to confirm', confirmBox), error,
      h('div', { class: 'row' }, go, h('button', { class: 'btn', type: 'button', text: 'Cancel', onclick: () => d.close() })));
    d.querySelector('form').addEventListener('submit', async (e) => {
      e.preventDefault(); go.disabled = true;
      try {
        await api('/exercises/sets/' + item.id, { method: 'DELETE', headers: { 'X-Confirm-Delete': item.id } });
        d.close(); toast('Set deleted'); route();
      } catch (err) { error.textContent = err.message; error.hidden = false; go.disabled = false; }
    });
  }

  function importButton() {
    const file = h('input', { type: 'file', accept: '.json,application/json', multiple: true, hidden: true, 'aria-label': 'Choose exercise JSON files' });
    file.addEventListener('change', async () => {
      let created = 0; let updated = 0;
      try {
        // One file at a time: each is checked as a whole and stored all or nothing.
        for (const chosen of file.files) {
          if (chosen.size > 400000) throw new Error(chosen.name + ' is too large (400 KB at most)');
          const r = await api('/exercises/import', { method: 'POST', json: JSON.parse(await chosen.text()) });
          created += r.created; updated += r.updated;
        }
        if (file.files.length) toast(`Imported: ${created} new, ${updated} updated. New sets are drafts`);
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

  async function viewExercises(skill) {
    shell('features', h('p', { class: 'muted', text: 'Loading…' }));
    const [all] = await Promise.all([api('/exercises/sets'), loadTaskTypes()]);
    const sets = all.filter((s) => s.skill === skill);
    const filter = { level: '', status: '', q: '', page: 1, size: 50 };
    const body = h('section', { class: 'card' });
    const tile = (value, text) => h('div', { class: 'tile' }, h('b', { text: value }), h('span', { text }));
    const published = sets.filter((s) => s.status === 'published');

    const matches = () => sets.filter((s) => (!filter.level || s.level === filter.level)
      && (!filter.status || s.status === filter.status) && (!filter.q || (s.id + ' ' + s.title + ' ' + s.topic + ' ' + typeName(skill, s.topic)).toLowerCase().includes(filter.q)));

    async function bulk(ids, status) {
      const word = label(STATUSES, status).toLowerCase();
      const r = await runWithProgress('Setting ' + ids.length.toLocaleString() + ' sets to ' + word, ids,
        (batch) => api('/exercises/sets/status', { method: 'POST', json: { ids: batch, status } }));
      toast(r.failure ? r.failure : r.done.toLocaleString() + ' sets are now ' + word, !!r.failure);
      route();
    }

    function draw() {
      const all = matches();
      const pages = Math.max(1, Math.ceil(all.length / filter.size));
      filter.page = Math.min(filter.page, pages);
      const shown = all.slice((filter.page - 1) * filter.size, filter.page * filter.size);
      const rows = shown.map((s) => h('tr', { class: s.status === 'published' ? '' : 'off' },
        h('td', { class: 'mono', text: s.id }), h('td', { class: 'sentence', text: s.title }), h('td', { text: typeName(skill, s.topic), title: s.topic }), h('td', { text: s.level }), h('td', { text: s.itemCount }), h('td', { text: s.attempts }),
        h('td', {}, statusSelect(s)),
        h('td', { class: 'actions' },
          h('a', { class: 'btn small', href: '#/' + skill + '/set/' + s.id, text: 'Open' }),
          h('button', { class: 'btn small danger', text: 'Delete', onclick: () => confirmDelete(s) }))));
      const head = ['Id', 'Title', 'Topic', 'Level', 'Items', 'Attempts', 'Status', ''];
      const drafts = all.filter((s) => s.status === 'draft' || s.status === 'in_review');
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
      const onPage = shown.filter((s) => s.status === 'draft' || s.status === 'in_review');
      const publishDialog = (list) => {
        const d = dialog('Publish ' + list.length + ' sets?', h('p', { text: 'Learners will see them straight away. Only do this for sets you have read. You can retire them again from the list.' }),
          h('div', { class: 'row' },
            h('button', { class: 'btn primary', type: 'button', text: 'Publish', onclick: () => { d.close(); bulk(list.map((s) => s.id), 'published'); } }),
            h('button', { class: 'btn', type: 'button', text: 'Cancel', onclick: () => d.close() })));
      };
      const bar = h('div', { class: 'row between' },
        h('span', { class: 'muted small', text: all.length + ' sets match · page ' }, jump, ' of ' + pages),
        h('div', { class: 'row' }, sizeBox, pager(),
          h('button', { class: 'btn small', text: 'Publish the ' + onPage.length + ' drafts on this page', disabled: onPage.length === 0, onclick: () => publishDialog(onPage) }),
          h('button', { class: 'btn small', text: 'Publish all ' + drafts.length + ' drafts that match', disabled: drafts.length === 0, onclick: () => publishDialog(drafts) })));

      body.replaceChildren(bar, h('div', { class: 'scroll' }, h('table', {}, h('thead', {}, h('tr', {}, head.map((t) => h('th', { text: t })))),
        h('tbody', {}, rows.length ? rows : h('tr', {}, h('td', { colspan: String(head.length), class: 'muted',
          text: sets.length ? 'No sets match.' : 'No sets yet. Import the files in content/exercises, or create one.' }))))), h('div', { class: 'row' }, pager()));
    }

    const levelFilter = select('Level', [['', 'All levels'], ...LEVELS.map((l) => [l, l])], '');
    levelFilter.addEventListener('change', () => { filter.level = levelFilter.value; filter.page = 1; draw(); });
    const statusFilter = select('Status', [['', 'Any status'], ...STATUSES], '');
    statusFilter.addEventListener('change', () => { filter.status = statusFilter.value; filter.page = 1; draw(); });
    const search = h('input', { type: 'search', placeholder: 'Search id, title or topic', 'aria-label': 'Search sets', oninput: (e) => { filter.q = e.target.value.trim().toLowerCase(); filter.page = 1; draw(); } });
    draw();
    shell('features',
      h('div', { class: 'crumbs' }, h('a', { href: '#/', text: 'Features' }), ' / ' + label(SKILLS, skill)),
      h('div', { class: 'row between' },
        h('div', {}, h('h1', { text: label(SKILLS, skill) }), h('p', { class: 'muted', text: ['writing', 'read_write'].includes(skill) ? 'Writing tasks. Learners only see published tasks.' : 'Sets of questions. Learners only see published sets.' })),
        h('div', { class: 'row' }, importButton(), h('a', { class: 'btn primary', href: '#/' + skill + '/set/new', text: ['writing', 'read_write'].includes(skill) ? 'New task' : 'New set' }))),
      h('section', { class: 'card' }, h('div', { class: 'tiles' }, tile(sets.length, 'Sets'), tile(published.length, 'Published'),
        tile(sets.reduce((n, s) => n + s.itemCount, 0), 'Items'), tile(published.reduce((n, s) => n + s.itemCount, 0), 'Items live'),
        tile(sets.reduce((n, s) => n + s.attempts, 0), 'Attempts'))),
      h('div', { class: 'row' }, levelFilter, statusFilter, search),
      body);
  }

  const NEW_ITEMS = [{
    id: 'q1', engine: 'MULTIPLE_CHOICE', prompt: 'She ___ to work by bus.',
    options: [{ id: 'a', text: 'go' }, { id: 'b', text: 'goes' }, { id: 'c', text: 'going' }],
    key: { correct: ['b'] }, explanation: 'With she, the verb takes -es.',
  }];

  async function viewSetEditor(section, id) {
    shell('features', h('p', { class: 'muted', text: 'Loading…' }));
    const [old] = await Promise.all([id ? api('/exercises/sets/' + id) : null, loadTaskTypes()]);
    const st = old ? { ...old, exams: old.exams.slice() }
      : { id: '', skill: section, title: '', topic: '', level: 'B1', exams: [], instructions: '', passage: '', timeLimitSec: '', items: NEW_ITEMS, status: 'draft' };
    const error = h('div', { class: 'error', role: 'alert', hidden: true });
    const itemsBox = h('textarea', { rows: '24', spellcheck: 'false', class: 'mono', 'aria-label': 'Items as JSON', value: JSON.stringify(st.items, null, 2) });
    const passage = h('textarea', { rows: '8', value: st.passage || '', oninput: (e) => { st.passage = e.target.value; } });
    const skill = select('Skill', SKILLS, st.skill);
    const learnersSee = () => 'A code: lowercase letters, digits, underscores. Learners see it as “' + typeName(st.skill, st.topic) + '”.';
    const topicName = h('span', { class: 'small muted', text: learnersSee() });
    // Suggestions for the topic field: the named task types of the chosen skill.
    const topicCodes = h('datalist', { id: 'topic-codes' });
    const fillTopicCodes = () => topicCodes.replaceChildren(...Object.entries((taskTypes || {})[st.skill] || {}).map(([code, t]) => h('option', { value: code, label: t.title })));
    fillTopicCodes();
    skill.addEventListener('change', () => { st.skill = skill.value; topicName.textContent = learnersSee(); fillTopicCodes(); });
    const level = select('Level', LEVELS.map((l) => [l, l]), st.level);
    level.addEventListener('change', () => { st.level = level.value; });
    const examBoxes = EXAMS.map(([code, name]) => h('label', { class: 'row' },
      h('input', { type: 'checkbox', checked: st.exams.includes(code), onchange: (e) => { st.exams = e.target.checked ? [...st.exams, code] : st.exams.filter((x) => x !== code); } }), name));
    const save = h('button', { class: 'btn primary', type: 'submit', text: old ? 'Save changes' : 'Create set' });
    const form = h('form', { class: 'stack', onsubmit: async (e) => {
      e.preventDefault(); error.hidden = true; save.disabled = true;
      try {
        if (!ID.test(st.id)) throw new Error('The id must be lowercase letters, digits and hyphens.');
        if (!TOPIC.test(st.topic)) throw new Error('The topic must be lowercase letters, digits and underscores, such as tenses.');
        let items;
        try { items = JSON.parse(itemsBox.value); } catch { throw new Error('The items are not valid JSON.'); }
        const body = { id: st.id, skill: st.skill, title: st.title.trim(), topic: st.topic, level: st.level, exams: st.exams, instructions: st.instructions || '',
          passage: st.skill === 'reading' || st.skill === 'writing' || st.skill === 'read_write' ? (st.passage || '').trim() : null, timeLimitSec: st.timeLimitSec === '' || st.timeLimitSec == null ? null : Number(st.timeLimitSec), items };
        await api(old ? '/exercises/sets/' + st.id : '/exercises/sets', { method: old ? 'PUT' : 'POST', json: body });
        toast(st.id + (old ? ' saved' : ' created as a draft'));
        location.hash = '#/' + st.skill;
      } catch (err) { error.textContent = err.message; error.hidden = false; save.disabled = false; }
    } },
      h('section', { class: 'card' }, h('h2', { text: 'The set' }),
        h('div', { class: 'upfields' },
          field('Id', h('input', { value: st.id, maxlength: '64', required: true, readonly: !!old, placeholder: 'gram-tenses-b1-01', oninput: (e) => { st.id = e.target.value.trim(); } }), old ? 'The id cannot change.' : 'Lowercase letters, digits and hyphens.'),
          field('Title', h('input', { value: st.title, maxlength: '120', required: true, oninput: (e) => { st.title = e.target.value; } })),
          field('Skill', skill), field('Level', level),
          field('Topic (task type)', h('input', { value: st.topic, maxlength: '40', required: true, placeholder: 'tenses', list: 'topic-codes', oninput: (e) => { st.topic = e.target.value.trim(); topicName.textContent = learnersSee(); } }), topicName),
          topicCodes,
          field('Time limit (seconds)', h('input', { type: 'number', min: '30', max: '7200', value: st.timeLimitSec == null ? '' : String(st.timeLimitSec), oninput: (e) => { st.timeLimitSec = e.target.value; } }), 'Optional.')),
        field('Instructions', h('input', { value: st.instructions || '', maxlength: '400', oninput: (e) => { st.instructions = e.target.value; } })),
        field('Passage (reading) or the text to answer (writing)', passage, 'The text the questions are about.')),
      h('section', { class: 'card' }, h('h2', { text: 'Exams this set prepares for' }), h('div', { class: 'stack' }, examBoxes)),
      h('section', { class: 'card' }, h('h2', { text: 'Items' }),
        h('p', { class: 'small muted', text: 'A JSON list. Engines: MULTIPLE_CHOICE, TRUE_FALSE_NG, FILL_BLANKS, MATCHING, ORDERING, DICTATION (audioClipId, the sentence in key.correct), WRITTEN_RESPONSE (minWords, maxWords, content points in key.slots, model answer in key.correct), HIGHLIGHT (mock tests only: the accepted spans of the passage in key.slots[0], best first; the set needs a mock-only topic such as reading_with_tasks), SELECT_WORDS (mock tests only: the text in prompt, the positions of the words to select in key.correct, counted from 0; same topic rule). The server checks every rule when you save and says what is wrong. Never shown to learners: key and explanation.' }),
        itemsBox),
      error, h('div', { class: 'row' }, save, h('a', { class: 'btn', href: '#/' + section, text: 'Cancel' })));
    shell('features', crumbs(section, old ? 'Edit ' + old.id : 'New set'),
      h('div', {}, h('h1', { text: old ? 'Edit set' : 'New set' }),
        old ? h('p', { class: 'muted' }, 'Status: ' + label(STATUSES, old.status) + ' · change the status from the list.')
          : h('p', { class: 'muted', text: 'It starts as a draft. Read it through, then publish it from the list.' })),
      form);
  }

  return { viewExercises, viewSetEditor };
}
