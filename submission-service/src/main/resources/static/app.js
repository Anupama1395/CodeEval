// CodeEval evaluations UI. Talks only to this service's REST API (same origin); pages are hash routes.
const { render, icon, esc, api, toast, ago, dateTime, empty, paginate, pager } = CodeEval;
const API = '/api/evaluations';
const view = document.getElementById('view');
const crumbs = document.getElementById('crumbs');
const IN_FLIGHT = ['PENDING', 'QUEUED', 'ANALYZING'];
const STATUS_LABEL = { PENDING: 'Pending', QUEUED: 'Queued', ANALYZING: 'Analyzing', COMPLETED: 'Completed', FAILED: 'Failed' };
const PAGE_SIZE = 15;
let timer = null;

// ---------- small renderers ----------
const pill = s => `<span class="pill pill-${esc(s)}">${STATUS_LABEL[s] || esc(s)}</span>`;
const grade = (g, cls = '') => g ? `<span class="grade grade-${esc(g)} ${cls}">${esc(g)}</span>` : '<span class="muted">–</span>';
// Colours follow the grade bands: A/B green, C amber, D/F red (analyzer Grade: A 85, B 70, C 55, D 40).
const band = v => v >= 70 ? 'hi' : v >= 55 ? 'mid' : 'lo';
const scorebar = v => v == null ? '<span class="muted">–</span>'
  : `<div class="scorebar"><div class="track"><div class="fill ${band(v)}" style="width:${v}%"></div></div><span class="val">${v.toFixed(1)}</span></div>`;
const seconds = ms => ms == null ? '–' : ms < 1000 ? `${ms} ms` : `${(ms / 1000).toFixed(1)} s`;
const repoCell = e => `<div class="primary">${esc(e.repository)}</div>
  <div class="secondary">${esc(e.primaryLanguage || (IN_FLIGHT.includes(e.status) ? 'Fetching repository…' : '—'))}</div>`;

function setCrumbs(...parts) {
  crumbs.innerHTML = parts.map((p, i) => i === parts.length - 1
    ? `<span class="here">${esc(p[0])}</span>`
    : `<a href="${p[1]}">${esc(p[0])}</a><span class="sep">/</span>`).join('');
}
function poll(fn, ms = 2500) { clearInterval(timer); timer = setInterval(fn, ms); }
function failure(error) {
  view.innerHTML = `<div class="card">${empty('alert', 'Cannot reach the evaluation service', error.message,
    '<button class="btn-secondary" onclick="location.reload()">Try again</button>')}</div>`;
}

// ---------- submit ----------
function submitForm() {
  return `
    <form class="card card-body" id="submit-form" autocomplete="off">
      <label for="repo-url">GitHub repository</label>
      <div class="input-group input-lg">
        <div class="with-icon">${icon('github')}
          <input id="repo-url" name="repositoryUrl" placeholder="https://github.com/owner/repository or owner/repository" required></div>
        <button type="submit" id="submit-btn">${icon('zap')}Evaluate</button>
      </div>
      <div class="suggestions">Examples:
        ${['spring-projects/spring-petclinic', 'psf/requests', 'expressjs/express', 'golang/example']
          .map(r => `<button type="button" data-repo="${r}">${r}</button>`).join('')}
      </div>
    </form>`;
}
function bindSubmit() {
  const form = document.getElementById('submit-form');
  const input = document.getElementById('repo-url');
  form.querySelectorAll('[data-repo]').forEach(b => b.addEventListener('click', () => { input.value = b.dataset.repo; input.focus(); }));
  form.addEventListener('submit', async event => {
    event.preventDefault();
    const button = document.getElementById('submit-btn');
    button.disabled = true;
    try {
      const { status, body } = await api(API, { method: 'POST', body: JSON.stringify({ repositoryUrl: input.value }) });
      toast(status === 202 ? `${body.repository} queued for evaluation.` : `${body.repository} is already being evaluated.`, 'success');
      location.hash = `#/evaluations/${body.id}`;
    } catch (e) {
      toast(e.message, 'error');
      input.focus();
    } finally {
      button.disabled = false;
    }
  });
}

