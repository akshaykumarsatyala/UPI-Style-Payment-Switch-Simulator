'use strict';

const $ = (id) => document.getElementById(id);

const ESC_MAP = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) => ESC_MAP[c]);
const inr = (v) => v == null ? '—' : '₹' + Number(v).toLocaleString('en-IN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
});
const inrShort = (v) => v == null ? '₹0' : '₹' + Math.round(Number(v)).toLocaleString('en-IN');
const fmtTime = (v) => v ? String(v).replace('T', ' ').slice(0, 19) : '—';
const fmtShortTime = (v) => v ? String(v).replace('T', ' ').slice(11, 19) : '—';

const BADGE_CLASS = {
  SETTLED: 'ok', POSTED: 'ok', PROCESSED: 'ok', CLEAN: 'ok', UP: 'ok', VERIFIED: 'ok', BANK_APPROVED: 'ok', RESOLVED: 'ok', CR: 'ok',
  FAILED: 'err', BANK_DECLINED: 'err', MISSING_IN_BANK: 'err', MISSING_IN_SWITCH: 'err', AMOUNT_MISMATCH: 'err', STATUS_MISMATCH: 'err', DOWN: 'err',
  RETRY_PENDING: 'warn', PENDING: 'warn', RETRY_SCHEDULED: 'warn', RETRY_DISPATCHED: 'warn', SCHEDULED: 'warn', COMPLETED_WITH_BREAKS: 'warn',
  INITIATED: 'info', DISPATCHED: 'info', DR: 'info',
  REVERSED: 'rev'
};

const badge = (label) => {
  const cls = BADGE_CLASS[String(label || '').toUpperCase()] || '';
  return `<span class="badge ${cls}">${esc(label || '—')}</span>`;
};

const dotCls = (status) => {
  const c = BADGE_CLASS[String(status || '').toUpperCase()] || '';
  return c === 'info' ? '' : c;
};

const VIEWS = [
  { id: 'overview', label: 'Overview', sub: 'Manifesto & live pipeline' },
  { id: 'payments', label: 'Payments', sub: 'Initiate transfers & inspect lifecycle' },
  { id: 'stream', label: 'Events', sub: 'Kafka-projected audit stream' },
  { id: 'reconciliation', label: 'Reconciliation', sub: 'Ledger vs bank clearing breaks' },
  { id: 'ledger', label: 'Ledger', sub: 'Balanced DR / CR entries' },
  { id: 'settlements', label: 'Settlements', sub: 'Per-bank settlement batches' },
  { id: 'directory', label: 'Directory', sub: 'Banks, masked accounts & VPAs' },
  { id: 'simulator', label: 'Simulator', sub: 'Host latency & fault injection' }
];

const state = {
  view: 'overview',
  statusFilter: '',
  bankFilter: '',
  txnQuery: '',
  selectedUtr: null,
  showReverseForm: false,
  dashboard: null,
  txns: [],
  events: [],
  ledger: [],
  recon: null,
  settlements: [],
  directory: null
};

let toastTimer = null;
function toast(msg, kind = 'ok') {
  const el = $('toast');
  el.textContent = msg;
  el.className = 'toast ' + kind;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.add('hidden'), 3400);
}

function showCallout(el, msg, kind = 'info') {
  el.textContent = msg;
  el.className = 'callout' + (kind === 'error' ? ' error' : kind === 'ok' ? ' ok' : '');
}

async function api(path, options = {}) {
  const res = await fetch(path, {
    headers: { 'Content-Type': 'application/json' },
    ...options
  });
  const text = await res.text();
  let data;
  try { data = text ? JSON.parse(text) : null; } catch { data = text; }
  if (!res.ok) {
    throw new Error((data && data.message) ? data.message : (typeof data === 'string' && data ? data : res.statusText));
  }
  return data;
}

function newClientTxnId() {
  const d = new Date();
  const stamp = d.toISOString().replace(/[-:T]/g, '').slice(0, 14);
  const rand = (crypto.getRandomValues(new Uint32Array(1))[0] % 9000) + 1000;
  return 'CLT-' + stamp + '-' + rand;
}

