// Parollar seyfi (Android). Shifrlash va telefon paroli bilan tasdiqlash ilovaning o'zida (Vault.kt).
const $ = id => document.getElementById(id);
const A = window.Android;
let items = [], editing = null, idleTimer = null;

const status = () => JSON.parse(A.vaultStatus());
const uid = () => Math.random().toString(36).slice(2) + Date.now().toString(36);

function readLog() {
  try { return JSON.parse(A.get('"vaultLog"')).vaultLog || { jami: 0, ruxsat: 0, hujum: 0, events: [] }; }
  catch { return { jami: 0, ruxsat: 0, hujum: 0, events: [] }; }
}

function renderLog(s) {
  const L = readLog();
  $('stats').innerHTML = [
    [L.jami, 'jami kirishlar'], [L.ruxsat, 'ruxsat berilgan'],
    [L.hujum, 'hujum / urinishlar', 'color:#dc2626'],
    [s.unlocked ? items.length : '🔒', 'saqlangan parollar']
  ].map(([v, l, st]) => `<div class="stat"><b style="${st || ''}">${v}</b><span>${l}</span></div>`).join('');
  $('log').innerHTML = L.events.slice(0, 20).map(e => `<tr${e.hujum ? ' style="color:#dc2626"' : ''}>
    <td class="num small">${new Date(e.t).toLocaleString([], { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })}</td>
    <td><b>${esc(e.amal)}</b><div class="small muted">${esc(e.holat)}${e.tafsilot ? ' · ' + esc(e.tafsilot) : ''}</div></td></tr>`).join('')
    || '<tr><td class="muted">Hali hodisa yo\'q</td></tr>';
}

function render() {
  const s = status();
  $('locked').hidden = s.unlocked;
  $('open').hidden = !s.unlocked;
  if (!s.secure) {
    $('lockMsg').textContent = "Telefoningizda ekran qulfi (PIN, chizma yoki parol) o'rnatilmagan. Avval Sozlamalar → Xavfsizlik bo'limida qulf o'rnating.";
    $('unlock').disabled = true;
  }
  if (s.unlocked) { items = JSON.parse(A.vaultRead() || '[]'); list(); resetIdle(); }
  renderLog(s);
}

function list() {
  const q = $('q').value.toLowerCase();
  const rows = items.filter(i => !q || (i.title + i.url + i.login).toLowerCase().includes(q))
    .sort((a, b) => (a.title || '').localeCompare(b.title || ''));
  $('list').innerHTML = rows.map(i => `<div class="card" data-id="${i.id}">
      <h2 style="margin-bottom:2px">${esc(i.title || hostOf(i.url) || 'Nomsiz')}</h2>
      <div class="small muted">${esc(hostOf(i.url) || i.url || '')}</div>
      <div style="margin:8px 0"><b>${esc(i.login)}</b> · <span class="pw" style="font-family:monospace">••••••••</span></div>
      ${i.note ? `<div class="small muted">${esc(i.note)}</div>` : ''}
      <div style="display:flex;gap:6px;flex-wrap:wrap;margin-top:8px">
        <button data-a="login">Login nusxa</button><button data-a="view">Ko'rsatish</button>
        <button data-a="copy">Parol nusxa</button>${i.url ? '<button data-a="go">Saytga o\'tish</button>' : ''}
        <button data-a="edit">Tahrirlash</button><button data-a="del">O'chirish</button>
      </div></div>`).join('') || '<div class="card muted">Hali parol saqlanmagan. «+ Yangi» yoki «CSV import» ni bosing.</div>';
  document.querySelectorAll('#list button').forEach(b => b.onclick = () => act(b.dataset.a, b.closest('[data-id]')));
}

function persist() {
  const r = A.vaultSave(JSON.stringify(items));
  if (r !== 'ok') { alert('Saqlab bo\'lmadi: ' + r); render(); return false; }
  return true;
}

function act(a, card) {
  const it = items.find(i => i.id === card.dataset.id);
  if (!it) return;
  const name = it.title || hostOf(it.url);
  if (a === 'login') { A.vaultReveal('copy', name + ' (login)', it.login); return; }
  if (a === 'view' || a === 'copy') {
    const r = A.vaultReveal(a, name, it.password);
    if (r === 'locked') { alert("Juda ko'p parol ochildi — xavfsizlik uchun seyf qulflandi."); return render(); }
    if (a === 'view') card.querySelector('.pw').textContent = it.password;
    else toast('Parol nusxalandi (45 soniyada o\'chadi)');
    return renderLog(status());
  }
  if (a === 'go') {
    // Havolaga o'tishdan oldin ruxsat so'rash
    const ok = confirm(`«${hostOf(it.url)}» saytiga o'tilsinmi?\n\nManzil: ${it.url}\n\nRuxsat bersangiz, parol buferga nusxalanadi va sayt brauzerda ochiladi.`);
    A.vaultLogEvent('Saytga o\'tish', ok ? 'Ruxsat berildi' : 'Rad etildi', it.url, false, ok);
    if (!ok) return renderLog(status());
    if (A.vaultReveal('copy', name, it.password) === 'locked') return render();
    const link = document.createElement('a'); link.href = /^https?:/.test(it.url) ? it.url : 'https://' + it.url; link.click();
    return;
  }
  if (a === 'edit') return openForm(it);
  if (a === 'del' && confirm(`«${name}» o'chirilsinmi?`)) {
    items = items.filter(i => i !== it);
    if (persist()) { A.vaultLogEvent('Yozuv o\'chirildi', 'Ruxsat', name, false, true); list(); renderLog(status()); }
  }
}