// ---------- overview ----------
function overview() {
  CodeEval.setActive('overview');
  setCrumbs(['Overview']);
  view.innerHTML = `
    <div class="page-header"><div><h1>Overview</h1>
      <p class="lead">Score any public GitHub repository on documentation, testing, structure, CI/CD, activity and community health.</p></div></div>
    ${submitForm()}
    <div class="stats" id="stats" style="margin-top:20px">${'<div class="stat"><div class="skeleton" style="width:100%"></div></div>'.repeat(4)}</div>
    <div class="grid grid-3-1">
      <section class="card">
        <div class="card-header"><div><h2>Recent evaluations</h2><p>Updates live as the services work.</p></div>
          <a class="btn btn-secondary btn-sm" href="#/evaluations">View all</a></div>
        <div id="recent"></div>
      </section>
      <section class="card">
        <div class="card-header"><div><h2>Grade distribution</h2><p>Last 50 evaluations</p></div></div>
        <div class="card-body" id="dist"></div>
      </section>
    </div>`;
  bindSubmit();
  const load = async () => {
    try {
      const [{ body: rows }, { body: stats }] = await Promise.all([api(API), api(`${API}/stats`)]);
      renderStats(stats);
      renderRecent(rows.slice(0, 6));
      renderDistribution(rows);
    } catch (e) { toast(`Cannot reach the evaluation service: ${e.message}`, 'error'); }
  };
  load();
  poll(load);
}
function renderStats(stats) {
  const s = stats.byStatus;
  const total = Object.values(s).reduce((a, b) => a + b, 0);
  const inFlight = s.PENDING + s.QUEUED + s.ANALYZING;
  const cards = [
    ['list', '', total, 'Evaluations'],
    ['checkCircle', 'pass', s.COMPLETED, 'Completed'],
    ['activity', 'warn', inFlight, inFlight ? 'In progress now' : 'In progress'],
    ['gauge', '', stats.averageScore ?? '–', 'Average score'],
  ];
  render(document.getElementById('stats'), cards.map(([i, cls, value, label]) =>
    `<div class="stat"><div class="stat-icon ${cls}">${icon(i)}</div><div><div class="value">${esc(value)}</div><div class="label">${label}</div></div></div>`).join(''));
}
function renderRecent(rows) {
  const el = document.getElementById('recent');
  if (!rows.length) {
    render(el, empty('github', 'No evaluations yet', 'Paste a repository above to run the first one.'));
    return;
  }
  render(el, `<div class="table-wrap"><table>
    <thead><tr><th>Repository</th><th>Status</th><th>Score</th><th>Grade</th><th>Submitted</th></tr></thead>
    <tbody>${rows.map(e => `<tr class="clickable" data-href="#/evaluations/${esc(e.id)}">
      <td>${repoCell(e)}</td><td>${pill(e.status)}</td><td>${scorebar(e.overallScore)}</td>
      <td>${grade(e.grade)}</td><td class="muted nowrap">${ago(e.createdAt)}</td></tr>`).join('')}</tbody></table></div>`);
}
function renderDistribution(rows) {
  const done = rows.filter(r => r.grade);
  const el = document.getElementById('dist');
  if (!done.length) { render(el, '<p class="muted" style="margin:0">Grades appear once an evaluation completes.</p>'); return; }
  const counts = Object.fromEntries('ABCDF'.split('').map(g => [g, done.filter(r => r.grade === g).length]));
  const max = Math.max(...Object.values(counts), 1);
  render(el, `<div class="dist">${Object.entries(counts).map(([g, n]) => `
    <div class="dist-row">${grade(g)}<div class="track"><div class="fill fill-${g}" style="width:${n / max * 100}%"></div></div>
    <span class="n">${n}</span></div>`).join('')}</div>
    <p class="help" style="margin-top:16px">A ≥ 85 · B ≥ 70 · C ≥ 55 · D ≥ 40 · F below 40</p>`);
}

