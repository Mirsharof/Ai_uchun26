// O'zbekistonda taqiqlangan manbalar ro'yxati (Oliy sud, sud.uz) bilan solishtirish.
// Aniq moslik: havola, domen yoki @handle. Ehtimoliy moslik: kanal/sahifa nomi to'liq mos.
const CYR = { а:'a',б:'b',в:'v',г:'g',д:'d',е:'e',ё:'yo',ж:'j',з:'z',и:'i',й:'y',к:'k',л:'l',м:'m',н:'n',о:'o',п:'p',р:'r',с:'s',т:'t',
  у:'u',ф:'f',х:'x',ц:'s',ч:'ch',ш:'sh',щ:'sh',ъ:'',ы:'i',ь:'',э:'e',ю:'yu',я:'ya',ў:'o',қ:'q',ғ:'g',ҳ:'h' };

// Yozuv farqlarini yo'qotish: kirill→lotin, x/h, q/k, apostroflar, takror harflar
function foldName(s) {
  return String(s || '').toLowerCase().replace(/[\u0400-\u04ff]/g, c => CYR[c] ?? c)
    .normalize('NFKD').replace(/[\u0300-\u036f]/g, '')
    .replace(/[ʻʼ’‘`'´]/g, '').replace(/x/g, 'h').replace(/q/g, 'k').replace(/w/g, 'v')
    .replace(/[^a-z0-9]+/g, ' ').replace(/(.)\1+/g, '$1').trim();
}

const RESTRICTED_GENERIC = new Set(['abdulloh', 'alhamdulilah', 'abu umar', 'abu abdulloh', 'islom', 'tavhid', 'abdulox', 'hamza']);

function platformOf(host) {
  host = host.replace(/^www\.|^m\.|^mobile\./, '');
  if (/(^|\.)(t\.me|telegram\.me|telegram\.org)$/.test(host)) return 'telegram';
  if (/(^|\.)instagram\.com$/.test(host)) return 'instagram';
  if (/(^|\.)threads\.(net|com)$/.test(host)) return 'threads';
  if (/(^|\.)(youtube\.com|youtu\.be)$/.test(host)) return 'youtube';
  if (/(^|\.)tiktok\.com$/.test(host)) return 'tiktok';
  if (/(^|\.)(facebook\.com|fb\.com)$/.test(host)) return 'facebook';
  if (/(^|\.)ok\.ru$/.test(host)) return 'ok';
  return 'site';
}

// URL'dan platforma va akkaunt identifikatori
function idFromUrl(raw) {
  let u; try { u = new URL(raw); } catch { return null; }
  const p = platformOf(u.hostname), seg = u.pathname.split('/').filter(Boolean);
  let id = '';
  if (p === 'telegram') {
    const m = (u.hash + u.search).match(/@([\w]+)|domain=([\w]+)/);
    id = m ? (m[1] || m[2]) : (u.hostname.includes('web.') ? '' : (seg[0] === 's' ? seg[1] : seg[0]));
  } else if (p === 'tiktok' || p === 'youtube') {
    id = (seg.find(s => s.startsWith('@')) || '').slice(1) || (['c', 'user', 'channel'].includes(seg[0]) ? seg[1] : '');
  } else if (p === 'instagram' || p === 'threads' || p === 'facebook' || p === 'ok') {
    id = ['stories', 'groups', 'group', 'profile'].includes(seg[0]) ? seg[1] : seg[0];
    if (['p', 'reel', 'reels', 'explore', 'watch', 'share', 'feed'].includes(id)) id = '';
    if (id && id.startsWith('@')) id = id.slice(1);
  }
  return { platform: p, id: (id || '').toLowerCase() };
}

function buildRestrictedIndex(list) {
  const ids = new Map(), names = new Map(), prefixes = [];
  const add = (m, k, it) => { if (k && !m.has(k)) m.set(k, it); };
  const clean = l => l.toLowerCase().replace(/^https?:\/\//, '').replace(/^www\./, '');
  for (const it of list.items) {
    const links = it.links.map(clean);
    for (const low of links) {
      if (!low.includes('/')) {
        // Faqat aniq sahifa ko'rsatilgan bo'lsa (masalan dailymotion.com/IslomDini), butun domen taqiqlanmaydi
        if (!links.some(o => o.startsWith(low + '/'))) prefixes.push([low, it, true]);
        continue;
      }
      const r = idFromUrl('https://' + low);
      if (r && r.platform !== 'site' && r.id) add(ids, r.platform + ':' + r.id, it);
      else prefixes.push([low, it, false]);
    }
    for (const h of it.handles) add(ids, it.p + ':' + h.toLowerCase(), it);
    if (/^@?[\w.]{4,}$/.test(it.name.trim()) && it.p !== 'site' && it.p !== 'other') add(ids, it.p + ':' + it.name.trim().replace(/^@/, '').toLowerCase(), it);
    const f = foldName(it.name.replace(/\(.*?\)/g, ''));
    if (f.length >= 5 && !RESTRICTED_GENERIC.has(f) && it.p !== 'site' && it.p !== 'other') add(names, it.p + ':' + f, it);
  }
  return { ids, names, prefixes, asOf: list.asOf };
}

// cand: { url, names: [], handles: [] } → [{ item, level: 'aniq'|'ehtimoliy', key }]
function matchRestricted(idx, cand) {
  const out = [], seen = new Set();
  const push = (item, level, key) => { if (!seen.has(key)) { seen.add(key); out.push({ item, level, key }); } };
  const r = cand.url ? idFromUrl(cand.url) : null;
  const platform = cand.platform || r?.platform || 'site';
  if (r?.id && idx.ids.has(r.platform + ':' + r.id)) push(idx.ids.get(r.platform + ':' + r.id), 'aniq', r.platform + ':' + r.id);
  if (cand.url) {
    const low = cand.url.toLowerCase().replace(/^https?:\/\//, '').replace(/^www\./, '');
    const host = low.split(/[/?#]/)[0];
    for (const [pre, item, isDomain] of idx.prefixes) {
      if (isDomain ? (host === pre || host.endsWith('.' + pre)) : low.startsWith(pre)) push(item, 'aniq', 'site:' + pre);
    }
  }
  for (const h of cand.handles || []) {
    const k = platform + ':' + h.replace(/^@/, '').toLowerCase();
    if (idx.ids.has(k)) push(idx.ids.get(k), 'aniq', k);
  }
  for (const n of cand.names || []) {
    const k = platform + ':' + foldName(n);
    if (idx.names.has(k)) push(idx.names.get(k), 'ehtimoliy', k);
  }
  return out;
}

if (typeof module !== 'undefined') module.exports = { foldName, idFromUrl, buildRestrictedIndex, matchRestricted, platformOf };
