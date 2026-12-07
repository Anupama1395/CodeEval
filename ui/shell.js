// CodeEval shared page shell: icons, sidebar, toasts and small helpers used by both web UIs.
// One source in ui/, copied into each service's static folder at build time.
(function () {
  const ICONS = {
    grid: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
    list: '<path d="M8 6h13M8 12h13M8 18h13"/><circle cx="4" cy="6" r="1"/><circle cx="4" cy="12" r="1"/><circle cx="4" cy="18" r="1"/>',
    trophy: '<path d="M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0V4z"/><path d="M17 5h3v2a3 3 0 0 1-3 3M7 5H4v2a3 3 0 0 0 3 3"/>',
    bell: '<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/>',
    send: '<path d="m22 2-7 20-4-9-9-4 20-7z"/><path d="M22 2 11 13"/>',
    inbox: '<path d="M22 12h-6l-2 3h-4l-2-3H2"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/>',
    code: '<path d="m16 18 6-6-6-6M8 6l-6 6 6 6"/>',
    github: '<path d="M9 19c-5 1.5-5-2.5-7-3m14 6v-3.87a3.37 3.37 0 0 0-.94-2.61c3.14-.35 6.44-1.54 6.44-7A5.44 5.44 0 0 0 20 4.77 5.07 5.07 0 0 0 19.91 1S18.73.65 16 2.48a13.38 13.38 0 0 0-7 0C6.27.65 5.09 1 5.09 1A5.07 5.07 0 0 0 5 4.77a5.44 5.44 0 0 0-1.5 3.78c0 5.42 3.3 6.61 6.44 7A3.37 3.37 0 0 0 9 18.13V22"/>',
    search: '<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/>',
    check: '<path d="M20 6 9 17l-5-5"/>',
    checkCircle: '<circle cx="12" cy="12" r="9"/><path d="m8.5 12 2.5 2.5 4.5-5"/>',
    x: '<path d="M18 6 6 18M6 6l12 12"/>',
    alert: '<circle cx="12" cy="12" r="9"/><path d="M12 8v4M12 16h.01"/>',
    clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    activity: '<path d="M22 12h-4l-3 9L9 3l-3 9H2"/>',
    gauge: '<path d="M12 14 15.5 10.5"/><path d="M3.3 17a9 9 0 1 1 17.4 0"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    trash: '<path d="M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6"/>',
    external: '<path d="M15 3h6v6M10 14 21 3M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/>',
    lightbulb: '<path d="M9 18h6M10 22h4M12 2a7 7 0 0 0-4 12.7V17h8v-2.3A7 7 0 0 0 12 2z"/>',
    star: '<path d="m12 3 2.9 5.9 6.1.9-4.5 4.3 1.1 6.1L12 17.3 6.4 20.2l1.1-6.1L3 9.8l6.1-.9z"/>',
    download: '<path d="M12 3v12M7 10l5 5 5-5M5 21h14"/>',
    zap: '<path d="M13 2 3 14h9l-1 8 10-12h-9l1-8z"/>',
    chart: '<path d="M3 3v18h18"/><path d="m7 15 4-4 3 3 5-6"/>',
    columns: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M12 4v16"/>',
  };
  const icon = (name, cls = 'icon') => `<svg class="${cls}" aria-hidden="true"><use href="#ce-${name}"/></svg>`;

  function sprite() {
    const svg = Object.entries(ICONS).map(([k, v]) => `<symbol id="ce-${k}" viewBox="0 0 24 24">${v}</symbol>`).join('');
    document.body.insertAdjacentHTML('afterbegin', `<svg width="0" height="0" style="position:absolute">${svg}</svg>`);
  }

  // Both UIs share one sidebar. Pages of the other service are reached on its own port.
  const PORTS = { evaluations: 8090, notifications: 8093 };
  function base(app, here) {
    return app === here ? '' : `${location.protocol}//${location.hostname}:${PORTS[app]}/`;
  }

  const NAV = [
    { label: 'Evaluate', items: [
      { id: 'overview', app: 'evaluations', href: '#/', text: 'Overview', icon: 'grid' },
      { id: 'evaluations', app: 'evaluations', href: '#/evaluations', text: 'Evaluations', icon: 'list' },
      { id: 'pipeline', app: 'evaluations', href: '#/pipeline', text: 'Live pipeline', icon: 'activity' },
      { id: 'leaderboard', app: 'evaluations', href: '#/leaderboard', text: 'Leaderboard', icon: 'trophy' },
      { id: 'insights', app: 'evaluations', href: '#/insights', text: 'Insights', icon: 'chart' },
      { id: 'compare', app: 'evaluations', href: '#/compare', text: 'Compare', icon: 'columns' },
    ] },
    { label: 'Notify', items: [
      { id: 'subscriptions', app: 'notifications', href: '#/', text: 'Subscriptions', icon: 'bell' },
      { id: 'deliveries', app: 'notifications', href: '#/deliveries', text: 'Delivery log', icon: 'send' },
      { id: 'inbox', app: 'notifications', href: '#/inbox', text: 'Test inbox', icon: 'inbox' },
    ] },
  ];

  function sidebar(here) {
    const el = document.getElementById('sidebar');
    el.innerHTML = `
      <a class="logo" href="${base('evaluations', here)}#/"><span class="logo-mark">${icon('code')}</span>CodeEval</a>
      ${NAV.map(group => `
        <div class="nav-label">${group.label}</div>
        <nav class="nav">${group.items.map(i => `
          <a data-nav="${i.id}" data-app="${i.app}" href="${base(i.app, here)}${i.href}">${icon(i.icon)}<span>${i.text}</span>
            ${i.badge ? `<span class="badge" id="${i.badge}"></span>` : ''}</a>`).join('')}
        </nav>`).join('')}
      <div class="sidebar-footer">
        <span class="health"><span class="dot" id="health-dot"></span><span id="health-text">Checking service…</span></span>
        <a href="/actuator/health" target="_blank" rel="noopener">Service health</a>
      </div>`;
    checkHealth();
    setInterval(checkHealth, 10000);
  }

  function setActive(id) {
    document.querySelectorAll('.nav a').forEach(a => a.classList.toggle('active', a.dataset.nav === id));
  }

  async function checkHealth() {
    const dot = document.getElementById('health-dot');
    const text = document.getElementById('health-text');
    try {
      const r = await fetch('/actuator/health');
      const up = r.ok && (await r.json()).status === 'UP';
      dot.className = 'dot ' + (up ? 'on' : 'off');
      text.textContent = up ? 'Service online' : 'Service degraded';
    } catch (_) {
      dot.className = 'dot off';
      text.textContent = 'Service unreachable';
    }
  }

  const esc = value => String(value ?? '').replace(/[&<>"']/g,
    c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  async function api(path, options = {}) {
    const response = await fetch(path, { headers: { 'Content-Type': 'application/json' }, ...options });
    let body = null;
    const text = await response.text();
    if (text) { try { body = JSON.parse(text); } catch (_) { body = text; } }
    if (!response.ok) {
      const detail = body && typeof body === 'object' ? (body.errors || [body.detail || body.title]).join(' ') : response.statusText;
      const error = new Error(detail || `Request failed (${response.status})`);
      error.status = response.status;
      throw error;
    }
    return { status: response.status, body };
  }

  let toastTimer;
  function toast(text, kind = 'info') {
    let el = document.getElementById('toast');
    if (!el) {
      document.body.insertAdjacentHTML('beforeend', '<div id="toast" class="toast alert" role="status" hidden></div>');
      el = document.getElementById('toast');
    }
    const glyph = kind === 'error' ? 'alert' : kind === 'success' ? 'checkCircle' : 'activity';
    el.className = `toast alert alert-${kind}`;
    el.innerHTML = `${icon(glyph)}<div>${esc(text)}</div>`;
    el.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { el.hidden = true; }, 5000);
  }

  function ago(iso) {
    if (!iso) return '';
    const s = Math.round((Date.now() - new Date(iso)) / 1000);
    if (s < 45) return 'just now';
    if (s < 3600) return `${Math.round(s / 60)} min ago`;
    if (s < 86400) return `${Math.round(s / 3600)} h ago`;
    return new Date(iso).toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
  }
  const dateTime = iso => iso ? new Date(iso).toLocaleString(undefined, { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' }) : '–';

  function empty(glyph, title, text, action = '') {
    return `<div class="empty-state"><div class="icon-wrap">${icon(glyph, '')}</div><h3>${esc(title)}</h3>
      ${text ? `<p>${esc(text)}</p>` : ''}${action}</div>`;
  }

  // Client-side pages for lists the API returns whole.
  function paginate(rows, page, size) {
    const pages = Math.max(1, Math.ceil(rows.length / size));
    const current = Math.min(Math.max(1, page), pages);
    const from = (current - 1) * size;
    return { items: rows.slice(from, from + size), page: current, pages, from: rows.length ? from + 1 : 0, to: Math.min(from + size, rows.length), total: rows.length };
  }
  function pager(p, noun) {
    if (p.pages <= 1) return p.total ? `<div class="pagination"><span>Showing ${p.total} ${noun}</span></div>` : '';
    const nums = [];
    for (let n = 1; n <= p.pages; n++) {
      if (n === 1 || n === p.pages || Math.abs(n - p.page) <= 1) nums.push(n);
      else if (nums[nums.length - 1] !== 0) nums.push(0);
    }
    return `<div class="pagination"><span>Showing ${p.from}–${p.to} of ${p.total} ${noun}</span><div class="pages">
      <button data-page="${p.page - 1}" ${p.page === 1 ? 'disabled' : ''}>‹</button>
      ${nums.map(n => n === 0 ? '<span class="muted" style="padding:3px 4px">…</span>'
        : `<button data-page="${n}" class="${n === p.page ? 'current' : ''}">${n}</button>`).join('')}
      <button data-page="${p.page + 1}" ${p.page === p.pages ? 'disabled' : ''}>›</button></div></div>`;
  }

  // Tiny hash router: routes is a list of [regex, handler(match, queryParams)].
  function router(routes) {
    const run = () => {
      const [path, query] = (location.hash.replace(/^#/, '') || '/').split('?');
      for (const [pattern, handler] of routes) {
        const m = path.match(pattern);
        if (m) { drawn = new WeakMap(); handler(m, new URLSearchParams(query || '')); window.scrollTo(0, 0); return; }
      }
      location.hash = '#/';
    };
    window.addEventListener('hashchange', run);
    run();
  }

  // Polled views redraw only when the markup changed, so clicks and focus are not lost every few seconds.
  let drawn = new WeakMap();
  function render(el, html) {
    if (el && drawn.get(el) !== html) { el.innerHTML = html; drawn.set(el, html); }
  }

  window.CodeEval = { render, icon, sprite, sidebar, setActive, esc, api, toast, ago, dateTime, empty, paginate, pager, router };
})();
