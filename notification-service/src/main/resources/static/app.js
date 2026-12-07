// CodeEval notification-service UI: plain JavaScript, polls the REST API every 2 seconds.
const $ = (id) => document.getElementById(id);
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const time = (iso) => (iso ? new Date(iso).toLocaleTimeString() : '');

async function api(path, options = {}) {
  const response = await fetch(path, { headers: { 'Content-Type': 'application/json' }, ...options });
  if (!response.ok) {
    let detail = response.statusText;
    try { const p = await response.json(); detail = (p.errors || [p.detail]).join('; '); } catch (_) { /* no body */ }
    throw new Error(detail);
  }
  return response.status === 204 || response.headers.get('Content-Length') === '0' ? null : response.json().catch(() => null);
}

function message(text, kind) {
  $('message').textContent = text;
  $('message').className = kind;
}

async function loadOptions() {
  const options = await api('/api/subscriptions/options');
  $('format').innerHTML = options.formats.map((f) => `<option>${f}</option>`).join('');
  $('notifyOn').innerHTML = options.notifyOn.map((n) => `<option>${n}</option>`).join('');
  $('format').value = 'SLACK';
}

async function loadSubscriptions() {
  const subs = await api('/api/subscriptions');
  $('subscriptions').innerHTML = subs.length === 0 ? '<li class="empty">No subscriptions yet.</li>' : subs.map((s) => `
    <li>
      <div class="row"><b>${esc(s.name)}</b>
        <span><button class="small secondary" data-test="${s.id}">Send test</button>
        <button class="small danger" data-delete="${s.id}">Delete</button></span></div>
      <div class="meta">${esc(s.targetUrl)}</div>
      <span class="chip">repos: ${esc(s.repositoryFilter)}</span><span class="chip">${esc(s.format)}</span><span class="chip">${esc(s.notifyOn)}</span>
    </li>`).join('');
}

async function loadNotifications() {
  const items = await api('/api/notifications');
  if (items.length === 0) return;
  $('notifications').innerHTML = items.map((n) => `
    <li>
      <div class="row"><span><span class="kind ${esc(n.kind)}">${esc(n.kind)}</span><b>${esc(n.title)}</b></span>
        <span class="meta">${time(n.sentAt)}</span></div>
      <div class="meta">${esc(n.message)}</div>
      ${n.deliveries.map((d) => `<span class="chip ${esc(d.status)}" title="${esc(d.target)}: ${esc(d.detail)}">${esc(d.channel)}: ${esc(d.status)}</span>`).join('')}
    </li>`).join('');
}

async function loadInbox() {
  const items = await api('/api/demo-webhook');
  $('inbox').innerHTML = items.length === 0 ? '<li class="empty">Nothing received yet.</li>' : items.map((p) => {
    let body = p.body;
    try { body = JSON.stringify(JSON.parse(p.body), null, 2); } catch (_) { /* keep raw */ }
    return `<li><span class="meta">${time(p.receivedAt)}</span><pre>${esc(body)}</pre></li>`;
  }).join('');
}

async function refresh() {
  try {
    await Promise.all([loadSubscriptions(), loadNotifications(), loadInbox()]);
  } catch (e) {
    message('Cannot reach the notification service: ' + e.message, 'error');
  }
}

$('subscribe-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  try {
    await api('/api/subscriptions', {
      method: 'POST',
      body: JSON.stringify({ name: $('name').value, targetUrl: $('target').value, repositoryFilter: $('filter').value,
        format: $('format').value, notifyOn: $('notifyOn').value }),
    });
    message('Subscribed. Evaluate a repository on CodeEval, or press "Send test".', 'info');
    $('name').value = '';
    refresh();
  } catch (e) {
    message(e.message, 'error');
  }
});

document.addEventListener('click', async (event) => {
  const test = event.target.dataset.test;
  const del = event.target.dataset.delete;
  try {
    if (test) {
      const d = await api(`/api/subscriptions/${test}/test`, { method: 'POST' });
      message(`Test ${d.status === 'SENT' ? 'sent' : 'failed'}: ${d.detail}`, d.status === 'SENT' ? 'info' : 'error');
    } else if (del) {
      await api(`/api/subscriptions/${del}`, { method: 'DELETE' });
      message('Subscription deleted.', 'info');
    } else if (event.target.id === 'clear') {
      await api('/api/demo-webhook', { method: 'DELETE' });
    } else {
      return;
    }
    refresh();
  } catch (e) {
    message(e.message, 'error');
  }
});

loadOptions().then(refresh);
setInterval(refresh, 2000);