function csvSafeCell(v) {
  let s = String(v ?? '');
  if (/^[=+\-@\t\r]/.test(s)) s = "'" + s;
  return '"' + s.replace(/"/g, '""') + '"';
}

function downloadCsv(filename, headers, rows) {
  const lines = [headers.map(csvSafeCell).join(','), ...rows.map((r) => r.map(csvSafeCell).join(','))];
  const blob = new Blob([lines.join('\r\n')], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

function copyButton(value) {
  return `<button type="button" class="copy-btn" data-copy="${esc(value)}" title="Copy ${esc(value)}" aria-label="Copy ${esc(value)}">
    <svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><rect x="9" y="9" width="13" height="13" rx="2"></rect><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"></path></svg>
  </button>`;
}

function bindCopyButtons(root = document) {
  root.querySelectorAll('[data-copy]').forEach((btn) => {
    btn.addEventListener('click', (e) => {
      e.stopPropagation();
      const val = btn.dataset.copy;
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(val).then(() => toast('Copied ' + val, 'ok')).catch(() => toast('Copy unavailable', 'error'));
      }
    });
  });
}

/* Theme — defaults strictly to AKVORA crisp porcelain, royal navy & gold */
function applyTheme(t) {
  const mode = t === 'dark' ? 'dark' : 'light';
  document.documentElement.setAttribute('data-theme', mode);
  $('themeIconSun').classList.toggle('hidden', mode !== 'dark');
  $('themeIconMoon').classList.toggle('hidden', mode === 'dark');
  try { localStorage.setItem('akvora-theme', mode); } catch {}
}

function initTheme() {
  let saved = 'light';
  try { saved = localStorage.getItem('akvora-theme') || 'light'; } catch {}
  applyTheme(saved);
  $('themeToggle').addEventListener('click', () => {
    applyTheme(document.documentElement.getAttribute('data-theme') === 'dark' ? 'light' : 'dark');
  });
}

/* View Routing */
function setView(view) {
  if (!VIEWS.some((v) => v.id === view)) return;
  state.view = view;
  document.querySelectorAll('.nav-link').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.view === view);
  });
  document.querySelectorAll('.view').forEach((sec) => {
    sec.classList.toggle('active', sec.id === 'view-' + view);
  });
  window.scrollTo({ top: 0, behavior: 'smooth' });
  refreshCurrentView();
}

/* Command Palette */
function openCmd() {
  $('cmdBackdrop').classList.remove('hidden');
  $('cmdModal').classList.remove('hidden');
  $('cmdInput').value = '';
  renderCmdResults('');
  setTimeout(() => $('cmdInput').focus(), 20);
}

function closeCmd() {
  $('cmdBackdrop').classList.add('hidden');
  $('cmdModal').classList.add('hidden');
}

function renderCmdResults(q) {
  const query = q.trim().toLowerCase();
  const items = [];
  VIEWS.forEach((v) => {
    if (!query || v.label.toLowerCase().includes(query) || v.sub.toLowerCase().includes(query)) {
      items.push({ kind: 'view', id: v.id, title: v.label, meta: v.sub });
    }
  });
  state.txns.forEach((t) => {
    if (query && (String(t.utr).toLowerCase().includes(query) || String(t.payerVpa).toLowerCase().includes(query) || String(t.payeeVpa).toLowerCase().includes(query))) {
      items.push({ kind: 'txn', id: t.utr, title: `${t.utr} · ${inr(t.amount)}`, meta: `${t.payerVpa} → ${t.payeeVpa}` });
    }
  });
  const host = $('cmdResults');
  host.innerHTML = items.slice(0, 12).map((it) => `
    <button type="button" class="cmd-item" data-cmd-kind="${esc(it.kind)}" data-cmd-id="${esc(it.id)}">
      <span>${esc(it.title)}</span>
      <small>${esc(it.meta)}</small>
    </button>`).join('') || '<div class="empty-cell">No matching sections or transactions.</div>';

  host.querySelectorAll('.cmd-item').forEach((btn) => {
    btn.addEventListener('click', () => {
      closeCmd();
      if (btn.dataset.cmdKind === 'view') setView(btn.dataset.cmdId);
      else showDetail(btn.dataset.cmdId);
    });
  });
}

