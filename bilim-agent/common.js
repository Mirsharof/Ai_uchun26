// Umumiy yordamchilar: background, popup, review, knowledge va options sahifalarida ishlatiladi.
const DEFAULTS = {
  enabled: true,
  remindAt: '21:00',
  excluded: ['mail.google.com', 'web.telegram.org', 'web.whatsapp.com', 'accounts.google.com'],
  apiKey: '',
  model: 'claude-haiku-5-5',
  listUrl: 'https://raw.githubusercontent.com/Mirsharof/ai_uchun26/claude/bilim-agent/bilim-agent/restricted.json'
};

const SOCIAL = ['youtube.com', 'instagram.com', 'x.com', 'twitter.com', 'facebook.com', 'tiktok.com',
  'reddit.com', 'linkedin.com', 'threads.net', 'vk.com'];

function dayKey(d = new Date()) {
  const z = n => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${z(d.getMonth() + 1)}-${z(d.getDate())}`;
}

async function getSettings() {
  const { settings } = await chrome.storage.local.get('settings');
  return { ...DEFAULTS, ...settings };
}

function normUrl(u) {
  try {
    const x = new URL(u);
    x.hash = '';
    ['utm_source', 'utm_medium', 'utm_campaign', 'utm_content', 'fbclid', 'gclid', 'si', 'igsh', 'feature']
      .forEach(k => x.searchParams.delete(k));
    return x.toString();
  } catch { return u; }
}

function hostOf(u) {
  try { return new URL(u).hostname.replace(/^www\./, ''); } catch { return ''; }
}

function matchesDomain(host, list) {
  return list.some(d => host === d || host.endsWith('.' + d));
}

async function getDay(k = dayKey()) {
  const key = 'day:' + k;
  return (await chrome.storage.local.get(key))[key] || { pages: {}, downloads: [], events: [], confirmed: false };
}

async function saveDay(day, k = dayKey()) {
  await chrome.storage.local.set({ ['day:' + k]: day });
}

async function updatePage(url, fn, meta = {}) {
  const day = await getDay();
  const p = day.pages[url] ||= {
    url, domain: hostOf(url), title: '', desc: '', text: '',
    seconds: 0, likes: 0, saves: 0, comments: [], first: Date.now()
  };
  for (const [k, v] of Object.entries(meta)) if (v) p[k] = String(v).slice(0, k === 'text' ? 1500 : 400);
  if (fn) fn(p, day);
  await saveDay(day);
}

// Diqqat bahosi: vaqt (30 soniya = 1 ball, maks. 20), like +3, saqlash +5, izoh +8
function score(p) {
  return Math.min(p.seconds / 30, 20) + p.likes * 3 + p.saves * 5 + (p.comments?.length || 0) * 8;
}

function fmtTime(sec) {
  const h = Math.floor(sec / 3600), m = Math.round((sec % 3600) / 60);
  return h ? `${h} soat ${m} daq` : `${m} daq`;
}

function esc(s) {
  return String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
