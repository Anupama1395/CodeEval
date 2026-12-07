// CodeEval notifications UI. Talks only to this service's REST API (same origin); pages are hash routes.
const { render, icon, esc, api, toast, ago, dateTime, empty, paginate, pager } = CodeEval;
const view = document.getElementById('view');
const crumbs = document.getElementById('crumbs');
const EVALUATIONS = `${location.protocol}//${location.hostname}:8090/#/evaluations/`;
const NOTIFY_ON = { ALL: 'Every result', FAILURES: 'Failures only', LOW_GRADES: 'Grade D or F, and failures' };
const FORMAT = { SLACK: 'Slack', DISCORD: 'Discord', JSON: 'JSON' };
const KIND = { COMPLETED: 'Completed', FAILED: 'Failed' };
const DEMO_URL = `${location.origin}/api/demo-webhook`;
let timer = null;

const setCrumbs = text => { crumbs.innerHTML = `<a href="#/">Notifications</a><span class="sep">/</span><span class="here">${esc(text)}</span>`; };
const poll = (fn, ms) => { clearInterval(timer); timer = setInterval(fn, ms); };
const header = (title, lead, actions = '') =>
  `<div class="page-header"><div><h1>${title}</h1><p class="lead">${lead}</p></div>${actions}</div>`;
const loadingRows = `<table class="loading"><tbody>${'<tr><td><div class="skeleton"></div></td></tr>'.repeat(4)}</tbody></table>`;
const unreachable = e => empty('alert', 'Cannot reach the notification service', e.message,
  '<button class="btn-secondary" onclick="location.reload()">Try again</button>');

// ---------- subscriptions ----------
function subscriptionForm(options) {
  return `
    <form class="card" id="sub-form" style="margin-bottom:20px">
      <div class="card-header"><div><h2>New subscription</h2><p>Send a message to a webhook whenever an evaluation matches.</p></div>
        <button type="button" class="btn-ghost btn-sm" id="cancel">${icon('x')}Close</button></div>
      <div class="card-body">
        <div class="grid grid-2" style="gap:16px">
          <div class="field"><label for="name">Name</label>
            <input id="name" placeholder="For example: Team Slack channel" maxlength="80">
            <div class="help">Shown in the delivery log. Optional.</div></div>
          <div class="field"><label for="target">Webhook URL</label>
            <input id="target" required value="${esc(DEMO_URL)}">
            <div class="help">Paste a Slack or Discord incoming-webhook URL, or keep the built-in <a href="#/inbox">test inbox</a>.</div></div>
        </div>
        <div class="field-row">
          <div class="field"><label for="filter">Repositories</label><input id="filter" value="*">
            <div class="help"><code>*</code> for all, <code>owner/*</code> or <code>owner/name</code></div></div>
          <div class="field"><label for="format">Message format</label>
            <select id="format">${options.formats.map(f => `<option value="${f}" ${f === 'SLACK' ? 'selected' : ''}>${FORMAT[f] || f}</option>`).join('')}</select></div>
          <div class="field"><label for="notifyOn">Notify on</label>
            <select id="notifyOn">${options.notifyOn.map(n => `<option value="${n}">${NOTIFY_ON[n] || n}</option>`).join('')}</select></div>
        </div>
      </div>
      <div class="card-footer"><span>Use <b>Send test</b> afterwards to check the webhook.</span>
        <button type="submit" id="save">${icon('plus')}Create subscription</button></div>
    </form>`;
}