/* Overview Rendering */
function renderOverview(d) {
  const total = Math.max(1, Number(d.totalTransactions || 0));
  const settledPct = (d.settledCount / total) * 100;
  const revPct = (d.reversedCount / total) * 100;
  const failPct = (d.failedCount / total) * 100;
  const pendPct = ((d.retryPendingCount + d.initiatedCount) / total) * 100;

  $('navTxnCount').textContent = String(d.totalTransactions ?? 0);
  const brkBadge = $('navBreakCount');
  brkBadge.textContent = String(d.openReconciliationBreaks ?? 0);
  brkBadge.classList.toggle('hidden', !(d.openReconciliationBreaks > 0));

  $('heroInfra').textContent = `PostgreSQL 16 connected (${d.dbLatencyMs ?? '—'} ms) · Kafka KRaft · ${d.topics.length} topics`;
  const h = $('heroHeadline');
  h.textContent = '';
  const lead = document.createTextNode(`${inrShort(d.settledVolume)} settled across ${d.banks} banks, `);
  const em = document.createElement('em');
  em.textContent = 'verified line by line.';
  h.append(lead, em);
  $('heroSub').textContent = `${d.settledCount} of ${d.totalTransactions} live transactions cleared through Kafka into the double-entry PostgreSQL ledger (${d.ledgerEntries} entries). ${d.openReconciliationBreaks} open reconciliation break(s) flagged.`;

  $('verdictRate').textContent = `${d.successRate}%`;
  $('verdictSettled').textContent = String(d.settledCount);
  $('verdictFailed').textContent = String(d.failedCount);
  $('verdictReversed').textContent = String(d.reversedCount);
  $('segSettled').style.width = settledPct.toFixed(2) + '%';
  $('segReversed').style.width = revPct.toFixed(2) + '%';
  $('segFailed').style.width = failPct.toFixed(2) + '%';
  $('segPending').style.width = pendPct.toFixed(2) + '%';
  $('dbLatencyText').textContent = d.dbLatencyMs != null ? `${d.dbLatencyMs} ms` : '—';
  $('simLatencyText').textContent = `${d.simulator.latencyMs} ms`;

  // Pipeline live telemetry
  $('pipeTxns').textContent = `${d.totalTransactions} txns`;
  $('pipeTopics').textContent = `${d.topics.length} topics`;
  $('pipeBank').textContent = `${Math.round(d.simulator.failureRate * 100)}% fault · ${d.simulator.latencyMs}ms`;
  $('pipeLedger').textContent = `${d.ledgerEntries} entries`;

  // Minimal 4-card strip
  $('statGrid').innerHTML = `
    <div class="stat-card">
      <div class="stat-label">Settled Volume</div>
      <div class="stat-val ok">${esc(inr(d.settledVolume))}</div>
      <div class="stat-sub">${esc(d.settledCount)} completed transfers</div>
    </div>
    <div class="stat-card">
      <div class="stat-label">Active Directory</div>
      <div class="stat-val">${esc(d.activeVpas)}</div>
      <div class="stat-sub">VPAs across ${esc(d.accounts)} accounts</div>
    </div>
    <div class="stat-card">
      <div class="stat-label">In Flight / Retries</div>
      <div class="stat-val cobalt">${esc(d.retryPendingCount + d.initiatedCount)}</div>
      <div class="stat-sub">${esc(d.retryPendingCount)} retry queued · ${esc(d.initiatedCount)} initiated</div>
    </div>
    <div class="stat-card">
      <div class="stat-label">Open Recon Breaks</div>
      <div class="stat-val ${d.openReconciliationBreaks > 0 ? 'warn' : 'ok'}">${esc(d.openReconciliationBreaks)}</div>
      <div class="stat-sub">${d.openReconciliationBreaks > 0 ? 'Review clearing mismatches' : 'Books match bank statement'}</div>
    </div>`;

  // Interactive bank bars (click filters Payments view!)
  const rows = d.volumeByBank || [];
  const barHost = $('bankVolumeChart');
  if (!rows.length) {
    barHost.innerHTML = '<div class="muted">No settled transactions yet.</div>';
  } else {
    const maxVol = Math.max(...rows.map((r) => Number(r.volume || 0)), 1);
    barHost.innerHTML = rows.map((r, i) => `
      <button type="button" class="bank-bar-row" data-bank-jump="${esc(r.bankCode)}" title="Filter payments by ${esc(r.bankCode)}">
        <span class="bank-code">${esc(r.bankCode)}</span>
        <div class="bar-track"><div class="bar-fill" id="bbar-${i}"></div></div>
        <div class="bank-val">${esc(inr(r.volume))}<small>${esc(r.count)} txns</small></div>
      </button>`).join('');
    rows.forEach((r, i) => {
      $('bbar-' + i).style.width = Math.max(3, (Number(r.volume || 0) / maxVol) * 100).toFixed(1) + '%';
    });
    barHost.querySelectorAll('[data-bank-jump]').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.bankFilter = btn.dataset.bankJump;
        setView('payments');
      });
    });
  }

  renderStatusDonut(d);
  renderOverviewEvents(d.recentEvents || []);

  // Simulator topics & form sync
  $('topicList').innerHTML = d.topics.map((t) => `<li><span>${esc(t)}</span>${badge('UP')}</li>`).join('');
  if (![ $('failureRate'), $('latencyMs'), $('forcedUtr') ].includes(document.activeElement)) {
    $('failureRate').value = d.simulator.failureRate;
    $('frLabel').textContent = d.simulator.failureRate;
    $('latencyMs').value = d.simulator.latencyMs;
    $('forceFailure').checked = !!d.simulator.forceFailure;
    $('forcedUtr').value = d.simulator.forcedUtr || '';
  }
}

function renderStatusDonut(d) {
  const segments = [
    { label: 'Settled', value: Number(d.settledCount || 0), color: 'var(--ok)' },
    { label: 'Failed', value: Number(d.failedCount || 0), color: 'var(--err)' },
    { label: 'Reversed', value: Number(d.reversedCount || 0), color: 'var(--rev)' },
    { label: 'Retrying', value: Number(d.retryPendingCount || 0), color: 'var(--warn)' },
    { label: 'Initiated', value: Number(d.initiatedCount || 0), color: 'var(--cobalt)' }
  ];
  const total = Math.max(1, segments.reduce((s, x) => s + x.value, 0));
  const r = 54;
  const circ = 2 * Math.PI * r;
  const ns = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(ns, 'svg');
  svg.setAttribute('viewBox', '0 0 140 140');
  svg.setAttribute('width', '152');
  svg.setAttribute('height', '152');

  const track = document.createElementNS(ns, 'circle');
  track.setAttribute('cx', '70'); track.setAttribute('cy', '70'); track.setAttribute('r', String(r));
  track.setAttribute('fill', 'none'); track.setAttribute('stroke', 'var(--bg-subtle)'); track.setAttribute('stroke-width', '15');
  svg.appendChild(track);

  let offset = 0;
  segments.forEach((seg) => {
    if (seg.value <= 0) return;
    const len = (seg.value / total) * circ;
    const c = document.createElementNS(ns, 'circle');
    c.setAttribute('cx', '70'); c.setAttribute('cy', '70'); c.setAttribute('r', String(r));
    c.setAttribute('fill', 'none'); c.setAttribute('stroke', seg.color); c.setAttribute('stroke-width', '15');
    c.setAttribute('stroke-dasharray', `${len.toFixed(2)} ${circ.toFixed(2)}`);
    c.setAttribute('stroke-dashoffset', (-offset).toFixed(2));
    c.setAttribute('transform', 'rotate(-90 70 70)');
    svg.appendChild(c);
    offset += len;
  });

  const num = document.createElementNS(ns, 'text');
  num.setAttribute('x', '70'); num.setAttribute('y', '69'); num.setAttribute('text-anchor', 'middle');
  num.setAttribute('fill', 'var(--ink)'); num.setAttribute('font-size', '24'); num.setAttribute('font-weight', '600');
  num.setAttribute('font-family', 'var(--font-display)');
  num.textContent = String(d.totalTransactions ?? 0);
  svg.appendChild(num);

  const lbl = document.createElementNS(ns, 'text');
  lbl.setAttribute('x', '70'); lbl.setAttribute('y', '87'); lbl.setAttribute('text-anchor', 'middle');
  lbl.setAttribute('fill', 'var(--muted)'); lbl.setAttribute('font-size', '11');
  lbl.textContent = 'total txns';
  svg.appendChild(lbl);

  $('statusDonut').replaceChildren(svg);
  $('statusLegend').innerHTML = segments.map((s, i) => `
    <div class="legend-row">
      <div class="legend-left"><span class="legend-swatch" id="lsw-${i}"></span><span>${esc(s.label)}</span></div>
      <strong class="mono">${esc(s.value)}</strong>
    </div>`).join('');
  segments.forEach((s, i) => { $('lsw-' + i).style.background = s.color; });
}

