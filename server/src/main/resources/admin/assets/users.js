// Users in the admin dashboard: every learner with their plan and level, and one learner in full, where premium is given or
// removed by hand (support, gifts, testing). Like admin.js: no framework, and everything from the server goes on the page with
// textContent only.
const PAGE_SIZE = 25;
const LENGTHS = [['30', '30 days'], ['90', '90 days'], ['365', '1 year'], ['', 'No end']];

export function usersViews({ h, api, shell, toast, dialog, route }) {
  const state = { q: '', page: 1 };
  const date = (iso) => (iso ? new Date(iso).toLocaleDateString() : '—');
  const dateTime = (iso) => (iso ? new Date(iso).toLocaleString() : '—');
  const planChip = (plan) => h('span', { class: 'chip ' + (plan === 'premium' ? 'ok' : ''), text: plan === 'premium' ? 'Premium' : 'Free' });
  const suspendedChip = (u) => (u.suspended ? h('span', { class: 'chip bad', text: 'Suspended' }) : null);

  // A problem is said on the page with a way to try again; the list is never shown empty when it could not be read.
  const failure = (title, err, retry) => shell('users',
    h('div', { class: 'crumbs' }, h('a', { href: '#/users', text: 'Users' })),
    h('section', { class: 'card stack' }, h('h2', { text: title }), h('p', { class: 'error', role: 'alert', text: err.message }),
      h('div', { class: 'row' }, h('button', { class: 'btn', type: 'button', text: 'Try again', onclick: retry }))));

  async function viewUsers() {
    shell('users', h('p', { class: 'muted', text: 'Loading…' }));
    let data;
    try {
      data = await api('/users?q=' + encodeURIComponent(state.q) + '&page=' + state.page + '&pageSize=' + PAGE_SIZE);
    } catch (err) { return failure('The users could not be loaded', err, route); }
    const pages = Math.max(1, Math.ceil(data.total / data.pageSize));
    const search = h('input', { type: 'search', value: state.q, maxlength: 100, autocomplete: 'off', placeholder: 'Search by e-mail', 'aria-label': 'Search by e-mail' });
    const rows = data.users.map((u) => h('tr', {},
      h('td', {}, h('a', { href: '#/users/' + u.id, text: u.email || u.id }), u.name ? h('div', { class: 'small muted', text: u.name }) : null),
      h('td', {}, planChip(u.plan), ' ', suspendedChip(u)), h('td', { text: u.level || '—' }), h('td', { text: String(u.tests) }),
      h('td', { text: date(u.createdAt) }), h('td', { text: date(u.lastSignInAt) })));
    shell('users',
      h('div', {}, h('h1', { text: 'Users' }), h('p', { class: 'muted', text: 'Everyone who signed up. Open a learner to see their answers and tests, or to give or remove premium.' })),
      h('section', { class: 'card stack' },
        h('form', { class: 'row', onsubmit: (e) => { e.preventDefault(); state.q = search.value.trim(); state.page = 1; route(); } },
          search, h('button', { class: 'btn', type: 'submit', text: 'Search' }),
          state.q ? h('button', { class: 'btn', type: 'button', text: 'Clear', onclick: () => { state.q = ''; state.page = 1; route(); } }) : null),
        h('p', { class: 'small muted', text: data.total + (data.total === 1 ? ' learner' : ' learners') + (state.q ? ' match “' + state.q + '”' : '') }),
        data.users.length
          ? h('div', { class: 'table-wrap' }, h('table', {}, h('thead', {}, h('tr', {}, ['Learner', 'Plan', 'Level', 'Tests', 'Signed up', 'Last seen'].map((t) => h('th', { text: t })))), h('tbody', {}, rows)))
          : h('p', { class: 'muted', text: state.q ? 'No learner matches that.' : 'No one has signed up yet.' }),
        h('div', { class: 'pager' }, h('span', { class: 'small muted', text: 'Page ' + data.page + ' of ' + pages }),
          h('button', { class: 'btn small', type: 'button', text: 'Previous', disabled: data.page <= 1, onclick: () => { state.page--; route(); } }),
          h('button', { class: 'btn small', type: 'button', text: 'Next', disabled: data.page >= pages, onclick: () => { state.page++; route(); } }))));
  }

  async function viewUser(id) {
    shell('users', h('p', { class: 'muted', text: 'Loading…' }));
    let u;
    try { u = await api('/users/' + encodeURIComponent(id)); } catch (err) { return failure('This learner could not be loaded', err, route); }
    const premium = u.plan.plan === 'premium';
    const length = h('select', { 'aria-label': 'How long' }, LENGTHS.map(([v, t]) => h('option', { value: v, text: t })));
    const note = h('input', { maxlength: 200, autocomplete: 'off', placeholder: 'Why (optional, no personal data)', 'aria-label': 'Note' });
    const change = async (request, done) => {
      try { await api('/plans/' + u.id, request); toast(done); route(); } catch (err) { toast(err.message, true); }
    };
    const fact = (label, value) => h('div', { class: 'row between' }, h('span', { class: 'muted', text: label }), h('span', { text: value ?? '—' }));
    const p = u.profile;
    shell('users',
      h('div', { class: 'crumbs' }, h('a', { href: '#/users', text: 'Users' }), ' / ', u.email || u.id),
      h('div', {}, h('h1', { text: u.email || u.id }), h('p', { class: 'small muted mono', text: u.id }), suspendedChip(u)),
      h('div', { class: 'grid' },
        h('section', { class: 'card stack' }, h('h2', { text: 'Account' }),
          fact('Signed up', dateTime(u.createdAt)), fact('Last sign-in', dateTime(u.lastSignInAt)), fact('Tests taken', String(u.tests.length))),
        h('section', { class: 'card stack' }, h('h2', { text: 'About them' }),
          p ? [fact('Name', p.name), fact('Year of birth', String(p.birthYear)), fact('Country', p.country), fact('Native language', p.nativeLanguage),
            fact('Goals', p.goals.join(', ')), fact('Target exam', p.targetExam), fact('Daily practice', p.dailyMinutes + ' minutes')]
            : h('p', { class: 'muted', text: 'They have not answered the questions after sign-up yet.' }))),
      h('section', { class: 'card stack' }, h('h2', { text: 'Plan' }),
        h('p', {}, planChip(u.plan.plan), premium ? ' via ' + u.plan.source + ', until ' + (u.plan.endsAt ? dateTime(u.plan.endsAt) : 'no end') : ''),
        u.plan.note ? h('p', { class: 'small muted', text: 'Note: ' + u.plan.note }) : null,
        u.plan.source && u.plan.source !== 'admin'
          ? h('p', { class: 'small muted', text: 'This plan comes from ' + u.plan.source + '. It is changed there, not here.' })
          : h('form', { class: 'stack', onsubmit: (e) => { e.preventDefault(); change({ method: 'PUT', json: { days: length.value ? Number(length.value) : null, note: note.value.trim() || null } }, 'Premium given'); } },
            h('label', {}, 'How long', length), h('label', {}, 'Note', note),
            h('div', { class: 'row' },
              h('button', { class: 'btn primary', type: 'submit', text: premium ? 'Change the length' : 'Give premium' }),
              premium ? h('button', { class: 'btn danger', type: 'button', text: 'Remove premium', onclick: () => change({ method: 'DELETE' }, 'Premium removed') }) : null))),
      h('section', { class: 'card stack' }, h('h2', { text: 'Level' }),
        u.level
          ? h('div', { class: 'table-wrap' }, h('table', {}, h('thead', {}, h('tr', {}, ['Skill', 'Level', 'Score'].map((t) => h('th', { text: t })))),
            h('tbody', {}, [u.level.overall, ...u.level.skills].map((s) => h('tr', {}, h('td', { text: s.skill }), h('td', { text: s.cefr }), h('td', { text: String(s.score) }))))))
          : h('p', { class: 'muted', text: 'No test taken yet, so no level.' })),
      h('section', { class: 'card stack' }, h('h2', { text: 'Tests' }),
        u.tests.length
          ? h('div', { class: 'table-wrap' }, h('table', {}, h('thead', {}, h('tr', {}, ['When', 'Kind', 'Level', 'Skills', 'Time'].map((t) => h('th', { text: t })))),
            h('tbody', {}, u.tests.map((t) => h('tr', {}, h('td', { text: dateTime(t.takenAt) }), h('td', { text: t.kind }), h('td', { text: t.overall.cefr }),
              h('td', { text: t.skills.map((s) => s.skill + ' ' + s.cefr).join(', ') }), h('td', { text: t.durationSec ? Math.round(t.durationSec / 60) + ' min' : '—' }))))))
          : h('p', { class: 'muted', text: 'No tests yet.' }),
        h('p', { class: 'small muted', text: 'Only the outcome of each test is shown here, never the learner’s answers.' })),
      dangerZone(u));
  }

  // Suspending blocks signing in; deleting removes the account and everything stored about the learner, for good.
  function dangerZone(u) {
    const suspend = async (value) => {
      try { await api('/users/' + u.id + '/suspended', { method: 'PUT', json: { suspended: value } }); toast(value ? 'Account suspended' : 'Account reactivated'); route(); }
      catch (err) { toast(err.message, true); }
    };
    const askDelete = () => {
      const typed = h('input', { autocomplete: 'off', placeholder: u.email, 'aria-label': 'Type the learner’s e-mail to confirm' });
      const go = h('button', { class: 'btn danger', type: 'submit', text: 'Delete for good', disabled: true });
      const error = h('div', { class: 'error', role: 'alert', hidden: true });
      typed.addEventListener('input', () => { go.disabled = typed.value.trim().toLowerCase() !== u.email.toLowerCase(); });
      const d = dialog('Delete this account?',
        h('p', { text: 'The account and everything stored about this learner are removed: their answers, plan record, tests and reviews. It cannot be undone. A learner who pays through a store must cancel there first.' }),
        h('label', {}, 'Type ' + u.email + ' to confirm', typed), error,
        h('div', { class: 'row' }, go, h('button', { class: 'btn', type: 'button', text: 'Cancel', onclick: () => d.close() })));
      d.querySelector('form').addEventListener('submit', async (e) => {
        e.preventDefault(); go.disabled = true;
        try {
          await api('/users/' + u.id + '/delete', { method: 'POST', json: { confirmEmail: typed.value.trim() } });
          d.close(); toast('Account deleted'); location.hash = '#/users';
        } catch (err) { error.textContent = err.message; error.hidden = false; go.disabled = false; }
      });
    };
    return h('section', { class: 'card stack' }, h('h2', { text: 'Danger zone' }),
      h('p', { class: 'small muted', text: u.suspended
        ? 'This learner cannot sign in. They keep any access they already have for up to an hour.'
        : 'Suspending blocks signing in and ends their sessions. You can reactivate the account later.' }),
      h('div', { class: 'row' },
        h('button', { class: 'btn', type: 'button', text: u.suspended ? 'Reactivate account' : 'Suspend account', onclick: () => suspend(!u.suspended) }),
        h('button', { class: 'btn danger', type: 'button', text: 'Delete account…', onclick: askDelete })));
  }

  return { viewUsers, viewUser };
}