async function subscriptions(_, params) {
  CodeEval.setActive('subscriptions');
  setCrumbs('Subscriptions');
  view.innerHTML = header('Subscriptions',
      'Webhooks that hear about finished evaluations. Each one has a repository filter and a rule for which results to send.')
    + '<div id="form-slot"></div><div class="stats" id="stats"></div>'
    + `<section class="card"><div class="card-header"><h2>Active subscriptions</h2><span class="count muted" id="count"></span></div>
        <div id="subs">${loadingRows}</div></section>`;

  let options;
  try { options = (await api('/api/subscriptions/options')).body; }
  catch (e) { view.innerHTML = `<div class="card">${unreachable(e)}</div>`; return; }

  const openForm = () => {
    const slot = document.getElementById('form-slot');
    if (slot.firstChild) { document.getElementById('name').focus(); return; }
    slot.innerHTML = subscriptionForm(options);
    document.getElementById('name').focus();
    document.getElementById('cancel').addEventListener('click', () => { slot.innerHTML = ''; });
    document.getElementById('sub-form').addEventListener('submit', async event => {
      event.preventDefault();
      const save = document.getElementById('save');
      save.disabled = true;
      try {
        const { body } = await api('/api/subscriptions', { method: 'POST', body: JSON.stringify({
          name: document.getElementById('name').value, targetUrl: document.getElementById('target').value,
          repositoryFilter: document.getElementById('filter').value, format: document.getElementById('format').value,
          notifyOn: document.getElementById('notifyOn').value }) });
        toast(`Subscription "${body.name}" created.`, 'success');
        slot.innerHTML = '';
        load();
      } catch (e) { toast(e.message, 'error'); save.disabled = false; }
    });
  };
  if (params.get('new')) { openForm(); history.replaceState(null, '', '#/'); }

  const load = async () => {
    try {
      const [{ body: subs }, { body: sent }] = await Promise.all([api('/api/subscriptions'), api('/api/notifications')]);
      const deliveries = sent.flatMap(n => n.deliveries);
      const failed = deliveries.filter(d => d.status !== 'SENT').length;
      render(document.getElementById('stats'), [
        ['bell', '', subs.length, 'Subscriptions'],
        ['send', '', sent.length, 'Recent notifications'],
        ['checkCircle', 'pass', deliveries.length - failed, 'Deliveries succeeded'],
        ['alert', failed ? 'fail' : '', failed, 'Deliveries failed'],
      ].map(([i, cls, v, l]) => `<div class="stat"><div class="stat-icon ${cls}">${icon(i)}</div><div><div class="value">${v}</div><div class="label">${l}</div></div></div>`).join(''));
      document.getElementById('count').textContent = subs.length ? `${subs.length} total` : '';
      render(document.getElementById('subs'), !subs.length
        ? empty('bell', 'No subscriptions yet', 'Add one to post evaluation results to Slack, Discord or any webhook.',
            '<button class="btn" data-add>' + icon('plus') + 'Add subscription</button>')
        : `<div class="table-wrap"><table>
          <thead><tr><th>Subscription</th><th>Repositories</th><th>Format</th><th>Notify on</th><th>Created</th><th></th></tr></thead>
          <tbody>${subs.map(s => `<tr>
            <td><div class="primary">${esc(s.name)}</div><div class="secondary"><code>${esc(s.targetUrl)}</code></div></td>
            <td><span class="tag"><code>${esc(s.repositoryFilter)}</code></span></td>
            <td>${esc(FORMAT[s.format] || s.format)}</td>
            <td>${esc(NOTIFY_ON[s.notifyOn] || s.notifyOn)}</td>
            <td class="muted nowrap" title="${esc(dateTime(s.createdAt))}">${ago(s.createdAt)}</td>
            <td class="num nowrap"><button class="btn-secondary btn-sm" data-test="${s.id}">${icon('send')}Send test</button>
              <button class="btn-danger btn-sm" data-delete="${s.id}" data-name="${esc(s.name)}" aria-label="Delete ${esc(s.name)}">${icon('trash')}</button></td>
          </tr>`).join('')}</tbody></table></div>`);
    } catch (e) { toast(`Cannot reach the notification service: ${e.message}`, 'error'); }
  };
  view.querySelector('#subs').addEventListener('click', async event => {
    const add = event.target.closest('[data-add]');
    const test = event.target.closest('[data-test]');
    const del = event.target.closest('[data-delete]');
    try {
      if (add) openForm();
      if (test) {
        test.disabled = true;
        const { body: d } = await api(`/api/subscriptions/${test.dataset.test}/test`, { method: 'POST' });
        toast(d.status === 'SENT' ? `Test delivered (${d.detail}).` : `Test failed: ${d.detail}`, d.status === 'SENT' ? 'success' : 'error');
        test.disabled = false;
      }
      if (del && confirm(`Delete the subscription "${del.dataset.name}"? It will stop receiving notifications.`)) {
        await api(`/api/subscriptions/${del.dataset.delete}`, { method: 'DELETE' });
        toast('Subscription deleted.', 'success');
        load();
      }
    } catch (e) { toast(e.message, 'error'); }
  });
  load();
  poll(load, 5000);
}