function renderOverviewEvents(events) {
  const host = $('overviewEvents');
  if (!events.length) {
    host.innerHTML = '<div class="muted">No events projected yet.</div>';
    return;
  }
  host.innerHTML = events.slice(0, 7).map((e) => `
    <div class="tl-item">
      <span class="tl-dot ${dotCls(e.status)}"></span>
      <div>
        <div class="tl-head">
          <span class="tl-title">${esc(e.eventType)}</span>
          <span class="tl-time">${esc(fmtShortTime(e.createdAt))}</span>
        </div>
        <div class="tl-detail"><span class="mono">${esc(e.utr)}</span> · ${esc(e.detail || '')}</div>
      </div>
    </div>`).join('');
}

function renderTransactions() {
  const q = state.txnQuery;
  const filtered = state.txns.filter((t) => {
    if (state.bankFilter && t.payerBankCode !== state.bankFilter && t.payeeBankCode !== state.bankFilter) return false;
    if (!q) return true;
    return [t.utr, t.clientTxnId, t.payerVpa, t.payeeVpa, t.payerBankCode, t.payeeBankCode, t.status]
      .some((f) => String(f ?? '').toLowerCase().includes(q));
  });

  const bankChip = $('activeBankFilter');
  if (state.bankFilter) {
    bankChip.textContent = `Bank: ${state.bankFilter} ×`;
    bankChip.classList.remove('hidden');
  } else {
    bankChip.classList.add('hidden');
  }

  $('overviewTxnTable').querySelector('tbody').innerHTML = state.txns.slice(0, 7).map((t) => `
    <tr class="clickable" data-detail="${esc(t.utr)}">
      <td class="mono">${esc(t.utr)}</td>
      <td><div class="route-cell"><span>${esc(t.payerVpa)}</span><span class="route-sub">→ ${esc(t.payeeVpa)}</span></div></td>
      <td class="num"><strong>${esc(inr(t.amount))}</strong></td>
      <td>${badge(t.status)}</td>
      <td class="mono muted">${esc(fmtShortTime(t.createdAt))}</td>
    </tr>`).join('') || '<tr><td colspan="5" class="empty-cell">No transactions yet.</td></tr>';

  const fullBody = $('txnTable').querySelector('tbody');
  fullBody.innerHTML = filtered.map((t) => `
    <tr class="clickable" data-detail="${esc(t.utr)}">
      <td class="mono">${esc(t.utr)}${copyButton(t.utr)}</td>
      <td><div class="route-cell"><span class="mono">${esc(t.payerVpa)}</span><span class="route-sub mono">→ ${esc(t.payeeVpa)}</span></div></td>
      <td class="num"><strong>${esc(inr(t.amount))}</strong></td>
      <td>${badge(t.status)}${t.failureReason ? `<div class="reason-sub">${esc(t.failureReason)}</div>` : ''}</td>
      <td class="num mono">${esc(t.retryCount)}/${esc(t.maxRetries)}</td>
      <td class="mono muted">${esc(fmtTime(t.createdAt))}</td>
      <td class="num"><button type="button" class="btn-small" data-detail="${esc(t.utr)}">Open</button></td>
    </tr>`).join('') || '<tr><td colspan="7" class="empty-cell">No transactions match this filter.</td></tr>';

  document.querySelectorAll('[data-detail]').forEach((el) => {
    el.addEventListener('click', (e) => {
      if (e.target.closest('[data-copy]')) return;
      showDetail(el.dataset.detail);
    });
  });
  bindCopyButtons(fullBody);
}

