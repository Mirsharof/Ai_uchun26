importScripts('common.js');

// Barcha yozuvlar ketma-ket bajariladi (storage poygasining oldini olish uchun)
let queue = Promise.resolve();
const serial = fn => (queue = queue.then(fn, fn).catch(e => console.warn(e)));

async function getCur() { return (await chrome.storage.session.get('cur')).cur || null; }
async function setCur(c) { await chrome.storage.session.set({ cur: c }); }

// Faol sahifada o'tgan vaqtni yozib qo'yish
async function flush() {
  const c = await getCur();
  if (!c) return;
  const now = Date.now();
  const sec = Math.round((now - c.start) / 1000);
  if (c.day !== dayKey()) { await setCur({ ...c, start: now, day: dayKey() }); return; }
  if (sec > 0 && sec < 1800) await updatePage(c.url, p => { p.seconds += sec; }, { title: c.title });
  await setCur({ ...c, start: now });
}

async function refresh() {
  const s = await getSettings();
  const win = await chrome.windows.getLastFocused().catch(() => null);
  const idle = await chrome.idle.queryState(90);
  const [tab] = await chrome.tabs.query({ active: true, lastFocusedWindow: true });
  const ok = s.enabled && win?.focused && idle === 'active' && tab?.url && /^https?:/.test(tab.url)
    && !matchesDomain(hostOf(tab.url), s.excluded);
  const url = ok ? normUrl(tab.url) : null;
  const c = await getCur();
  if (c && c.url === url) return flush();
  await flush();
  await setCur(url ? { url, title: tab.title, start: Date.now(), day: dayKey() } : null);
}

const onChange = () => serial(refresh);
chrome.tabs.onActivated.addListener(onChange);
chrome.tabs.onUpdated.addListener((id, info, tab) => { if (tab.active && (info.url || info.status === 'complete')) onChange(); });
chrome.windows.onFocusChanged.addListener(onChange);
chrome.idle.onStateChanged.addListener(onChange);

// Kontent skriptdan keladigan xabarlar: sahifa ma'lumoti va harakatlar (like/saqlash/izoh)
chrome.runtime.onMessage.addListener((m, sender) => {
  if (!sender.tab || !m?.url) return;
  serial(async () => {
    const s = await getSettings();
    if (!s.enabled || matchesDomain(hostOf(m.url), s.excluded)) return;
    const url = normUrl(m.url);
    if (m.type === 'page') {
      await updatePage(url, null, { title: m.title, desc: m.desc, text: m.text });
    } else if (m.type === 'action') {
      await updatePage(url, (p, day) => {
        if (m.kind === 'like') p.likes++;
        if (m.kind === 'save') p.saves++;
        if (m.kind === 'comment') p.comments.push(String(m.text).slice(0, 500));
        if (m.snippet && m.snippet.length > p.desc.length) p.desc = m.snippet.slice(0, 400);
        day.events.push({ t: Date.now(), kind: m.kind, url, snippet: (m.snippet || '').slice(0, 300), text: (m.text || '').slice(0, 500) });
      }, { title: m.title });
    }
  });
});

// Yuklab olingan fayllar
chrome.downloads.onChanged.addListener(d => {
  if (!d.filename?.current) return;
  serial(async () => {
    const [item] = await chrome.downloads.search({ id: d.id });
    if (!item) return;
    const day = await getDay();
    day.downloads.push({
      t: Date.now(), name: item.filename.split(/[\\/]/).pop(), mime: item.mime,
      size: item.fileSize, url: item.finalUrl || item.url, from: item.referrer
    });
    await saveDay(day);
  });
});

// Kun oxiridagi eslatma
async function scheduleRemind() {
  const { remindAt } = await getSettings();
  const [h, m] = remindAt.split(':').map(Number);
  const when = new Date(); when.setHours(h, m, 0, 0);
  if (when <= new Date()) when.setDate(when.getDate() + 1);
  chrome.alarms.create('remind', { when: when.getTime(), periodInMinutes: 1440 });
}

chrome.alarms.onAlarm.addListener(async a => {
  if (a.name === 'tick') return serial(refresh);
  if (a.name === 'remind') {
    const day = await getDay();
    if (day.confirmed || !Object.keys(day.pages).length) return;
    chrome.notifications.create('remind', {
      type: 'basic', iconUrl: 'icons/icon128.png', title: 'Bilim Agenti',
      message: "Bugungi kun tahlili tayyor. Ko'rib chiqib tasdiqlaysizmi?", requireInteraction: true
    });
  }
});
chrome.notifications.onClicked.addListener(() => chrome.tabs.create({ url: 'review.html' }));

function init() {
  chrome.alarms.create('tick', { periodInMinutes: 1 });
  scheduleRemind();
}
chrome.runtime.onInstalled.addListener(init);
chrome.runtime.onStartup.addListener(init);
chrome.storage.onChanged.addListener(ch => { if (ch.settings) { scheduleRemind(); onChange(); } });