// ---------- evaluations list ----------
function evaluations(_, params) {
  CodeEval.setActive('evaluations');
  setCrumbs(['Evaluations']);
  const state = { q: params.get('q') || '', status: params.get('status') || '', grade: params.get('grade') || '', page: +params.get('page') || 1 };
  view.innerHTML = `
    <div class="page-header"><div><h1>Evaluations</h1>
      <p class="lead">The 50 most recent evaluations, with status, score and grade. Select one to see the full report.</p></div></div>
    <section class="card">
      <form class="toolbar" id="filters">
        <div class="search">${icon('search')}<label class="sr-only" for="q">Search</label>
          <input id="q" type="search" placeholder="Search repository or language" value="${esc(state.q)}"></div>
        <label class="sr-only" for="status">Status</label>
        <select id="status"><option value="">All statuses</option>
          ${Object.entries(STATUS_LABEL).map(([k, v]) => `<option value="${k}" ${k === state.status ? 'selected' : ''}>${v}</option>`).join('')}</select>
        <label class="sr-only" for="grade">Grade</label>
        <select id="grade"><option value="">All grades</option>
          ${'ABCDF'.split('').map(g => `<option ${g === state.grade ? 'selected' : ''}>${g}</option>`).join('')}</select>
        <button type="button" class="btn-ghost" id="clear" hidden>Clear filters</button>
        <span class="spacer"></span><span class="count" id="count"></span>
      </form>
      <div id="table"><table class="loading"><tbody>${'<tr><td><div class="skeleton"></div></td></tr>'.repeat(5)}</tbody></table></div>
    </section>`;

  let rows = [];
  const draw = () => {
    const q = state.q.trim().toLowerCase();
    const shown = rows.filter(r => (!q || r.repository.toLowerCase().includes(q) || (r.primaryLanguage || '').toLowerCase().includes(q))
      && (!state.status || r.status === state.status) && (!state.grade || r.grade === state.grade));
    const active = q || state.status || state.grade;
    document.getElementById('clear').hidden = !active;
    document.getElementById('count').textContent = `${shown.length} of ${rows.length}`;
    const p = paginate(shown, state.page, PAGE_SIZE);
    const el = document.getElementById('table');
    if (!rows.length) {
      render(el, empty('github', 'No evaluations yet', 'Submit a repository to see it here.', '<a class="btn" href="#/">New evaluation</a>'));
    } else if (!shown.length) {
      render(el, empty('search', 'No evaluations match these filters', '', '<button class="btn-secondary" data-clear>Clear filters</button>'));
    } else {
      render(el, `<div class="table-wrap"><table>
        <thead><tr><th>Repository</th><th>Status</th><th>Score</th><th>Grade</th><th class="num">Stars</th><th>Duration</th><th>Submitted</th></tr></thead>
        <tbody>${p.items.map(e => `<tr class="clickable" data-href="#/evaluations/${esc(e.id)}">
          <td>${repoCell(e)}</td><td>${pill(e.status)}</td><td>${scorebar(e.overallScore)}</td><td>${grade(e.grade)}</td>
          <td class="num">${e.stars == null ? '–' : e.stars.toLocaleString()}</td>
          <td class="muted nowrap">${seconds(e.durationMillis)}</td>
          <td class="muted nowrap" title="${esc(dateTime(e.createdAt))}">${ago(e.createdAt)}</td></tr>`).join('')}</tbody></table></div>
        ${pager(p, 'evaluations')}`);
    }
    const query = new URLSearchParams(Object.entries(state).filter(([k, v]) => v && !(k === 'page' && v === 1))).toString();
    history.replaceState(null, '', `#/evaluations${query ? '?' + query : ''}`);
  };
  const reset = () => { Object.assign(state, { q: '', status: '', grade: '', page: 1 }); evaluations(null, new URLSearchParams()); };
  const form = document.getElementById('filters');
  form.addEventListener('submit', e => e.preventDefault());
  document.getElementById('q').addEventListener('input', e => { state.q = e.target.value; state.page = 1; draw(); });
  document.getElementById('status').addEventListener('change', e => { state.status = e.target.value; state.page = 1; draw(); });
  document.getElementById('grade').addEventListener('change', e => { state.grade = e.target.value; state.page = 1; draw(); });
  document.getElementById('clear').addEventListener('click', reset);
  view.querySelector('section.card').addEventListener('click', e => {
    if (e.target.closest('[data-clear]')) reset();
    const page = e.target.closest('[data-page]');
    if (page && !page.disabled) { state.page = +page.dataset.page; draw(); }
  });
  const load = async () => {
    try { rows = (await api(API)).body; draw(); } catch (e) { failure(e); clearInterval(timer); }
  };
  load();
  poll(load, 4000);
}