function renderEvents() {
  $('eventCountChip').textContent = `${state.events.length} events`;
  $('eventTable').querySelector('tbody').innerHTML = state.events.map((e) => `
    <tr>
      <td class="mono muted">${esc(fmtTime(e.createdAt))}</td>
      <td class="mono">${esc(e.utr)}</td>
      <td class="mono">${esc(e.eventType)}</td>
      <td class="mono muted">${esc(e.source)}</td>
      <td>${badge(e.status)}</td>
      <td>${esc(e.detail || '—')}</td>
    </tr>`).join('') || '<tr><td colspan="6" class="empty-cell">No events recorded.</td></tr>';
}

function renderLedger() {
  let dr = 0; let cr = 0;
  state.ledger.forEach((l) => {
    if (l.direction === 'DR') dr += Number(l.amount || 0);
    if (l.direction === 'CR') cr += Number(l.amount || 0);
  });
  const ok = Math.abs(dr - cr) < 0.01;
  const chip = $('ledgerBalanceChip');
  chip.textContent = ok ? `Balanced · DR = CR (${inr(dr)})` : `Diff ${inr(dr - cr)}`;
  chip.className = 'meta-pill ' + (ok ? 'ok' : 'warn');

  $('ledgerTable').querySelector('tbody').innerHTML = state.ledger.map((l) => `
    <tr>
      <td class="mono">${esc(l.entryId)}</td>
      <td class="mono">${esc(l.utr)}</td>
      <td class="mono">${esc(l.accountCode)}</td>
      <td>${esc(l.bankCode)}</td>
      <td>${badge(l.direction)}</td>
      <td class="num"><strong>${esc(inr(l.amount))}</strong></td>
      <td class="mono muted">${esc(l.entryType)}</td>
      <td class="mono muted">${esc(fmtTime(l.createdAt))}</td>
    </tr>`).join('') || '<tr><td colspan="8" class="empty-cell">No ledger rows yet.</td></tr>';
}

function renderReconciliation() {
  const r = state.recon;
  if (!r) return;
  $('openBreaksChip').textContent = `${r.openBreaks ?? 0} open`;
  $('openBreaksChip').className = 'meta-pill ' + ((r.openBreaks ?? 0) > 0 ? 'warn' : 'ok');

  $('reconRuns').querySelector('tbody').innerHTML = r.runs.map((x) => `
    <tr>
      <td class="mono">${esc(x.runId)}</td>
      <td class="mono muted">${esc(fmtTime(x.runAt))}</td>
      <td class="num">${esc(x.totalSwitchEntries)}</td>
      <td class="num">${esc(x.totalBankEntries)}</td>
      <td class="num">${esc(x.matchedCount)}</td>
      <td class="num">${esc(x.breakCount)}</td>
      <td>${badge(x.status)}</td>
    </tr>`).join('') || '<tr><td colspan="7" class="empty-cell">No runs yet.</td></tr>';

  $('reconBreaks').querySelector('tbody').innerHTML = r.breaks.map((b) => `
    <tr>
      <td class="mono">${esc(b.runId)}</td>
      <td class="mono">${esc(b.utr)}</td>
      <td>${badge(b.breakType)}</td>
      <td class="num">${esc(inr(b.switchAmount))}</td>
      <td class="num">${esc(inr(b.bankAmount))}</td>
      <td>${esc(b.reason)}</td>
      <td>${b.resolved ? badge('RESOLVED') : badge('PENDING')}</td>
      <td class="num">${b.resolved ? '' : `<button type="button" class="btn-small" data-resolve="${esc(b.id)}">Resolve</button>`}</td>
    </tr>`).join('') || '<tr><td colspan="8" class="empty-cell">No breaks flagged.</td></tr>';

  $('reconBreaks').querySelectorAll('[data-resolve]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      try {
        await api(`/api/v1/reconciliation/breaks/${encodeURIComponent(btn.dataset.resolve)}/resolve`, { method: 'POST' });
        toast('Break marked resolved', 'ok');
        await Promise.all([loadReconciliation(), loadDashboard()]);
      } catch (err) { toast('Resolve failed: ' + err.message, 'error'); }
    });
  });
}

function renderSettlements() {
  $('settlementTable').querySelector('tbody').innerHTML = state.settlements.map((s) => `
    <tr>
      <td class="mono">${esc(s.batchId)}</td>
      <td><strong>${esc(s.bankCode)}</strong></td>
      <td class="num"><strong>${esc(inr(s.netAmount))}</strong></td>
      <td class="num">${esc(s.txnCount)}</td>
      <td>${badge(s.status)}</td>
      <td class="mono muted">${esc(s.settlementDate || '—')}</td>
    </tr>`).join('') || '<tr><td colspan="6" class="empty-cell">No settlement batches yet.</td></tr>';
}

