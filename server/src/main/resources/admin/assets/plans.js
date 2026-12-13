// Plans in the admin dashboard: who is premium, and giving or removing premium by hand (support, gifts, testing).
// Like admin.js: no framework, and everything from the server goes on the page with textContent only.
const USER_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const LENGTHS = [['30', '30 days'], ['90', '90 days'], ['365', '1 year'], ['', 'No end']];

export function plansViews({ h, api, shell, toast, route }) {
  const when = (iso) => (iso ? new Date(iso).toLocaleString() : 'No end');
  const crumbs = h('div', { class: 'crumbs' }, h('a', { href: '#/', text: 'Features' }), ' / ', h('a', { href: '#/plans', text: 'Plans and premium' }));

  function lookupCard(refresh) {
    const id = h('input', { autocomplete: 'off', placeholder: 'name@example.com', 'aria-label': 'E-mail or user id' });
    // The learner the last look-up found: what the buttons act on, so a change never lands on a different learner than the one shown.
    let found = null;
    const length = h('select', { 'aria-label': 'How long' }, LENGTHS.map(([v, t]) => h('option', { value: v, text: t })));
    const note = h('input', { maxlength: 200, autocomplete: 'off', placeholder: 'Why (optional, no personal data)', 'aria-label': 'Note' });
    const result = h('div', { class: 'stack' });
    const error = h('div', { class: 'error', role: 'alert', hidden: true });

    const show = (message, bad) => { error.textContent = message || ''; error.hidden = !message; if (bad) result.replaceChildren(); };
    const query = () => id.value.trim();

    async function look() {
      const q = query();
      const byEmail = q.includes('@');
      if (!byEmail && !USER_ID.test(q)) return show('Type the learner’s e-mail, or paste their user id.', true);
      try {
        show('');
        const p = await api(byEmail ? '/plans/by-email?email=' + encodeURIComponent(q) : '/plans/' + q.toLowerCase());
        found = p.userId;
        const premium = p.plan === 'premium';
        result.replaceChildren(
          h('p', {}, h('b', { text: p.email || p.userId }), p.email ? h('span', { class: 'small muted mono', text: '  ' + p.userId }) : null),
          h('p', {}, h('b', { text: premium ? 'Premium' : 'Free' }), premium ? ' via ' + p.source + ', until ' + when(p.endsAt) : ''),
          p.note ? h('p', { class: 'small muted', text: 'Note: ' + p.note }) : null,
          h('div', { class: 'row' },
            h('button', { class: 'btn primary', type: 'button', text: premium ? 'Change the length' : 'Give premium', onclick: grant }),
            premium && p.source === 'admin' ? h('button', { class: 'btn danger', type: 'button', text: 'Remove premium', onclick: revoke }) : null));
      } catch (err) { show(err.message, true); }
    }

    async function grant() {
      try {
        await api('/plans/' + found, { method: 'PUT', json: { days: length.value ? Number(length.value) : null, note: note.value.trim() || null } });
        toast('Premium given'); refresh();
      } catch (err) { toast(err.message, true); }
    }

    async function revoke() {
      try {
        await api('/plans/' + found, { method: 'DELETE' });
        toast('Premium removed'); refresh();
      } catch (err) { toast(err.message, true); }
    }

    return h('section', { class: 'card' },
      h('h2', { text: 'Find a learner' }),
      h('p', { class: 'small muted', text: 'Type the e-mail the learner signed up with. A user id works too. A plan that comes from a store or a card is changed there, not here.' }),
      h('form', { class: 'stack', onsubmit: (e) => { e.preventDefault(); look(); } },
        h('label', {}, 'E-mail or user id', id), h('label', {}, 'How long', length), h('label', {}, 'Note', note), error,
        h('div', { class: 'row' }, h('button', { class: 'btn', type: 'submit', text: 'Look up' }))),
      result);
  }

  async function viewPlans() {
    shell('features', h('p', { class: 'muted', text: 'Loading…' }));
    const overview = await api('/plans');
    const tile = (value, text) => h('div', { class: 'tile' }, h('b', { text: String(value) }), h('span', { text }));
    const rows = overview.recent.map((p) => h('tr', { class: p.plan === 'premium' ? '' : 'off' },
      h('td', {}, h('div', { text: p.email || p.userId }), p.email ? h('div', { class: 'small muted mono', text: p.userId }) : null), h('td', { text: p.plan }), h('td', { text: p.source || '' }), h('td', { text: p.status || '' }),
      h('td', { text: p.plan === 'premium' ? when(p.endsAt) : 'Ended' }), h('td', { text: p.note || '' })));
    shell('features',
      crumbs,
      h('div', {}, h('h1', { text: 'Plans and premium' }), h('p', { class: 'muted', text: 'Everyone is on the free plan unless they have a premium record. Payments will write the same records.' })),
      h('div', { class: 'tiles' }, tile(overview.total, 'premium records'), tile(overview.activeNow, 'premium now')),
      lookupCard(route),
      h('section', { class: 'card' }, h('h2', { text: 'Recent changes' }),
        overview.recent.length
          ? h('div', { class: 'table-wrap' }, h('table', {}, h('thead', {}, h('tr', {}, ['User', 'Plan', 'Source', 'Status', 'Until', 'Note'].map((t) => h('th', { text: t })))), h('tbody', {}, rows)))
          : h('p', { class: 'muted', text: 'No one has a premium record yet.' })));
  }

  return { viewPlans };
}
