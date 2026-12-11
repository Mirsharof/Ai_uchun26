// Kunlik ma'lumotdan mavzularni ajratish va ilmiy manbalarni topish
const STOP = new Set(`the a an and or of to in on for with is are was were be by at from as that this it its you your we our they their i me my
not no but if so can will just how what why when who which more most about into over than then them also all any new one two up out do does
video videos watch youtube instagram reddit tiktok facebook twitter linkedin post posts reels photo photos comments comment like likes share
http https www com org net html page home login sign official channel subscribe views ago min sec hours day days kanal muallif ilova канал автор author shorts
va bilan uchun bu u ham yoki lekin esa emas edi bor yo'q qanday nima nega qachon kim qaysi bo'lib bo'ladi bo'lgan haqida orqali kabi siz biz ular men
и в во не что он на я с со как а то все она так его но да ты к у же вы за бы по только ее мне было вот от меня еще нет о из ему теперь когда
даже ну вдруг ли если уже или ни быть был него до вас нибудь опять уж вам ведь там потом себя ничего ей может они тут где есть надо ней для мы тебя их чем была сам`.split(/\s+/));

function tokens(s) {
  return (s.toLowerCase().match(/[\p{L}][\p{L}\p{N}'’-]{2,}/gu) || []).filter(w => !STOP.has(w) && !/^\d+$/.test(w));
}

function rankPages(day) {
  return Object.values(day.pages)
    .map(p => ({ ...p, score: score(p) }))
    .filter(p => p.score >= 1)
    .sort((a, b) => b.score - a.score);
}

// Kalitsiz rejim: so'z chastotasi (diqqat bahosi bilan vaznlangan)
function localTopics(pages, max = 5) {
  const df = new Map(), wt = new Map(), docs = pages.map(p => {
    const strong = tokens(`${p.title} ${p.desc} ${p.comments.join(' ')}`);
    const weak = tokens(p.text).slice(0, 150);
    const set = new Set([...strong, ...weak]);
    set.forEach(w => df.set(w, (df.get(w) || 0) + 1));
    strong.forEach(w => wt.set(w, (wt.get(w) || 0) + p.score * 1.0));
    weak.forEach(w => wt.set(w, (wt.get(w) || 0) + p.score * 0.15));
    return set;
  });
  const ranked = [...wt.entries()].filter(([w]) => w.length > 3).sort((a, b) => b[1] - a[1]);
  const topics = [], used = new Set();
  for (const [w, s] of ranked) {
    if (topics.length >= max) break;
    if (used.has(w)) continue;
    const idx = docs.map((d, i) => d.has(w) ? i : -1).filter(i => i >= 0);
    // Sahifalari avvalgi mavzu bilan deyarli bir xil bo'lsa, bu o'sha mavzuning o'zi
    const dup = topics.find(t => idx.filter(i => t._idx.includes(i)).length >= Math.max(1, idx.length * 0.7));
    if (dup) { used.add(w); if (dup.keywords.length < 6) dup.keywords.push(w); continue; }
    // Shu sahifalarda birga uchraydigan eng kuchli so'zlar
    const co = new Map();
    idx.forEach(i => docs[i].forEach(x => { if (x !== w && !used.has(x) && wt.has(x)) co.set(x, (co.get(x) || 0) + wt.get(x)); }));
    const kw = [w, ...[...co.entries()].sort((a, b) => b[1] - a[1]).slice(0, 3).map(e => e[0])];
    kw.forEach(x => used.add(x));
    topics.push({
      topic: kw.slice(0, 2).join(', '),
      summary: `${idx.length} ta sahifada uchragan mavzu.`,
      query_en: kw.slice(0, 3).join(' '),
      keywords: kw,
      pages: idx.map(i => pages[i].url), _idx: idx,
      score: Math.round(s)
    });
  }
  topics.forEach(t => delete t._idx);
  return topics;
}

// Claude orqali mavzu ajratish (sozlamalarda API kaliti bo'lsa)
async function claudeTopics(pages, settings) {
  const items = pages.slice(0, 40).map((p, i) => ({
    i, title: p.title, domain: p.domain, desc: p.desc.slice(0, 250), text: p.text.slice(0, 300),
    minutes: Math.round(p.seconds / 60), likes: p.likes, saves: p.saves, comments: p.comments.slice(0, 3)
  }));
  const prompt = `Quyida foydalanuvchining bugun eng ko'p diqqat qaratgan sahifalari (diqqat bahosi bo'yicha tartiblangan) berilgan.
Like, saqlash va izohlar vaqtdan ko'ra kuchliroq qiziqish belgisi. Reklama, navigatsiya va tasodifiy sahifalarni e'tiborsiz qoldir.
Eng muhim 3-5 ta bilim mavzusini ajrat. Faqat JSON qaytar:
{"topics":[{"topic":"o'zbekcha qisqa nom","summary":"o'zbekcha 2-3 gap: foydalanuvchi nimani o'rgandi/qiziqdi","query_en":"ingliz tilida ilmiy maqola qidiruv so'rovi","keywords":["..."],"page_indexes":[0,3]}]}

Sahifalar:
${JSON.stringify(items)}`;
  const r = await fetch('https://api.anthropic.com/v1/messages', {
    method: 'POST',
    headers: {
      'content-type': 'application/json', 'x-api-key': settings.apiKey,
      'anthropic-version': '2023-06-01', 'anthropic-dangerous-direct-browser-access': 'true'
    },
    body: JSON.stringify({ model: settings.model, max_tokens: 2000, messages: [{ role: 'user', content: prompt }] })
  });
  if (!r.ok) throw new Error(`Claude API: ${r.status} ${(await r.text()).slice(0, 200)}`);
  const data = await r.json();
  const txt = data.content.filter(c => c.type === 'text').map(c => c.text).join('');
  const json = JSON.parse(txt.slice(txt.indexOf('{'), txt.lastIndexOf('}') + 1));
  return json.topics.map(t => {
    const ps = (t.page_indexes || []).map(i => pages[i]).filter(Boolean);
    return { ...t, pages: ps.map(p => p.url), score: Math.round(ps.reduce((a, p) => a + p.score, 0)) };
  });
}

// OpenAlex: bepul, kalitsiz ilmiy maqolalar bazasi
async function findSources(query, n = 5) {
  const u = new URL('https://api.openalex.org/works');
  u.searchParams.set('search', query);
  u.searchParams.set('per-page', n);
  u.searchParams.set('filter', 'has_doi:true');
  u.searchParams.set('select', 'id,display_name,publication_year,doi,cited_by_count,authorships,primary_location');
  const r = await fetch(u);
  if (!r.ok) return [];
  const { results } = await r.json();
  return results.map(w => ({
    title: w.display_name, year: w.publication_year, cited: w.cited_by_count,
    authors: w.authorships.slice(0, 3).map(a => a.author.display_name).join(', ') + (w.authorships.length > 3 ? ' va b.' : ''),
    venue: w.primary_location?.source?.display_name || '',
    url: w.doi || w.id
  }));
}

async function analyzeDay(day, settings, onStatus = () => {}) {
  const pages = rankPages(day).filter(p => !p.restricted && p.kind !== 'app');
  if (!pages.length) return { topics: [], pages };
  let topics, engine = 'lokal';
  if (settings.apiKey) {
    try { onStatus('Claude mavzularni ajratmoqda…'); topics = await claudeTopics(pages, settings); engine = 'Claude'; }
    catch (e) { onStatus('Claude xatosi, lokal tahlilga o\'tildi: ' + e.message); }
  }
  topics ||= localTopics(pages);
  for (const t of topics) {
    onStatus(`Ilmiy manbalar qidirilmoqda: ${t.topic}`);
    t.sources = await findSources(t.query_en).catch(() => []);
  }
  return { topics, pages, engine };
}