// ---------- evaluation detail ----------
const STEPS = [['Submitted', 'Request accepted'], ['Fetched', 'Read from GitHub'], ['Analyzed', 'Six categories scored'], ['Completed', 'Report ready']];
function pipeline(e) {
  const reached = { PENDING: 0, QUEUED: 1, ANALYZING: 2, COMPLETED: 4 }[e.status];
  const failedAt = e.status === 'FAILED' ? { SUBMISSION: 0, FETCH: 1, ANALYSIS: 2 }[e.failedStage] ?? 1 : -1;
  return `<div class="steps">${STEPS.map(([title, sub], i) => {
    let cls = '', glyph = '';
    if (failedAt >= 0) { cls = i < failedAt ? 'done' : i === failedAt ? 'failed' : ''; }
    else { cls = i < reached ? 'done' : i === reached ? 'now' : ''; }
    if (cls === 'done') glyph = icon('check'); else if (cls === 'failed') glyph = icon('x');
    return `<div class="step ${cls}"><span class="bullet">${glyph}</span><b>${title}</b>${sub}</div>`;
  }).join('')}</div>`;
}
function category(c) {
  return `<div class="category">
    <div class="category-head"><h3>${esc(c.category)}<span class="weight">${Math.round(c.weight * 100)}% of score</span></h3>
      <span class="score">${c.score}</span></div>
    <div class="scorebar"><div class="track"><div class="fill ${band(c.score)}" style="width:${c.score}%"></div></div></div>
    <ul class="checks">
      ${c.findings.map(f => `<li class="ok">${icon('check')}<span>${esc(f)}</span></li>`).join('')}
      ${c.recommendations.map(r => `<li class="todo">${icon('lightbulb')}<span>${esc(r)}</span></li>`).join('')}
    </ul></div>`;
}
function detail(match) {
  CodeEval.setActive('evaluations');
  const id = match[1];
  setCrumbs(['Evaluations', '#/evaluations'], ['Loading…']);
  view.innerHTML = '<div class="card card-body"><div class="skeleton" style="width:40%;margin-bottom:12px"></div><div class="skeleton"></div></div>';
  const load = async () => {
    let e;
    try { e = (await api(`${API}/${encodeURIComponent(id)}`)).body; }
    catch (err) {
      clearInterval(timer);
      view.innerHTML = `<div class="card">${err.status === 404
        ? empty('search', 'Evaluation not found', 'It may have been submitted to a different database.', '<a class="btn" href="#/evaluations">Back to evaluations</a>')
        : empty('alert', 'Cannot load this evaluation', err.message)}</div>`;
      return;
    }
    if (!IN_FLIGHT.includes(e.status)) clearInterval(timer);
    setCrumbs(['Evaluations', '#/evaluations'], [e.repository]);
    const sorted = [...e.categories].sort((a, b) => a.score - b.score);
    const ringColor = e.overallScore == null ? '' : { hi: '#10b981', mid: '#f59e0b', lo: '#ef4444' }[band(e.overallScore)];
    render(view, `
      <div class="page-header"><div>
        <h1>${esc(e.repository)}</h1>
        ${e.description ? `<p class="lead">${esc(e.description)}</p>` : ''}
        <div class="meta">${pill(e.status)}
          <span>${icon('clock')}Submitted ${esc(dateTime(e.createdAt))}</span>
          <a href="${esc(e.repositoryUrl)}" target="_blank" rel="noopener">${icon('github')}Open on GitHub</a></div>
      </div>${e.grade ? grade(e.grade, 'lg') : ''}</div>

      ${e.status === 'FAILED' ? `<div class="alert alert-error" style="margin-bottom:20px">${icon('alert')}
        <div><b>Evaluation failed while ${{ SUBMISSION: 'submitting', FETCH: 'reading the repository from GitHub', ANALYSIS: 'analysing the repository' }[e.failedStage] || 'processing'}.</b>
        ${esc(e.failureReason)}</div></div>` : ''}

      <section class="card"><div class="card-header"><h2>Progress</h2>
        ${IN_FLIGHT.includes(e.status) ? '<span class="muted">Refreshing automatically…</span>' : `<span class="muted">Took ${seconds(e.durationMillis)}</span>`}</div>
        ${pipeline(e)}</section>

      ${e.status === 'COMPLETED' ? `
      <section class="card hero" style="margin-top:20px">
        <div class="score-ring" style="--p:${e.overallScore};--ring:${ringColor}"><div><b>${e.overallScore.toFixed(1)}</b><small>of 100</small></div></div>
        <div class="facts">
          <div class="fact"><div class="k">Language</div><div class="v">${esc(e.primaryLanguage || '–')}</div></div>
          <div class="fact"><div class="k">Rule suite</div><div class="v">${esc(e.suite || '–')}</div></div>
          <div class="fact"><div class="k">Stars</div><div class="v">${e.stars == null ? '–' : e.stars.toLocaleString()}</div></div>
          <div class="fact"><div class="k">Strongest area</div><div class="v">${esc(sorted.at(-1)?.category || '–')}</div></div>
          <div class="fact"><div class="k">GitHub fetch</div><div class="v">${seconds(e.fetchMillis)}${e.fromCache ? ' <span class="muted">(cached)</span>' : ''}</div></div>
          <div class="fact"><div class="k">Total time</div><div class="v">${seconds(e.durationMillis)}</div></div>
          <div class="fact"><div class="k">Completed</div><div class="v">${esc(dateTime(e.completedAt))}</div></div>
          <div class="fact"><div class="k">Weakest area</div><div class="v">${esc(sorted[0]?.category || '–')}</div></div>
        </div>
      </section>
      <div style="display:flex;justify-content:space-between;align-items:baseline;margin:26px 0 12px">
        <h2>Category breakdown</h2><span class="muted" style="font-size:13px">${icon('check')} passed check &nbsp; ${icon('lightbulb')} recommendation</span></div>
      <div class="grid grid-cats">${e.categories.map(category).join('')}</div>` : ''}

      ${e.notes.length ? `<section class="card" style="margin-top:20px"><div class="card-header"><h2>Notes</h2></div>
        <ul class="list">${e.notes.map(n => `<li>${esc(n)}</li>`).join('')}</ul></section>` : ''}`);
  };
  load();
  poll(load, 2000);
}

