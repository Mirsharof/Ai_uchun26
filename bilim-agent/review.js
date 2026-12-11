const $ = id => document.getElementById(id);
const dateIn = $('date');
let current = null, result = null;

dateIn.value = new URLSearchParams(location.search).get('d') || dayKey();
dateIn.onchange = () => { history.replaceState(null, '', '?d=' + dateIn.value); load(); };

const link = p => `<a href="${esc(p.url)}" target="_blank">${esc(p.title || p.url)}</a><div class="small muted">${esc(p.domain)}</div>`;

async function load() {
  current = await getDay(dateIn.value);
  result = null;
  $('topics').innerHTML = ''; $('status').textContent = ''; $('confirm').hidden = true;
  const pages = rankPages(current);
  const all = Object.values(current.pages);
  const sum = k => all.reduce((a, p) => a + (k === 'comments' ? p.comments.length : p[k]), 0);

  $('stats').innerHTML = [
    [fmtTime(sum('seconds')), 'faol vaqt'], [Object.keys(current.pages).length, 'sahifa'],
    [sum('likes'), 'like'], [sum('saves'), 'saqlangan'], [sum('comments'), 'izoh'], [current.downloads.length, 'yuklangan fayl']
  ].map(([v, l]) => `<div class="stat"><b>${v}</b><span>${l}</span></div>`).join('');

  $('analyze').disabled = !pages.length;
  $('confirmInfo').innerHTML = current.confirmed
    ? '✅ Bu kun allaqachon tasdiqlangan. Qayta tahlil qilib, bilim bazasidagi yozuvni yangilashingiz mumkin.'
    : $('confirmInfo').innerHTML;

  $('pages').innerHTML = '<tr><th>Sahifa</th><th>Vaqt</th><th>❤</th><th>🔖</th><th>💬</th><th>Ball</th></tr>' +
    pages.slice(0, 30).map(p => `<tr><td>${link(p)}</td><td class="num">${fmtTime(p.seconds)}</td><td class="num">${p.likes}</td>
      <td class="num">${p.saves}</td><td class="num">${p.comments.length}</td><td class="num">${p.score.toFixed(1)}</td></tr>`).join('');

  const dom = {};
  all.forEach(p => dom[p.domain] = (dom[p.domain] || 0) + p.seconds);
  const dl = Object.entries(dom).sort((a, b) => b[1] - a[1]).slice(0, 15);
  const max = dl[0]?.[1] || 1;
  $('domains').innerHTML = dl.map(([d, s]) =>
    `<tr><td style="width:35%">${esc(d)}</td><td><div class="bar" style="width:${(s / max * 100).toFixed(0)}%"></div></td><td class="num">${fmtTime(s)}</td></tr>`).join('')
    || '<tr><td class="muted">Ma\'lumot yo\'q</td></tr>';

  const icon = { like: '❤ like', save: '🔖 saqlash', comment: '💬 izoh' };
  $('events').innerHTML = current.events.slice().reverse().map(e => `<tr>
      <td class="num small muted">${new Date(e.t).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</td><td>${icon[e.kind]}</td>
      <td>${e.text ? `<b>${esc(e.text)}</b><br>` : ''}<span class="small muted">${esc(e.snippet.slice(0, 200))}</span><br>
      <a class="small" href="${esc(e.url)}" target="_blank">${esc(hostOf(e.url))}</a></td></tr>`).join('')
    || '<tr><td class="muted">Ma\'lumot yo\'q</td></tr>';

  $('downloads').innerHTML = current.downloads.map(d => `<tr><td>${esc(d.name)}</td><td class="small muted">${esc(d.mime || '')}</td>
      <td class="small">${esc(hostOf(d.from || d.url))}</td></tr>`).join('') || '<tr><td class="muted">Ma\'lumot yo\'q</td></tr>';
}

$('analyze').onclick = async () => {
  $('analyze').disabled = true;
  const settings = await getSettings();
  result = await analyzeDay(current, settings, s => $('status').textContent = s);
  $('status').textContent = `Tahlil tayyor (${result.engine} rejim). ${result.topics.length} ta mavzu topildi.`;
  $('topics').innerHTML = result.topics.map((t, i) => `<div class="topic">
      <h3><input type="checkbox" checked data-i="${i}"> ${esc(t.topic)} <span class="tag">ball: ${t.score}</span></h3>
      <div>${esc(t.summary)}</div>
      <div class="small" style="margin-top:4px">${(t.keywords || []).map(k => `<span class="tag">${esc(k)}</span>`).join('')}</div>
      <div class="small muted" style="margin-top:6px">Ilmiy manbalar (OpenAlex, so'rov: "${esc(t.query_en)}"):</div>
      <ol>${(t.sources || []).map(s => `<li><a href="${esc(s.url)}" target="_blank">${esc(s.title)}</a>
        <span class="small muted">— ${esc(s.authors)} (${s.year ?? '?'}), ${esc(s.venue)} · iqtiboslar: ${s.cited}</span></li>`).join('')
        || '<li class="muted">Manba topilmadi</li>'}</ol></div>`).join('');
  $('confirm').hidden = !result.topics.length;
  $('analyze').disabled = false;
};

$('confirm').onclick = async () => {
  const keep = [...document.querySelectorAll('#topics input:checked')].map(c => result.topics[+c.dataset.i]);
  const pagesByUrl = Object.fromEntries(result.pages.map(p => [p.url, p]));
  const entry = {
    day: dateIn.value, confirmedAt: Date.now(), engine: result.engine,
    totalSeconds: Object.values(current.pages).reduce((a, p) => a + p.seconds, 0),
    topics: keep.map(t => ({
      topic: t.topic, summary: t.summary, keywords: t.keywords || [], score: t.score, query: t.query_en,
      sources: t.sources || [],
      pages: t.pages.map(u => pagesByUrl[u]).filter(Boolean).slice(0, 8)
        .map(p => ({ url: p.url, title: p.title, domain: p.domain, minutes: Math.round(p.seconds / 60), comments: p.comments }))
    }))
  };
  const { kb = [] } = await chrome.storage.local.get('kb');
  const next = kb.filter(e => e.day !== entry.day).concat(entry).sort((a, b) => b.day.localeCompare(a.day));
  // Xom matnni o'chirib, kunni ixchamlashtirish (maxfiylik va joy uchun)
  Object.values(current.pages).forEach(p => { p.text = ''; });
  current.confirmed = true;
  await chrome.storage.local.set({ kb: next, ['day:' + dateIn.value]: current });
  location.href = 'knowledge.html#' + entry.day;
};

load();