function renderDirectory() {
  const dir = state.directory;
  if (!dir) return;
  const payer = $('payerVpa');
  const payee = $('payeeVpa');
  const prevPayer = payer.value;
  const prevPayee = payee.value;
  payer.innerHTML = dir.vpas.filter((v) => v.handleType === 'PERSONAL').map((v) => `<option value="${esc(v.vpa)}">${esc(v.vpa)}</option>`).join('');
  payee.innerHTML = dir.vpas.map((v) => `<option value="${esc(v.vpa)}">${esc(v.vpa)}</option>`).join('');
  if (prevPayer) payer.value = prevPayer;
  if (prevPayee) payee.value = prevPayee;
  else if (payee.options.length > 0) payee.selectedIndex = Math.min(9, payee.options.length - 1);

  $('directoryAccounts').innerHTML = `
    <h2 class="section-heading">Banks (${esc(dir.banks.length)})</h2>
    <div class="table-wrap"><table><thead><tr><th>Code</th><th>Bank</th><th>IFSC</th><th>Settlement</th></tr></thead><tbody>
      ${dir.banks.map((b) => `<tr><td class="mono"><strong>${esc(b.bankCode)}</strong></td><td>${esc(b.bankName)}</td><td class="mono muted">${esc(b.ifscPrefix)}</td><td class="mono muted">${esc(b.settlementAccount)}</td></tr>`).join('')}
    </tbody></table></div>
    <h2 class="section-heading spaced">Accounts (${esc(dir.accounts.length)})</h2>
    <div class="table-wrap"><table><thead><tr><th>Account</th><th>Holder</th><th>Bank</th><th class="num">Balance</th><th>KYC</th></tr></thead><tbody>
      ${dir.accounts.map((a) => `<tr><td class="mono">${esc(a.accountNo)}</td><td>${esc(a.holderName)}</td><td>${esc(a.bankCode)}</td><td class="num"><strong>${esc(inr(a.balance))}</strong></td><td>${badge(a.kycStatus)}</td></tr>`).join('')}
    </tbody></table></div>`;

  $('vpaTable').querySelector('tbody').innerHTML = dir.vpas.map((v) => `
    <tr><td class="mono">${esc(v.vpa)}</td><td>${badge(v.handleType)}</td><td class="muted">${esc(v.merchantCategory || '—')}</td><td class="num mono muted">${esc(v.accountId)}</td></tr>`).join('');
}

/* Slide-Over Inspector Drawer */
function closeDrawer() {
  state.selectedUtr = null;
  state.showReverseForm = false;
  $('detailDrawer').classList.add('hidden');
  $('drawerBackdrop').classList.add('hidden');
}

async function showDetail(utr) {
  state.selectedUtr = utr;
  const drawer = $('detailDrawer');
  const backdrop = $('drawerBackdrop');
  try {
    const d = await api('/api/v1/payments/' + encodeURIComponent(utr));
    const t = d.transaction;
    drawer.classList.remove('hidden');
    backdrop.classList.remove('hidden');

    const canRev = t.status === 'SETTLED';
    drawer.innerHTML = `
      <div class="drawer-header">
        <div>
          <h2>${esc(t.utr)}${copyButton(t.utr)}</h2>
          <p class="card-sub">${esc(t.payerVpa)} → ${esc(t.payeeVpa)}</p>
        </div>
        <div class="head-actions">
          ${badge(t.status)}
          <button type="button" class="icon-btn" id="closeDrawerBtn" aria-label="Close inspector">
            <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><line x1="18" y1="6" x2="6" y2="18"></line><line x1="6" y1="6" x2="18" y2="18"></line></svg>
          </button>
        </div>
      </div>
      <div class="drawer-body">
        ${canRev && !state.showReverseForm ? '<div><button type="button" class="btn-danger" id="openReverseBtn">Reverse payment</button></div>' : ''}
        ${canRev && state.showReverseForm ? `
          <form id="reverseForm" class="reverse-box">
            <div class="field">
              <label for="reverseReason">Reversal reason</label>
              <textarea id="reverseReason" rows="2" maxlength="255" required>Customer dispute / duplicate settlement</textarea>
            </div>
            <div class="head-actions">
              <button type="submit" class="btn-danger">Confirm reversal</button>
              <button type="button" class="btn-outline" id="cancelReverseBtn">Cancel</button>
            </div>
          </form>` : ''}

        <div>
          <h3 class="section-heading">Transfer summary</h3>
          <div class="kv-grid">
            <div class="kv-row"><span>Amount</span><strong class="mono">${esc(inr(t.amount))}</strong></div>
            <div class="kv-row"><span>Client Txn ID</span><span class="mono">${esc(t.clientTxnId)}</span></div>
            <div class="kv-row"><span>Route Banks</span><span class="mono">${esc(t.payerBankCode)} → ${esc(t.payeeBankCode)}</span></div>
            <div class="kv-row"><span>Bank Ref</span><span class="mono">${esc(t.bankReference || '—')}</span></div>
            <div class="kv-row"><span>Failure Reason</span><span>${esc(t.failureReason || '—')}</span></div>
            <div class="kv-row"><span>Retries</span><span class="mono">${esc(t.retryCount)} / ${esc(t.maxRetries)}</span></div>
            <div class="kv-row"><span>Created</span><span class="mono">${esc(fmtTime(t.createdAt))}</span></div>
          </div>
        </div>

        <div>
          <h3 class="section-heading">Event timeline (${esc(d.events.length)})</h3>
          <div class="event-feed">
            ${d.events.map((e) => `
              <div class="tl-item">
                <span class="tl-dot ${dotCls(e.status)}"></span>
                <div>
                  <div class="tl-head"><span class="tl-title">${esc(e.eventType)}</span><span class="tl-time">${esc(fmtTime(e.createdAt))}</span></div>
                  <div class="tl-detail"><span class="mono">${esc(e.source)}</span> · ${esc(e.detail || '')}</div>
                </div>
              </div>`).join('') || '<div class="muted">No events recorded.</div>'}
          </div>
        </div>

        <div>
          <h3 class="section-heading">Ledger postings (${esc(d.ledger.length)})</h3>
          <div class="table-wrap"><table><thead><tr><th>Type</th><th>Account</th><th>Side</th><th class="num">Amount</th></tr></thead><tbody>
            ${d.ledger.map((l) => `<tr><td class="mono">${esc(l.entryType)}</td><td class="mono">${esc(l.accountCode)}</td><td>${badge(l.direction)}</td><td class="num">${esc(inr(l.amount))}</td></tr>`).join('') || '<tr><td colspan="4" class="empty-cell">No ledger rows.</td></tr>'}
          </tbody></table></div>
        </div>
      </div>`;

    bindCopyButtons(drawer);
    $('closeDrawerBtn').addEventListener('click', closeDrawer);
    if ($('openReverseBtn')) $('openReverseBtn').addEventListener('click', () => { state.showReverseForm = true; showDetail(utr); });
    if ($('cancelReverseBtn')) $('cancelReverseBtn').addEventListener('click', () => { state.showReverseForm = false; showDetail(utr); });
    if ($('reverseForm')) {
      $('reverseForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        const reason = $('reverseReason').value.trim();
        if (!reason) return;
        try {
          const res = await api(`/api/v1/payments/${encodeURIComponent(utr)}/reverse`, {
            method: 'POST',
            body: JSON.stringify({ reason })
          });
          state.showReverseForm = false;
          toast(`Reversal queued (${res.reversal.reversalId})`, 'ok');
          setTimeout(() => refreshAll(true), 1000);
          await refreshAll(true);
        } catch (err) { toast('Reversal failed: ' + err.message, 'error'); }
      });
    }
  } catch (err) { toast('Load failed: ' + err.message, 'error'); }
}