// ---------- leaderboard ----------
function leaderboard() {
  CodeEval.setActive('leaderboard');
  setCrumbs(['Leaderboard']);
  view.innerHTML = `
    <div class="page-header"><div><h1>Leaderboard</h1>
      <p class="lead">The top repositories by overall score. Each repository appears once, with its best result.</p></div></div>
    <section class="card" id="board"><table class="loading"><tbody>${'<tr><td><div class="skeleton"></div></td></tr>'.repeat(5)}</tbody></table></section>`;
  const load = async () => {
    try {
      const rows = (await api(`${API}/leaderboard?size=50`)).body;
      render(document.getElementById('board'), !rows.length
        ? empty('trophy', 'Nothing ranked yet', 'Completed evaluations are ranked here.', '<a class="btn" href="#/">New evaluation</a>')
        : `<div class="table-wrap"><table>
          <thead><tr><th style="width:56px">#</th><th>Repository</th><th>Rule suite</th><th>Score</th><th>Grade</th><th class="num">Stars</th><th>Evaluated</th></tr></thead>
          <tbody>${rows.map((e, i) => `<tr class="clickable" data-href="#/evaluations/${esc(e.id)}">
            <td><span class="rank rank-${i + 1}">${i + 1}</span></td><td>${repoCell(e)}</td>
            <td><span class="tag">${esc(e.suite || '–')}</span></td><td>${scorebar(e.overallScore)}</td><td>${grade(e.grade)}</td>
            <td class="num">${e.stars == null ? '–' : e.stars.toLocaleString()}</td>
            <td class="muted nowrap">${ago(e.completedAt)}</td></tr>`).join('')}</tbody></table></div>`);
    } catch (e) { failure(e); clearInterval(timer); }
  };
  load();
  poll(load, 5000);
}

// ---------- boot ----------
view.addEventListener('click', e => {
  const row = e.target.closest('[data-href]');
  if (row && !e.target.closest('a,button')) location.hash = row.dataset.href;
});
CodeEval.sprite();
CodeEval.sidebar('evaluations');
CodeEval.router([
  [/^\/$/, overview],
  [/^\/evaluations$/, evaluations],
  [/^\/evaluations\/([\w-]+)$/, detail],
  [/^\/leaderboard$/, leaderboard],
]);
