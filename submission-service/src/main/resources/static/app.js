// CodeEval UI: talks only to the submission-service REST API (same origin).
const api = '/api/evaluations';
let selectedId = null;

const esc = value => String(value ?? '').replace(/[&<>"']/g,
  c => ({'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'}[c]));
const ago = iso => {
  if (!iso) return '';
  const s = Math.round((Date.now() - new Date(iso)) / 1000);
  return s < 60 ? `${s}s ago` : s < 3600 ? `${Math.round(s / 60)} min ago` : new Date(iso).toLocaleString();
};
const score = v => v == null ? '' : v.toFixed(1);

async function getJson(url) {
  const response = await fetch(url);
  if (!response.ok) throw new Error(`${response.status} ${url}`);
  return response.json();
}

function showMessage(text, kind) {
  const el = document.getElementById('message');
  el.textContent = text;
  el.className = kind;
}

document.getElementById('submit-form').addEventListener('submit', async event => {
  event.preventDefault();
  const input = document.getElementById('repo-url');
  const response = await fetch(api, {
    method: 'POST', headers: {'Content-Type': 'application/json'},
    body: JSON.stringify({repositoryUrl: input.value})
  });
  const body = await response.json();
  if (response.status === 202) {
    showMessage(`Queued ${body.repository}. Watch its status change as the services process it.`, 'info');
    input.value = '';
  } else if (response.status === 200) {
    showMessage(`${body.repository} is already being evaluated; showing that evaluation.`, 'info');
  } else {
    showMessage((body.errors || [body.detail || 'Request failed']).join(' '), 'error');
    return;
  }
  selectedId = body.id;
  refresh();
});

document.querySelectorAll('[data-repo]').forEach(button =>
  button.addEventListener('click', () => { document.getElementById('repo-url').value = button.dataset.repo; }));

function renderStats(stats) {
  const s = stats.byStatus;
  const inFlight = s.PENDING + s.QUEUED + s.ANALYZING;
  document.getElementById('stats').innerHTML = [
    [s.COMPLETED, 'completed'], [inFlight, 'in progress'], [s.FAILED, 'failed'],
    [stats.averageScore ?? '–', 'average score']
  ].map(([value, label]) => `<div class="stat"><b>${esc(value)}</b><span>${label}</span></div>`).join('');
}

function renderList(rows) {
  const body = document.getElementById('evaluations');
  if (!rows.length) return;
  body.innerHTML = rows.map(r => `
    <tr data-id="${esc(r.id)}" class="${r.id === selectedId ? 'selected' : ''}">
      <td>${esc(r.repository)}</td>
      <td><span class="badge ${esc(r.status)}">${esc(r.status)}</span></td>
      <td>${score(r.overallScore)}</td>
      <td class="grade ${esc(r.grade)}">${esc(r.grade)}</td>
      <td class="muted">${ago(r.createdAt)}</td>
    </tr>`).join('');
  body.querySelectorAll('tr').forEach(tr => tr.addEventListener('click', () => { selectedId = tr.dataset.id; refresh(); }));
}

function renderLeaderboard(rows) {
  if (!rows.length) return;
  const list = document.getElementById('leaderboard');
  list.innerHTML = rows.map(r => `<li data-id="${esc(r.id)}">${esc(r.repository)}
      <span class="score"><span class="grade ${esc(r.grade)}">${esc(r.grade)}</span> ${score(r.overallScore)}</span></li>`).join('');
  list.querySelectorAll('li').forEach(li => li.addEventListener('click', () => { selectedId = li.dataset.id; refresh(); }));
}

function timeline(status) {
  const steps = ['QUEUED', 'ANALYZING', 'COMPLETED'];
  const labels = {QUEUED: 'Queued (requested)', ANALYZING: 'Fetched from GitHub', COMPLETED: 'Analyzed'};
  if (status === 'FAILED') return '<div class="timeline"><span class="done">Queued</span><span class="failed">Failed</span></div>';
  const at = steps.indexOf(status);
  return `<div class="timeline">${steps.map((s, i) =>
    `<span class="${i < at || status === 'COMPLETED' ? 'done' : i === at ? 'now' : ''}">${labels[s]}</span>`).join('')}</div>`;
}

function renderDetail(e) {
  const panel = document.getElementById('detail');
  panel.hidden = false;
  const meta = [
    e.primaryLanguage && `Language: ${esc(e.primaryLanguage)}`,
    e.suite && `Rule suite: ${esc(e.suite)}`,
    e.stars != null && `★ ${esc(e.stars)}`,
    e.fetchMillis != null && `GitHub fetch: ${esc(e.fetchMillis)} ms${e.fromCache ? ' (cache)' : ''}`,
    e.durationMillis != null && `Total: ${(e.durationMillis / 1000).toFixed(1)} s`
  ].filter(Boolean).map(m => `<span>${m}</span>`).join('');

  const categories = e.categories.map(c => `
    <div class="category">
      <h3><span>${esc(c.category)} <small class="muted">(${Math.round(c.weight * 100)}%)</small></span><span>${c.score}</span></h3>
      <div class="bar"><div style="width:${c.score}%"></div></div>
      <ul>${c.findings.map(f => `<li class="found">${esc(f)}</li>`).join('')}
          ${c.recommendations.map(r => `<li class="todo">${esc(r)}</li>`).join('')}</ul>
    </div>`).join('');

  panel.innerHTML = `
    <header>
      <div>
        <h2><a href="${esc(e.repositoryUrl)}" target="_blank" rel="noopener">${esc(e.repository)}</a></h2>
        <div class="muted">${esc(e.description)}</div>
      </div>
      ${e.grade ? `<div class="big-grade grade ${esc(e.grade)}">${esc(e.grade)}</div>` : ''}
    </header>
    <div class="meta">${meta}${e.overallScore != null ? `<span><b>Score ${score(e.overallScore)} / 100</b></span>` : ''}</div>
    ${timeline(e.status)}
    ${e.status === 'FAILED' ? `<div class="failure"><b>Failed during ${esc(e.failedStage)}:</b> ${esc(e.failureReason)}</div>` : ''}
    ${categories ? `<div class="categories">${categories}</div>` : ''}
    ${e.notes.length ? `<div class="notes"><b>Notes:</b> ${e.notes.map(esc).join(' · ')}</div>` : ''}`;
}

async function refresh() {
  try {
    const [rows, board, stats] = await Promise.all([getJson(api), getJson(`${api}/leaderboard`), getJson(`${api}/stats`)]);
    renderList(rows);
    renderLeaderboard(board);
    renderStats(stats);
    if (selectedId) renderDetail(await getJson(`${api}/${selectedId}`));
  } catch (error) {
    showMessage(`Cannot reach the submission service (${error.message}).`, 'error');
  }
}

refresh();
setInterval(refresh, 2000);