/* Loaders */
async function loadDashboard() {
  const d = await api('/api/v1/dashboard');
  state.dashboard = d;
  renderOverview(d);
  $('liveBadge').classList.remove('offline');
  $('liveLabel').textContent = 'Live';
  $('footerStatus').textContent = `PostgreSQL UP (${d.dbLatencyMs ?? '—'} ms) · Kafka ${d.topics.length} topics`;
}
async function loadTransactions() {
  const qs = state.statusFilter ? '&status=' + encodeURIComponent(state.statusFilter) : '';
  state.txns = await api('/api/v1/payments?limit=100' + qs);
  renderTransactions();
}
async function loadEvents() { state.events = await api('/api/v1/events?limit=120'); renderEvents(); }
async function loadLedger() { state.ledger = await api('/api/v1/ledger?limit=120'); renderLedger(); }
async function loadReconciliation() { state.recon = await api('/api/v1/reconciliation/report'); renderReconciliation(); }
async function loadSettlements() { state.settlements = await api('/api/v1/settlements'); renderSettlements(); }
async function loadDirectory() { state.directory = await api('/api/v1/directory'); renderDirectory(); }

async function refreshCurrentView() {
  const tasks = [loadDashboard()];
  if (state.view === 'overview' || state.view === 'payments') tasks.push(loadTransactions());
  if (state.view === 'stream') tasks.push(loadEvents());
  if (state.view === 'ledger') tasks.push(loadLedger());
  if (state.view === 'reconciliation') tasks.push(loadReconciliation());
  if (state.view === 'settlements') tasks.push(loadSettlements());
  if (state.view === 'directory') tasks.push(loadDirectory());
  await Promise.all(tasks);
}

async function refreshAll(all = false) {
  try {
    if (all) {
      await Promise.all([loadDashboard(), loadTransactions(), loadEvents(), loadLedger(), loadReconciliation(), loadSettlements(), loadDirectory()]);
    } else {
      await refreshCurrentView();
    }
    if (state.selectedUtr && !state.showReverseForm) await showDetail(state.selectedUtr);
  } catch (err) {
    $('liveBadge').classList.add('offline');
    $('liveLabel').textContent = 'Offline';
    $('footerStatus').textContent = 'Backend unreachable';
    if (all) toast('Connection error: ' + err.message, 'error');
  }
}

