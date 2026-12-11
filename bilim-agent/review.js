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
  const pages = rankPages(current).filter(p => p.kind !== 'app');
  const all = Object.values(current.pages).filter(p => !['post', 'media', 'shared'].includes(p.kind));
  const sum = k => all.reduce((a, p) => a + (k === 'comments' ? p.comments.length : p[k]), 0);

  $('stats').innerHTML = [
    [fmtTime(sum('seconds')), 'faol vaqt'], [pages.length, 'kontent'],
    [sum('likes'), 'like'], [sum('saves'), 'saqlangan'], [sum('comments'), 'izoh'], [current.downloads.length, 'yuklangan fayl']
  ].map(([v, l]) => `<div class="stat"><b>${v}</b><span>${l}</span></div>`).join('');

  $('analyze').disabled = !pages.length;
  $('confirmInfo').innerHTML = current.confirmed
    ? '✅ Bu kun allaqachon tasdiqlangan. Qayta tahlil qilib, bilim bazasidagi yozuvni yangilashingiz mumkin.'
    : $('confirmInfo').innerHTML;

  $('pagesHint').innerHTML = pages.length ? '' :
    "Hali video, post yoki sahifa yozilmagan. Telefonda: «bildirishnomalarga kirish» ruxsatini bering (YouTube videolari uchun), " +
    "havolalarni «Ulashish → Bilim Agenti» qiling yoki «YouTube tarixini import» tugmasidan foydalaning.";
  $('pages').innerHTML = !pages.length ? '' : '<tr><th>Sahifa</th><th>Vaqt</th><th>❤</th><th>🔖</th><th>💬</th><th>Ball</th></tr>' +
    pages.slice(0, 30).map(p => `<tr><td>${link(p)}</td><td class="num">${fmtTime(p.seconds)}</td><td class="num">${p.likes}</td>
      <td class="num">${p.saves}</td><td class="num">${p.comments.length}</td><td class="num">${p.score.toFixed(1)}</td></tr>`).join('');

  const dom = {};
  all.forEach(p => dom[p.domain] = (dom[p.domain] || 0) + p.seconds);
  const dl = Object.entries(dom).sort((a, b) => b[1] - a[1]).slice(0, 15);
  const max = dl[0]?.[1] || 1;
  $('domains').innerHTML = dl.map(([d, s]) =>
    `<tr><td style="width:38%">${esc(d)}</td><td style="width:34%"><div class="bar" style="width:${(s / max * 100).toFixed(0)}%"></div></td><td class="num">${fmtTime(s)}</td></tr>`).join('')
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

async function loadAlerts() {
  const { alerts = {} } = await chrome.storage.local.get('alerts');
  const list = Object.values(alerts).filter(a => !a.dismissed).sort((a, b) => (b.member && !b.resolved) - (a.member && !a.resolved) || b.last - a.last);
  $('alertsCard').hidden = !list.length;
  if (!list.length) return;
  const active = list.filter(a => a.member && !a.resolved).length;
  $('alertsInfo').innerHTML = (active ? `<b style="color:#dc2626">${active} ta taqiqlangan manbaga a'zolik aniqlangan. Har soatda eslatiladi.</b> ` : '') +
    "Manba: O'zbekiston Respublikasi Oliy sudi ro'yxati (sud.uz). Bu materiallarni saqlash, tarqatish va namoyish etish qonunga ko'ra taqiqlangan. " +
    "«Ehtimoliy» moslik faqat nom bo'yicha topilgan, xato bo'lishi mumkin.";
  $('alerts').innerHTML = '<tr><th>Manba</th><th>Holat</th><th></th></tr>' + list.map(a => `<tr>
    <td><b>${esc(a.name)}</b><div class="small muted">${esc(a.platform)} · <a href="${esc(a.url)}" target="_blank">${esc(hostOf(a.url))}</a> · ${a.visits} marta</div></td>
    <td>${a.member && !a.resolved ? '<span class="badge-red">A\'ZO</span>' : a.resolved ? '<span class="tag">chiqilgan</span>' : '<span class="badge-amber">ko\'rilgan</span>'}
      <span class="tag">${esc(a.level)}</span></td>
    <td class="num">${a.member && !a.resolved ? `<button class="ok" data-a="resolve" data-k="${esc(a.key)}">A'zolikdan chiqdim</button>` : ''}
      <button data-a="dismiss" data-k="${esc(a.key)}">Xato moslik</button></td></tr>`).join('');
  document.querySelectorAll('#alerts button').forEach(b => b.onclick = async () => {
    const { alerts = {} } = await chrome.storage.local.get('alerts');
    const a = alerts[b.dataset.k]; if (!a) return;
    if (b.dataset.a === 'resolve') a.resolved = true; else a.dismissed = true;
    await chrome.storage.local.set({ alerts });
    loadAlerts();
  });
}

// --- YouTube tarixini import (Google Takeout: watch-history.json yoki .html) ---
async function importYoutube(text) {
  let rows = [];
  try {
    const j = JSON.parse(text);
    rows = j.filter(x => x.titleUrl).map(x => ({ url: x.titleUrl, title: x.title.replace(/^(Watched|Просмотрено|Ko'rildi)\s*/i, ''),
      channel: x.subtitles?.[0]?.name || '', t: Date.parse(x.time) }));
  } catch {
    const re = /<a href="(https:\/\/www\.youtube\.com\/watch\?v=[^"]+)">([^<]+)<\/a><br><a href="[^"]+">([^<]+)<\/a><br>([^<]+)<br>/g;
    for (let m; (m = re.exec(text));) rows.push({ url: m[1], title: m[2], channel: m[3], t: Date.parse(m[4]) || Date.now() });
  }
  const since = Date.now() - 30 * 86400000;
  rows = rows.filter(r => r.t >= since);
  if (!rows.length) return alert("Fayldan oxirgi 30 kunda ko'rilgan video topilmadi. Google Takeout'dan YouTube → history → watch-history.json faylini tanlang.");
  const byDay = {};
  rows.forEach(r => (byDay[dayKey(new Date(r.t))] ||= []).push(r));
  for (const [k, list] of Object.entries(byDay)) {
    const day = await getDay(k);
    for (const r of list) {
      const url = normUrl(r.url);
      const p = day.pages[url] ||= { url, domain: 'youtube.com', title: '', desc: '', text: '', seconds: 0, likes: 0, saves: 0, comments: [], first: r.t, kind: 'media' };
      p.title = r.title.slice(0, 200); p.desc = r.channel ? 'Kanal: ' + r.channel : ''; p.text = `${r.title} ${r.channel}`;
      p.seconds = Math.max(p.seconds, 60); p.source = 'takeout';
    }
    await saveDay(day, k);
  }
  alert(`${rows.length} ta video ${Object.keys(byDay).length} kunga import qilindi.`);
  load();
}
window.__ytImport = importYoutube;
$('importYt').onclick = () => window.__pickFile ? window.__pickFile('__ytImport') : $('ytFile').click();
$('ytFile').onchange = async e => { const f = e.target.files[0]; if (f) importYoutube(await f.text()); };

load();
loadAlerts();