function openForm(it) {
  editing = it || null;
  $('form').hidden = false;
  $('formTitle').textContent = it ? 'Tahrirlash' : 'Yangi yozuv';
  for (const k of ['title', 'url', 'login', 'pass', 'note']) $('f_' + k).value = it ? (k === 'pass' ? it.password : it[k]) || '' : '';
  $('f_title').focus();
}

function genPassword(n = 18) {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*-_=+';
  const r = crypto.getRandomValues(new Uint32Array(n));
  return [...r].map(x => chars[x % chars.length]).join('');
}

function parseCSV(t) {
  const rows = []; let row = [], f = '', q = false;
  for (let i = 0; i < t.length; i++) {
    const c = t[i];
    if (q) { if (c === '"') { if (t[i + 1] === '"') { f += '"'; i++; } else q = false; } else f += c; }
    else if (c === '"') q = true;
    else if (c === ',' || c === ';') { row.push(f); f = ''; }
    else if (c === '\n' || c === '\r') { if (c === '\r' && t[i + 1] === '\n') i++; row.push(f); rows.push(row); row = []; f = ''; }
    else f += c;
  }
  if (f || row.length) { row.push(f); rows.push(row); }
  return rows.filter(r => r.some(x => x.trim()));
}

// Chrome / Google Password Manager / Firefox / Bitwarden eksport fayllari (CSV)
window.__vaultImport = text => {
  const rows = parseCSV(text.replace(/^﻿/, ''));
  if (rows.length < 2) return alert('Faylda parollar topilmadi.');
  const h = rows[0].map(x => x.trim().toLowerCase());
  const col = (...names) => h.findIndex(x => names.includes(x));
  const ci = { title: col('name', 'title'), url: col('url', 'website', 'login_uri', 'origin'), login: col('username', 'login', 'login_username', 'user'),
    pass: col('password', 'login_password'), note: col('note', 'notes', 'extra', 'comment') };
  if (ci.pass < 0) return alert("CSV sarlavhasida «password» ustuni topilmadi.");
  let n = 0;
  for (const r of rows.slice(1)) {
    const it = { id: uid(), title: r[ci.title] || '', url: r[ci.url] || '', login: r[ci.login] || '', password: r[ci.pass] || '', note: ci.note >= 0 ? r[ci.note] || '' : '', updated: Date.now() };
    if (!it.password) continue;
    if (items.some(x => x.url === it.url && x.login === it.login)) continue;
    items.push(it); n++;
  }
  if (persist()) {
    alert(`${n} ta parol seyfga qo'shildi.\n\nMuhim: asl CSV fayl shifrlanmagan — uni telefoningizdan (Yuklamalar papkasidan) o'chiring.`);
    render();
  }
};

window.__vaultAuth = (ok, msg) => {
  if (!ok) {
    if (msg === 'nosecure') $('lockMsg').textContent = "Telefonda ekran qulfi o'rnatilmagan.";
    else if (msg === 'invalidated') {
      if (confirm("Telefon qulfi o'zgartirilgani yoki o'chirilgani sababli eski seyf kaliti yaroqsiz bo'lib qolgan. Eski seyfni ochib bo'lmaydi. Yangi bo'sh seyf yaratilsinmi?")) A.vaultReset();
    } else $('lockMsg').textContent = 'Seyf ochilmadi' + (msg ? ': ' + msg : '');
  } else $('lockMsg').textContent = '';
  render();
};

function resetIdle() {
  clearTimeout(idleTimer);
  idleTimer = setTimeout(() => { if (status().unlocked) { A.vaultLock(); render(); } }, 120000);
}

function toast(t) {
  const d = document.createElement('div');
  d.textContent = t;
  d.style.cssText = 'position:fixed;left:50%;bottom:24px;transform:translateX(-50%);background:#111;color:#fff;padding:10px 16px;border-radius:20px;font-size:13px;z-index:9';
  document.body.appendChild(d); setTimeout(() => d.remove(), 2200);
}

$('unlock').onclick = () => { $('lockMsg').textContent = ''; A.vaultUnlock(); };
$('lock').onclick = () => { A.vaultLock(); render(); };
$('add').onclick = () => openForm(null);
$('cancel').onclick = () => { $('form').hidden = true; };
$('gen').onclick = () => { $('f_pass').value = genPassword(); };
$('import').onclick = () => A.vaultImport();
$('q').oninput = list;
$('save').onclick = () => {
  const v = k => $('f_' + k).value.trim();
  if (!v('pass')) return alert('Parol kiriting');
  const it = editing || { id: uid() };
  Object.assign(it, { title: v('title'), url: v('url'), login: v('login'), password: $('f_pass').value, note: v('note'), updated: Date.now() });
  if (!editing) items.push(it);
  if (persist()) {
    A.vaultLogEvent(editing ? 'Yozuv tahrirlandi' : 'Yangi parol saqlandi', 'Ruxsat', it.title || hostOf(it.url), false, true);
    $('form').hidden = true; list(); renderLog(status());
  }
};
['touchstart', 'keydown', 'click'].forEach(ev => document.addEventListener(ev, () => { if (!$('open').hidden) resetIdle(); }, true));
window.__onResume = () => render();
render();