/* Bind UI Events */
function initEvents() {
  $('brandHome').addEventListener('click', () => setView('overview'));
  document.querySelectorAll('.nav-link').forEach((btn) => btn.addEventListener('click', () => setView(btn.dataset.view)));
  document.querySelectorAll('[data-nav]').forEach((btn) => btn.addEventListener('click', () => setView(btn.dataset.nav)));

  $('quickPayBtn').addEventListener('click', () => { setView('payments'); $('amount').focus(); });
  $('heroReconBtn').addEventListener('click', async () => {
    setView('reconciliation');
    $('runRecon').click();
  });

  $('searchTrigger').addEventListener('click', openCmd);
  $('cmdBackdrop').addEventListener('click', closeCmd);
  $('cmdInput').addEventListener('input', (e) => renderCmdResults(e.target.value));

  $('drawerBackdrop').addEventListener('click', closeDrawer);
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') { closeCmd(); if (state.selectedUtr) closeDrawer(); }
    const typing = ['INPUT', 'TEXTAREA', 'SELECT'].includes(document.activeElement.tagName);
    if ((e.key === '/' && !typing) || ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k')) {
      e.preventDefault();
      openCmd();
    }
  });

  $('txnSearch').addEventListener('input', (e) => {
    state.txnQuery = e.target.value.trim().toLowerCase();
    renderTransactions();
  });
  $('activeBankFilter').addEventListener('click', () => {
    state.bankFilter = '';
    renderTransactions();
  });

  $('statusPills').querySelectorAll('.pill').forEach((p) => {
    p.addEventListener('click', () => {
      $('statusPills').querySelectorAll('.pill').forEach((x) => x.classList.remove('active'));
      p.classList.add('active');
      state.statusFilter = p.dataset.status || '';
      loadTransactions();
    });
  });

  $('regenTxn').addEventListener('click', () => { $('clientTxnId').value = newClientTxnId(); });
  $('refreshTxns').addEventListener('click', () => loadTransactions().then(() => toast('Refreshed', 'ok')));
  $('exportTxnsCsv').addEventListener('click', () => {
    downloadCsv('upi-transactions.csv',
      ['UTR', 'ClientTxnId', 'PayerVPA', 'PayeeVPA', 'Amount', 'Status', 'Retries', 'CreatedAt'],
      state.txns.map((t) => [t.utr, t.clientTxnId, t.payerVpa, t.payeeVpa, t.amount, t.status, t.retryCount, t.createdAt]));
    toast('Exported upi-transactions.csv', 'ok');
  });
  $('exportLedgerCsv').addEventListener('click', () => {
    downloadCsv('upi-ledger.csv',
      ['EntryId', 'UTR', 'Account', 'Bank', 'Side', 'Amount', 'Type', 'CreatedAt'],
      state.ledger.map((l) => [l.entryId, l.utr, l.accountCode, l.bankCode, l.direction, l.amount, l.entryType, l.createdAt]));
    toast('Exported upi-ledger.csv', 'ok');
  });

  $('payForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      const res = await api('/api/v1/payments/initiate', {
        method: 'POST',
        body: JSON.stringify({
          clientTxnId: $('clientTxnId').value.trim(),
          payerVpa: $('payerVpa').value,
          payeeVpa: $('payeeVpa').value,
          amount: Number($('amount').value),
          note: $('note').value.trim()
        })
      });
      const lbl = res.duplicateDetected ? 'IDEMPOTENT REPLAY' : 'ACCEPTED';
      showCallout($('payResult'), `${lbl} · ${res.utr} · ${res.status}`, 'ok');
      toast(`${lbl}: ${res.utr}`, 'ok');
      await refreshAll(false);
      setTimeout(() => { refreshAll(false); showDetail(res.utr); }, 1400);
      setTimeout(() => refreshAll(false), 4000);
    } catch (err) {
      showCallout($('payResult'), 'Rejected: ' + err.message, 'error');
      toast(err.message, 'error');
    }
  });

  $('runRecon').addEventListener('click', async () => {
    try {
      const res = await api('/api/v1/reconciliation/run', { method: 'POST', body: JSON.stringify({ notes: 'Editorial dashboard run' }) });
      showCallout($('reconResult'), `Run ${res.run.runId}: matched ${res.run.matchedCount}, breaks ${res.run.breakCount} (${res.run.status})`, 'ok');
      toast('Reconciliation complete', 'ok');
      await Promise.all([loadReconciliation(), loadDashboard()]);
    } catch (err) { showCallout($('reconResult'), err.message, 'error'); }
  });

  $('runSettlement').addEventListener('click', async () => {
    try {
      const rows = await api('/api/v1/settlements/run', { method: 'POST' });
      showCallout($('settlementResult'), rows.length ? `Created ${rows.length} settlement batch(es).` : 'No unsettled ledger entries.', 'ok');
      await Promise.all([loadSettlements(), loadDashboard()]);
    } catch (err) { showCallout($('settlementResult'), err.message, 'error'); }
  });

  $('failureRate').addEventListener('input', () => { $('frLabel').textContent = $('failureRate').value; });
  $('configForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    try {
      const cfg = await api('/api/v1/simulator/config', {
        method: 'PUT',
        body: JSON.stringify({
          failureRate: Number($('failureRate').value),
          latencyMs: Number($('latencyMs').value),
          forceFailure: $('forceFailure').checked,
          forcedUtr: $('forcedUtr').value.trim() || ''
        })
      });
      showCallout($('configResult'), `Updated · failureRate=${cfg.failureRate}, latencyMs=${cfg.latencyMs}`, 'ok');
      toast('Simulator updated', 'ok');
      await loadDashboard();
    } catch (err) { showCallout($('configResult'), err.message, 'error'); }
  });
}

/* Boot */
initTheme();
initEvents();
$('clientTxnId').value = newClientTxnId();
$('clock').textContent = new Date().toLocaleTimeString('en-IN', { hour12: false });
setInterval(() => { $('clock').textContent = new Date().toLocaleTimeString('en-IN', { hour12: false }); }, 1000);
Promise.all([loadDirectory(), refreshAll(true)]).catch((err) => toast('Init failed: ' + err.message, 'error'));
setInterval(() => { if (!document.hidden) refreshAll(false); }, 3000);