// ---------- delivery log ----------
function deliveries(_, params) {
  CodeEval.setActive('deliveries');
  setCrumbs('Delivery log');
  const state = { q: params.get('q') || '', kind: params.get('kind') || '', outcome: params.get('outcome') || '', page: 1 };
  view.innerHTML = header('Delivery log',
      'The last 30 notifications this service sent, and how each delivery went. Select one to open its evaluation.')
    + `<section class="card">
        <form class="toolbar" id="filters">
          <div class="search">${icon('search')}<label class="sr-only" for="q">Search</label>
            <input id="q" type="search" placeholder="Search repository or message" value="${esc(state.q)}"></div>
          <label class="sr-only" for="kind">Result</label>
          <select id="kind"><option value="">All results</option>
            ${Object.entries(KIND).map(([k, v]) => `<option value="${k}" ${k === state.kind ? 'selected' : ''}>${v}</option>`).join('')}</select>
          <label class="sr-only" for="outcome">Delivery</label>
          <select id="outcome"><option value="">All deliveries</option>
            <option value="ok" ${state.outcome === 'ok' ? 'selected' : ''}>All delivered</option>
            <option value="failed" ${state.outcome === 'failed' ? 'selected' : ''}>Has a failed delivery</option></select>
          <span class="spacer"></span><span class="count" id="count"></span>
        </form>
        <div id="log">${loadingRows}</div>
      </section>`;
  let rows = [];
  const draw = () => {
    const q = state.q.trim().toLowerCase();
    const shown = rows.filter(n => (!q || `${n.repository} ${n.title} ${n.message}`.toLowerCase().includes(q))
      && (!state.kind || n.kind === state.kind)
      && (!state.outcome || (state.outcome === 'failed') === n.deliveries.some(d => d.status !== 'SENT')));
    document.getElementById('count').textContent = `${shown.length} of ${rows.length}`;
    const p = paginate(shown, state.page, 12);
    render(document.getElementById('log'), !rows.length
      ? empty('send', 'Nothing sent yet', 'Notifications appear here when an evaluation finishes and matches a subscription.',
          `<a class="btn" href="${EVALUATIONS.replace('evaluations/', '')}">Evaluate a repository</a>`)
      : !shown.length ? empty('search', 'No notifications match these filters', '')
      : `<div class="table-wrap"><table>
        <thead><tr><th>Notification</th><th>Result</th><th>Deliveries</th><th>Sent</th></tr></thead>
        <tbody>${p.items.map(n => `<tr class="clickable" data-href="${EVALUATIONS}${esc(n.evaluationId)}">
          <td style="max-width:520px"><div class="primary">${esc(n.title)}</div><div class="secondary">${esc(n.message)}</div></td>
          <td><span class="pill pill-${esc(n.kind)}">${esc(KIND[n.kind] || n.kind)}</span></td>
          <td>${n.deliveries.map(d => `<span class="tag" title="${esc(d.target)}: ${esc(d.detail)}">
            <span class="dot ${d.status === 'SENT' ? 'on' : 'off'}" style="width:6px;height:6px;box-shadow:none;margin-right:5px;vertical-align:1px"></span>${esc(d.channel)}</span>`).join('')}</td>
          <td class="muted nowrap" title="${esc(dateTime(n.sentAt))}">${ago(n.sentAt)}</td></tr>`).join('')}</tbody></table></div>
        ${pager(p, 'notifications')}`);
  };
  document.getElementById('filters').addEventListener('submit', e => e.preventDefault());
  document.getElementById('q').addEventListener('input', e => { state.q = e.target.value; state.page = 1; draw(); });
  document.getElementById('kind').addEventListener('change', e => { state.kind = e.target.value; state.page = 1; draw(); });
  document.getElementById('outcome').addEventListener('change', e => { state.outcome = e.target.value; state.page = 1; draw(); });
  view.querySelector('section.card').addEventListener('click', e => {
    const page = e.target.closest('[data-page]');
    if (page && !page.disabled) { state.page = +page.dataset.page; draw(); return; }
    const row = e.target.closest('[data-href]');
    if (row) location.href = row.dataset.href;
  });
  const load = async () => {
    try { rows = (await api('/api/notifications')).body; draw(); }
    catch (e) { render(document.getElementById('log'), unreachable(e)); }
  };
  load();
  poll(load, 4000);
}

// ---------- test inbox ----------
function inbox() {
  CodeEval.setActive('inbox');
  setCrumbs('Test inbox');
  view.innerHTML = header('Test inbox',
      `A built-in webhook receiver for trying subscriptions without Slack or Discord. Point a subscription at
       <code>${esc(DEMO_URL)}</code> and the payloads it receives show up here.`,
      `<button class="btn-secondary" id="clear">${icon('trash')}Clear inbox</button>`)
    + `<section class="card"><div class="card-header"><h2>Received payloads</h2><span class="muted" id="count"></span></div>
        <div id="payloads">${loadingRows}</div></section>`;
  document.getElementById('clear').addEventListener('click', async () => {
    try { await api('/api/demo-webhook', { method: 'DELETE' }); toast('Inbox cleared.', 'success'); load(); }
    catch (e) { toast(e.message, 'error'); }
  });
  const load = async () => {
    try {
      const items = (await api('/api/demo-webhook')).body;
      document.getElementById('count').textContent = items.length ? `${items.length} received` : '';
      render(document.getElementById('payloads'), !items.length
        ? empty('inbox', 'The inbox is empty', 'Use "Send test" on a subscription, or evaluate a repository.',
            '<a class="btn btn-secondary" href="#/">Go to subscriptions</a>')
        : `<ul class="list">${items.map(p => {
            let body = p.body, summary = '';
            try {
              const json = JSON.parse(p.body);
              body = JSON.stringify(json, null, 2);
              summary = json.text || json.content || json.title || json.embeds?.[0]?.title || '';
            } catch (_) { /* not JSON: show as received */ }
            return `<li><div class="row"><span class="title">${icon('inbox')}${esc(summary || 'Payload')}</span>
              <span class="muted" title="${esc(dateTime(p.receivedAt))}">${ago(p.receivedAt)}</span></div><pre>${esc(body)}</pre></li>`;
          }).join('')}</ul>`);
    } catch (e) { render(document.getElementById('payloads'), unreachable(e)); }
  };
  load();
  poll(load, 3000);
}

// ---------- boot ----------
CodeEval.sprite();
CodeEval.sidebar('notifications');
CodeEval.router([
  [/^\/$/, subscriptions],
  [/^\/deliveries$/, deliveries],
  [/^\/inbox$/, inbox],
]);
