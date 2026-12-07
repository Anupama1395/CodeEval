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
function bindSubmit(stay = false) {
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
      if (stay) input.value = ''; else location.hash = `#/evaluations/${body.id}`;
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
    </div>
    <section class="card" style="margin-top:20px">
      <div class="card-header"><div><h2><span class="live-dot"></span>Live pipeline</h2><p>Kafka messages between the services as they happen</p></div>
        <a class="btn btn-secondary btn-sm" href="#/pipeline">Open pipeline view</a></div>
      <ul class="feed" id="feed"></ul>
    </section>`;
  bindSubmit();
  const load = async () => {
    try {
      const [{ body: rows }, { body: stats }, { body: activity }] =
        await Promise.all([api(API), api(`${API}/stats`), api(`${API}/activity?limit=6`)]);
      renderStats(stats);
      renderRecent(rows.slice(0, 6));
      renderDistribution(rows);
      render(document.getElementById('feed'), activity.events.length ? activity.events.map(e => feedItem(e)).join('')
        : `<li class="feed-empty">${empty('activity', 'No messages yet', 'Evaluate a repository and watch its events flow through Kafka.')}</li>`);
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
          <a href="${esc(e.repositoryUrl)}" target="_blank" rel="noopener">${icon('github')}Open on GitHub</a>
          ${e.status === 'COMPLETED' ? `<a href="#/compare?ids=${esc(e.id)}">${icon('columns')}Compare with…</a>` : ''}</div>
      </div>${e.grade ? grade(e.grade, 'lg') : ''}</div>

      ${e.status === 'FAILED' ? `<div class="alert alert-error" style="margin-bottom:20px">${icon('alert')}
        <div><b>Evaluation failed while ${{ SUBMISSION: 'submitting', FETCH: 'reading the repository from GitHub', ANALYSIS: 'analysing the repository' }[e.failedStage] || 'processing'}.</b>
        ${esc(e.failureReason)}</div></div>` : ''}

      <section class="card"><div class="card-header"><h2>Progress</h2>
        ${IN_FLIGHT.includes(e.status) ? '<span class="muted">Refreshing automatically…</span>' : `<span class="muted">Took ${seconds(e.durationMillis)}</span>`}</div>
        ${pipeline(e)}
        <div id="trace"></div></section>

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
  const loadTrace = async () => {
    try {
      const rows = (await api(`${API}/${encodeURIComponent(id)}/trace`)).body;
      render(document.getElementById('trace'), rows.length ? traceList(rows) : '');
    } catch (_) { /* the report itself shows any error */ }
  };
  const both = async () => { await load(); await loadTrace(); };
  both();
  poll(both, 2000);
}

// ---------- leaderboard ----------
function leaderboard() {
  CodeEval.setActive('leaderboard');
  setCrumbs(['Leaderboard']);
  view.innerHTML = `
    <div class="page-header"><div><h1>Leaderboard</h1>
      <p class="lead">The top repositories by overall score. Each repository appears once, with its best result.</p></div>
      <a class="btn btn-secondary" href="#/compare">${icon('columns')}Compare</a></div>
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

// ---------- insights ----------
// Charts are plain SVG/HTML: a segmented bar for grades, meter lists for categories and
// languages, and a single-series line with a hover tooltip for the score trend.
const GRADE_NAMES = { A: 'A (85+)', B: 'B (70–84)', C: 'C (55–69)', D: 'D (40–54)', F: 'F (below 40)' };
function meter(label, value, sub = '', right = '') {
  return `<div class="meter"><div class="meter-head"><span class="meter-name">${label}</span>
      <span class="meter-val">${right || value.toFixed(1)}</span></div>
    <div class="scorebar"><div class="track"><div class="fill ${band(value)}" style="width:${value}%"></div></div></div>
    ${sub ? `<div class="meter-sub">${sub}</div>` : ''}</div>`;
}
function gradeBar(grades, total) {
  const parts = Object.entries(grades).filter(([, n]) => n > 0);
  return `<div class="segbar" role="img" aria-label="${parts.map(([g, n]) => `${n} graded ${g}`).join(', ')}">
      ${parts.map(([g, n]) => `<span class="fill-${g}" style="flex:${n}" title="${n} × grade ${g}"></span>`).join('')}</div>
    <div class="seg-legend">${Object.entries(grades).map(([g, n]) => `<div class="seg-item ${n ? '' : 'zero'}">
      ${grade(g)}<span class="seg-n">${n}</span><span class="muted">${Math.round(n / total * 100)}%</span></div>`).join('')}</div>
    <p class="help" style="margin-top:14px">${Object.values(GRADE_NAMES).join(' · ')}</p>`;
}
function trendChart(points) {
  if (points.length < 2) return '<p class="muted" style="margin:0">The trend appears after two completed evaluations.</p>';
  const W = 640, H = 230, L = 34, R = 46, T = 12, B = 26;
  const x = i => L + (points.length === 1 ? 0 : i * (W - L - R) / (points.length - 1));
  const y = v => T + (100 - v) * (H - T - B) / 100;
  const lines = [[85, 'A'], [70, 'B'], [55, 'C'], [40, 'D']].map(([v, g]) => `
    <line x1="${L}" x2="${W - R}" y1="${y(v)}" y2="${y(v)}" class="ref"/>
    <text x="${W - R + 14}" y="${y(v) + 4}" class="ref-label">${g} ${v}</text>`).join('');
  const ticks = [0, 50, 100].map(v => `<text x="${L - 8}" y="${y(v) + 4}" class="tick" text-anchor="end">${v}</text>`).join('');
  const path = points.map((p, i) => `${i ? 'L' : 'M'}${x(i).toFixed(1)},${y(p.score).toFixed(1)}`).join(' ');
  const dots = points.map((p, i) => `<circle cx="${x(i)}" cy="${y(p.score)}" r="4.5" class="pt pt-${band(p.score)}"/>`).join('');
  const hits = points.map((p, i) => `<rect class="hit" data-i="${i}" x="${x(i) - (W - L - R) / points.length / 2}" y="${T}"
      width="${Math.max(8, (W - L - R) / points.length)}" height="${H - T - B}"/>`).join('');
  const first = new Date(points[0].completedAt), last = new Date(points.at(-1).completedAt);
  return `<div class="trend" id="trend">
    <svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Overall score of the last ${points.length} evaluations">
      <line x1="${L}" x2="${W - R}" y1="${y(0)}" y2="${y(0)}" class="axis"/>${lines}${ticks}
      <line class="cross" id="trend-cross" y1="${T}" y2="${H - B}" x1="0" x2="0" style="display:none"/>
      <path d="${path}" class="line"/>${dots}${hits}
      <text x="${L}" y="${H - 6}" class="tick">${esc(dateTime(first.toISOString()))}</text>
      <text x="${W - R}" y="${H - 6}" class="tick" text-anchor="end">${esc(dateTime(last.toISOString()))}</text>
    </svg><div class="tip" id="trend-tip" hidden></div></div>`;
}
function bindTrend(points) {
  const box = document.getElementById('trend');
  if (!box) return;
  const tip = document.getElementById('trend-tip'), cross = document.getElementById('trend-cross');
  box.querySelectorAll('.hit').forEach(r => {
    r.addEventListener('mouseenter', () => {
      const p = points[+r.dataset.i];
      const cx = +r.getAttribute('x') + +r.getAttribute('width') / 2;
      cross.setAttribute('x1', cx); cross.setAttribute('x2', cx); cross.style.display = '';
      tip.innerHTML = `<b>${esc(p.repository)}</b><span>${p.score.toFixed(1)} · ${esc(dateTime(p.completedAt))}</span>`;
      tip.hidden = false;
      const pct = cx / 640;  // viewBox width
      tip.style.left = `${pct * 100}%`;
      tip.style.transform = `translateX(${pct > .7 ? '-100%' : pct < .3 ? '0' : '-50%'})`;
    });
    r.addEventListener('click', () => { location.hash = `#/evaluations/${points[+r.dataset.i].evaluationId}`; });
  });
  box.addEventListener('mouseleave', () => { tip.hidden = true; cross.style.display = 'none'; });
}
function insights() {
  clearInterval(timer);
  CodeEval.setActive('insights');
  setCrumbs(['Insights']);
  view.innerHTML = `
    <div class="page-header"><div><h1>Insights</h1>
      <p class="lead">Patterns across every repository CodeEval has scored. Each repository counts once, by its latest evaluation.</p></div>
      <a class="btn btn-secondary" href="#/compare">${icon('columns')}Compare repositories</a></div>
    <div id="insights"><div class="card card-body"><div class="skeleton" style="width:40%;margin-bottom:12px"></div><div class="skeleton"></div></div></div>`;
  (async () => {
    let d;
    try { d = (await api(`${API}/insights`)).body; } catch (e) { failure(e); return; }
    const el = document.getElementById('insights');
    if (!d.repositories) {
      el.innerHTML = `<div class="card">${empty('activity', 'No insights yet', 'Insights appear once evaluations complete.', '<a class="btn" href="#/">New evaluation</a>')}</div>`;
      return;
    }
    const none = { category: '–', average: 0 };
    const top = d.categories[0] || none, low = d.categories.at(-1) || none;
    el.innerHTML = `
      <div class="stats">
        <div class="stat"><div class="stat-icon">${icon('github')}</div><div><div class="value">${d.repositories}</div><div class="label">Repositories</div></div></div>
        <div class="stat"><div class="stat-icon pass">${icon('gauge')}</div><div><div class="value">${d.averageScore.toFixed(1)}</div><div class="label">Average score (median ${d.medianScore.toFixed(1)})</div></div></div>
        <div class="stat"><div class="stat-icon pass">${icon('star')}</div><div><div class="value small">${esc(top.category)}</div><div class="label">Strongest area · ${top.average.toFixed(1)}</div></div></div>
        <div class="stat"><div class="stat-icon warn">${icon('lightbulb')}</div><div><div class="value small">${esc(low.category)}</div><div class="label">Needs most work · ${low.average.toFixed(1)}</div></div></div>
      </div>
      <div class="grid grid-3-1" style="margin-top:20px">
        <section class="card"><div class="card-header"><div><h2>Score trend</h2><p>Last ${d.trend.length} evaluations, oldest first. Hover a point for details; click to open it.</p></div></div>
          <div class="card-body">${trendChart(d.trend)}</div></section>
        <section class="card"><div class="card-header"><div><h2>Grades</h2><p>${d.repositories} repositories</p></div></div>
          <div class="card-body">${gradeBar(d.grades, d.repositories)}</div></section>
      </div>
      <div class="grid grid-3-1" style="margin-top:20px">
        <section class="card"><div class="card-header"><div><h2>Category health</h2><p>Average score per category, with the best and weakest repository.</p></div></div>
          <div class="card-body meters">${d.categories.map(c => meter(esc(c.category), c.average,
            `${icon('star')}<span>Best: <b>${esc(c.bestRepository)}</b> ${c.bestScore}</span>
             ${icon('alert')}<span>Weakest: <b>${esc(c.weakestRepository)}</b> ${c.weakestScore}</span>`)).join('')}</div></section>
        <section class="card"><div class="card-header"><div><h2>Languages</h2><p>Average score by primary language</p></div></div>
          <div class="card-body meters">${d.languages.map(l => meter(esc(l.language), l.averageScore,
            `${l.repositories} ${l.repositories === 1 ? 'repository' : 'repositories'}`)).join('')}</div></section>
      </div>
      <section class="card" style="margin-top:20px"><div class="card-header"><div><h2>Most common advice</h2>
        <p>Recommendations given to the most repositories: fixing these lifts the whole portfolio.</p></div></div>
        ${d.recommendations.length ? `<ul class="advice">${d.recommendations.map(r => `<li>
          <span class="advice-icon">${icon('lightbulb')}</span>
          <span class="advice-text">${esc(r.text)}</span><span class="tag">${esc(r.category)}</span>
          <span class="advice-count"><b>${r.repositories}</b> of ${d.repositories}</span>
          <div class="advice-bar"><div style="width:${r.repositories / d.repositories * 100}%"></div></div></li>`).join('')}</ul>`
        : empty('checkCircle', 'Nothing to recommend', 'Every repository passed every check.')}</section>`;
    bindTrend(d.trend);
  })();
}

// ---------- compare ----------
// Up to four repositories side by side. Series colours are fixed by selection order
// (validated for colour-blind separation); the table below repeats every number.
const SERIES = ['#257de0', '#f47230', '#00b894', '#f2a600'];
const MAX_COMPARE = 4;
function compare(_, params) {
  clearInterval(timer);
  CodeEval.setActive('compare');
  setCrumbs(['Compare']);
  const ids = (params.get('ids') || '').split(',').filter(Boolean).slice(0, MAX_COMPARE);
  view.innerHTML = `
    <div class="page-header"><div><h1>Compare repositories</h1>
      <p class="lead">Pick two to four repositories to see where each one is stronger, category by category.</p></div></div>
    <section class="card"><div class="card-header"><div><h2>Repositories</h2><p>From the leaderboard, best result per repository</p></div>
      <span class="muted" id="pick-count">${ids.length} of ${MAX_COMPARE} selected</span></div>
      <div class="card-body"><div class="picker" id="picker"><div class="skeleton"></div></div></div></section>
    <div id="comparison" style="margin-top:20px"></div>`;
  const go = next => { location.hash = next.length ? `#/compare?ids=${next.join(',')}` : '#/compare'; };
  (async () => {
    let board, reports;
    try { board = (await api(`${API}/leaderboard?size=50`)).body; } catch (e) { failure(e); return; }
    try { reports = await Promise.all(ids.map(id => api(`${API}/${encodeURIComponent(id)}`).then(r => r.body))); }
    catch (e) { toast(`Cannot load a repository: ${e.message}`, 'error'); go([]); return; }
    const unfinished = reports.filter(r => r.status !== 'COMPLETED');
    if (unfinished.length) {
      toast(`${unfinished[0].repository} has no finished report yet, so it was left out`, 'error');
      go(ids.filter(id => !unfinished.some(r => r.id === id)));
      return;
    }
    // an evaluation opened from a report may not be the repository's best: list it too, so it can be removed
    board = [...reports.filter(r => !board.some(b => b.id === r.id)), ...board];
    const picker = document.getElementById('picker');
    if (board.length < 2) {
      picker.innerHTML = empty('columns', 'Two completed evaluations are needed', 'Evaluate another repository to compare them.', '<a class="btn" href="#/">New evaluation</a>');
      return;
    }
    picker.innerHTML = board.map(e => {
      const at = ids.indexOf(e.id);
      return `<button type="button" class="pick ${at >= 0 ? 'on' : ''}" data-id="${esc(e.id)}"
          ${at < 0 && ids.length >= MAX_COMPARE ? 'disabled' : ''} aria-pressed="${at >= 0}">
        <span class="swatch" style="${at >= 0 ? `background:${SERIES[at]}` : ''}"></span>
        <span class="pick-name">${esc(e.repository)}</span>${grade(e.grade)}</button>`;
    }).join('');
    picker.addEventListener('click', ev => {
      const b = ev.target.closest('.pick');
      if (!b || b.disabled) return;
      const id = b.dataset.id;
      go(ids.includes(id) ? ids.filter(x => x !== id) : [...ids, id]);
    });
    if (ids.length === 0 && board.length >= 2) {
      document.getElementById('comparison').innerHTML = `<div class="card">${empty('columns', 'Choose repositories',
        'Select at least two above.', `<a class="btn" href="#/compare?ids=${esc(board[0].id)},${esc(board[1].id)}">Compare the top two</a>`)}</div>`;
      return;
    }
    if (ids.length < 2) {
      document.getElementById('comparison').innerHTML = `<div class="card">${empty('columns', 'Pick one more', 'A comparison needs at least two repositories.')}</div>`;
      return;
    }
    renderComparison(reports);
  })();
}
function renderComparison(reports) {
  const cats = [...new Set(reports.flatMap(r => r.categories.map(c => c.category)))];
  const scoreOf = (r, cat) => r.categories.find(c => c.category === cat)?.score;
  const winnerOf = values => {
    const best = Math.max(...values.filter(v => v != null));
    return values.filter(v => v === best).length === 1 ? values.indexOf(best) : -1;
  };
  const overallWinner = winnerOf(reports.map(r => r.overallScore));
  const wins = reports.map((_, i) => cats.filter(cat => winnerOf(reports.map(r => scoreOf(r, cat))) === i).length);
  const legend = `<div class="legend">${reports.map((r, i) => `<span><i style="background:${SERIES[i]}"></i>${esc(r.repository)}</span>`).join('')}</div>`;

  document.getElementById('comparison').innerHTML = `
    <div class="cmp-cards" style="--n:${reports.length}">${reports.map((r, i) => `
      <a class="card cmp-card ${i === overallWinner ? 'winner' : ''}" href="#/evaluations/${esc(r.id)}" style="--series:${SERIES[i]}">
        ${i === overallWinner ? `<span class="crown">${icon('trophy')}Highest score</span>` : ''}
        <div class="cmp-name">${esc(r.repository)}</div>
        <div class="cmp-score"><b>${r.overallScore.toFixed(1)}</b>${grade(r.grade)}</div>
        <div class="cmp-meta">${esc(r.primaryLanguage || '–')} · ${r.stars == null ? '–' : r.stars.toLocaleString()} stars</div>
        <div class="cmp-wins">Leads in <b>${wins[i]}</b> of ${cats.length} categories</div></a>`).join('')}</div>

    <section class="card" style="margin-top:20px"><div class="card-header"><div><h2>Category by category</h2>
      <p>Each dot is one repository's score; hover for the value.</p></div>${legend}</div>
      <div class="card-body dotplot">
        <div class="dot-axis"><span></span><div class="dot-scale"><span style="left:0">0</span><span style="left:40%">40</span><span style="left:55%">55</span><span style="left:70%">70</span><span style="left:85%">85</span><span style="left:100%">100</span></div></div>
        ${cats.map(cat => `<div class="dot-row"><span class="dot-cat">${esc(cat)}</span><div class="dot-track">
          ${[40, 55, 70, 85].map(v => `<i class="grid-line" style="left:${v}%"></i>`).join('')}
          ${reports.map((r, i) => {
            const v = scoreOf(r, cat);
            if (v == null) return '';
            // repositories with the same score are spread vertically so no dot hides another
            const same = reports.map(o => scoreOf(o, cat)).map((s, j) => [s, j]).filter(([s]) => s === v).map(([, j]) => j);
            const dy = (same.indexOf(i) - (same.length - 1) / 2) * 9;
            return `<span class="dot-mark" style="left:${v}%;top:calc(50% + ${dy}px);background:${SERIES[i]};z-index:${10 - i}" title="${esc(r.repository)}: ${v}"></span>`; }).join('')}
        </div></div>`).join('')}
      </div></section>

    <section class="card" style="margin-top:20px"><div class="card-header"><h2>Scores</h2>
      <span class="muted">${icon('trophy')} marks the single best score in a row</span></div>
      <div class="table-wrap"><table class="cmp-table">
        <thead><tr><th>Category</th>${reports.map((r, i) => `<th><span class="swatch" style="background:${SERIES[i]}"></span>${esc(r.repository)}</th>`).join('')}</tr></thead>
        <tbody>${cats.map(cat => {
          const vals = reports.map(r => scoreOf(r, cat)); const w = winnerOf(vals);
          return `<tr><td><span class="primary">${esc(cat)}</span></td>${vals.map((v, i) => `<td class="${i === w ? 'best' : ''}">
            ${v == null ? '–' : scorebar(v)}${i === w ? icon('trophy') : ''}</td>`).join('')}</tr>`; }).join('')}
          <tr class="total"><td><span class="primary">Overall</span></td>${reports.map((r, i) => `<td class="${i === overallWinner ? 'best' : ''}">
            ${scorebar(r.overallScore)}${i === overallWinner ? icon('trophy') : ''}</td>`).join('')}</tr></tbody></table></div></section>

    <h2 style="margin:26px 0 12px">Where each one can improve</h2>
    <div class="grid grid-cats">${reports.map((r, i) => {
      const advice = [...r.categories].sort((a, b) => a.score - b.score).flatMap(c => c.recommendations.map(t => [c.category, t])).slice(0, 4);
      return `<section class="card cmp-advice" style="--series:${SERIES[i]}"><div class="card-header"><h3>${esc(r.repository)}</h3></div>
        ${advice.length ? `<ul class="checks" style="padding:4px 18px 16px">${advice.map(([c, t]) => `<li class="todo">${icon('lightbulb')}<span>${esc(t)} <span class="muted">· ${esc(c)}</span></span></li>`).join('')}</ul>`
        : `<p class="muted" style="padding:0 18px 8px">No recommendations: every check passed.</p>`}</section>`; }).join('')}</div>`;
}

// ---------- pipeline (live Kafka activity) ----------
// The submission service records every message it publishes or processes; this page polls for
// new ones (afterId), prepends them, and pulses the topic in the flow diagram that just carried one.
const EVENT_LABEL = { REQUESTED: 'Requested', FETCHED: 'Fetched', COMPLETED: 'Completed', FAILED: 'Failed' };
const short = svc => svc.replace('-service', '');
function feedItem(e, fresh = false) {
  return `<li class="feed-item evt-${esc(e.type)} ${fresh ? 'fresh' : ''}">
    <span class="feed-dot"></span>
    <div class="feed-main">
      <div class="feed-title"><span class="evt">${EVENT_LABEL[e.type] || esc(e.type)}</span>
        ${e.repository ? `<a href="#/evaluations/${esc(e.evaluationId)}">${esc(e.repository)}</a>` : `<span class="muted">${esc(e.evaluationId)}</span>`}</div>
      <div class="feed-route">${esc(short(e.from))} ${icon('send', 'icon arrow-icon')} ${e.to.map(t => esc(short(t))).join(', ')}
        <code>${esc(e.topic)}</code></div>
      ${e.detail ? `<div class="feed-detail">${esc(e.detail)}</div>` : ''}
    </div>
    <div class="feed-meta"><span title="${esc(dateTime(e.recordedAt))}">${ago(e.recordedAt)}</span>
      ${e.transitMillis != null ? `<span class="transit">${e.transitMillis.toLocaleString()} ms after sending</span>` : '<span class="transit">published</span>'}</div>
  </li>`;
}
function traceList(rows) {
  const t0 = new Date(rows[0].recordedAt);
  return `<div class="trace"><div class="trace-head"><h3>Message trace</h3>
      <span class="muted">The Kafka messages behind this evaluation, in order</span></div>
    <ol>${rows.map(e => `<li class="evt-${esc(e.type)}"><span class="feed-dot"></span>
      <span class="t">+${((new Date(e.recordedAt) - t0) / 1000).toFixed(2)} s</span>
      <span class="evt">${EVENT_LABEL[e.type] || esc(e.type)}</span>
      <code>${esc(e.topic)}</code>
      <span class="muted">${esc(short(e.from))} → ${e.to.map(t => esc(short(t))).join(', ')}</span>
      ${e.detail ? `<span class="trace-detail">${esc(e.detail)}</span>` : ''}</li>`).join('')}</ol></div>`;
}
const FLOW = [
  { node: 'Submission', port: 8090, note: 'validates, stores status' },
  { edge: 'REQUESTED', topic: 'evaluation.requested' },
  { node: 'Repo fetcher', port: 8091, note: 'GitHub REST API + cache' },
  { edge: 'FETCHED', topic: 'repository.fetched' },
  { node: 'Analyzer', port: 8092, note: 'six categories, A–F grade' },
  { edge: 'COMPLETED', topic: 'evaluation.completed' },
  { node: 'Report + alerts', port: '8090 · 8093', note: 'status updated, webhooks sent' },
];
function flowDiagram(counts) {
  return `<div class="flow">${FLOW.map(f => f.node
    ? `<div class="flow-node"><b>${f.node}</b><span class="port">:${f.port}</span><span class="note">${f.note}</span></div>`
    : `<div class="flow-edge" data-type="${f.edge}"><code>${f.topic}</code><div class="wire"><i></i></div>
        <span class="count" id="count-${f.edge}">${counts[f.edge] ?? 0}</span></div>`).join('')}</div>
    <div class="flow-failed" data-type="FAILED">${icon('alert')}Any service that gives up publishes
      <code>evaluation.failed</code> → submission + notification <span class="count" id="count-FAILED">${counts.FAILED ?? 0}</span></div>`;
}
function pipelinePage() {
  clearInterval(timer);
  CodeEval.setActive('pipeline');
  setCrumbs(['Pipeline']);
  let filter = '';
  let rows = [];
  let lastId = null;
  view.innerHTML = `
    <div class="page-header"><div><h1><span class="live-dot"></span>Live pipeline</h1>
      <p class="lead">Every Kafka message between the four services, as it happens. Submit a repository below and watch it move through.</p></div></div>
    ${submitForm()}
    <section class="card" style="margin-top:20px"><div class="card-header"><div><h2>Message flow</h2>
      <p>Counts are messages per topic; a topic lights up when a message passes through it.</p></div></div>
      <div class="card-body" id="flow"></div></section>
    <section class="card" style="margin-top:20px"><div class="card-header"><h2>Messages</h2>
      <div class="chips" id="type-filter">${['', 'REQUESTED', 'FETCHED', 'COMPLETED', 'FAILED'].map(t =>
        `<button type="button" class="chip ${t === '' ? 'on' : ''}" data-type="${t}">${t ? EVENT_LABEL[t] : 'All'}</button>`).join('')}</div></div>
      <ul class="feed" id="feed-list"><li><div class="card-body"><div class="skeleton"></div></div></li></ul></section>`;
  bindSubmit(true);
  const draw = freshIds => {
    const shown = rows.filter(r => !filter || r.type === filter);
    document.getElementById('feed-list').innerHTML = shown.length ? shown.map(r => feedItem(r, freshIds.has(r.id))).join('')
      : `<li class="feed-empty">${empty('activity', filter ? 'No messages of this type yet' : 'No messages yet', 'Submit a repository above.')}</li>`;
  };
  document.getElementById('type-filter').addEventListener('click', ev => {
    const b = ev.target.closest('.chip');
    if (!b) return;
    filter = b.dataset.type;
    document.querySelectorAll('#type-filter .chip').forEach(c => c.classList.toggle('on', c === b));
    draw(new Set());
  });
  const load = async () => {
    let data;
    try { data = (await api(`${API}/activity?limit=100${lastId != null ? `&afterId=${lastId}` : ''}`)).body; }
    catch (e) { if (lastId == null) failure(e); return; }
    const first = lastId == null;
    if (first) document.getElementById('flow').innerHTML = flowDiagram(data.counts);
    Object.entries(data.counts).forEach(([t, n]) => { const el = document.getElementById(`count-${t}`); if (el) el.textContent = n; });
    if (!data.events.length && !first) return;
    rows = [...data.events, ...rows].slice(0, 100);
    if (rows.length) lastId = rows[0].id; else lastId = 0;
    const fresh = first ? new Set() : new Set(data.events.map(e => e.id));
    if (!first) new Set(data.events.map(e => e.type)).forEach(type => {
      document.querySelectorAll(`[data-type="${type}"]`).forEach(edge => {
        if (!edge.classList.contains('chip')) {
          edge.classList.remove('pulse'); void edge.offsetWidth; edge.classList.add('pulse');
        }
      });
    });
    draw(fresh);
  };
  load();
  poll(load, 1500);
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
  [/^\/insights$/, insights],
  [/^\/compare$/, compare],
  [/^\/pipeline$/, pipelinePage],
]);
