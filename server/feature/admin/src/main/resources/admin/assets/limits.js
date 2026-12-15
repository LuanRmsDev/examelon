// Plan limits in the admin dashboard: what a free learner may do each day. Like admin.js: no framework, and everything from
// the server goes on the page with textContent only.
const FIELDS = [
  ['testsPerDay', 'Tests a day', 'Mock tests and placement tests started per day (UTC). The day resets at 00:00 UTC.'],
  ['practicePerDay', 'Practice exercises a day', 'Any practice set or clip started per day. Empty is unlimited.'],
  ['placementTests', 'Placement tests in total', 'How many placement tests a free learner may ever take.'],
];

export function limitsViews({ h, api, shell, toast, route }) {
  async function viewLimits() {
    shell('limits', h('p', { class: 'muted', text: 'Loading…' }));
    let limits;
    try {
      limits = await api('/plans/limits');
    } catch (err) {
      return shell('limits', h('section', { class: 'card stack' }, h('h2', { text: 'The limits could not be loaded' }),
        h('p', { class: 'error', role: 'alert', text: err.message }), h('div', { class: 'row' }, h('button', { class: 'btn', type: 'button', text: 'Try again', onclick: route }))));
    }
    const inputs = {};
    const rows = FIELDS.map(([key, label, help]) => {
      inputs[key] = h('input', { type: 'number', min: 0, max: 10000, step: 1, inputmode: 'numeric', value: limits[key] == null ? '' : String(limits[key]), placeholder: 'No limit', 'aria-label': label });
      return h('label', { class: 'stack' }, h('span', { text: label }), inputs[key], h('span', { class: 'small muted', text: help }));
    });
    const error = h('div', { class: 'error', role: 'alert', hidden: true });
    const save = async (e) => {
      e.preventDefault();
      error.hidden = true;
      const body = {};
      for (const [key] of FIELDS) {
        const raw = inputs[key].value.trim();
        body[key] = raw === '' ? null : Number(raw);
        if (raw !== '' && !Number.isInteger(body[key])) { error.textContent = 'Use whole numbers, or leave a field empty for no limit.'; error.hidden = false; return; }
      }
      try { await api('/plans/limits', { method: 'PUT', json: body }); toast('Saved. Learners get the new limits within seconds.'); route(); } catch (err) { error.textContent = err.message; error.hidden = false; }
    };
    shell('limits',
      h('div', {}, h('h1', { text: 'Plan limits' }), h('p', { class: 'muted', text: 'What a learner on the Free plan can do. Premium has no limits. Empty means no limit, 0 means not allowed.' })),
      h('form', { class: 'card stack', onsubmit: save }, h('h2', { text: 'Free plan' }), rows, error,
        h('div', { class: 'row' }, h('button', { class: 'btn primary', type: 'submit', text: 'Save limits' }))));
  }
  return { viewLimits };
}
