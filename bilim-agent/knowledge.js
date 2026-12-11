let KB = [];

function render() {
  const q = document.getElementById('q').value.toLowerCase().trim();
  const match = t => !q || JSON.stringify([t.topic, t.summary, t.keywords, t.sources.map(s => s.title)]).toLowerCase().includes(q);
  const html = KB.map(e => {
    const ts = e.topics.filter(match);
    if (!ts.length) return '';
    return `<div class="card" id="${e.day}"><h2>${e.day} <span class="tag">${fmtTime(e.totalSeconds)}</span><span class="tag">${e.engine}</span></h2>
      ${ts.map(t => `<div class="topic"><h3>${esc(t.topic)} <span class="tag">ball: ${t.score}</span></h3>
        <div>${esc(t.summary)}</div>
        <div class="small" style="margin-top:4px">${t.keywords.map(k => `<span class="tag">${esc(k)}</span>`).join('')}</div>
        <details style="margin-top:6px"><summary class="small muted">Manba sahifalar (${t.pages.length})</summary>
          <ul class="small">${t.pages.map(p => `<li><a href="${esc(p.url)}" target="_blank">${esc(p.title || p.url)}</a> · ${p.minutes} daq
          ${p.comments.length ? `<br><i>Izohingiz: ${esc(p.comments.join(' | '))}</i>` : ''}</li>`).join('')}</ul></details>
        <div class="small muted" style="margin-top:6px">Ilmiy asoslar:</div>
        <ol>${t.sources.map(s => `<li><a href="${esc(s.url)}" target="_blank">${esc(s.title)}</a>
          <span class="small muted">— ${esc(s.authors)} (${s.year ?? '?'}) · iqtiboslar: ${s.cited}</span></li>`).join('') || '<li class="muted">—</li>'}</ol>
      </div>`).join('')}</div>`;
  }).join('');
  document.getElementById('list').innerHTML = html || '<div class="card muted">Hali tasdiqlangan kun yo\'q. Kun oxirida "Kun tahlili" sahifasida tasdiqlang.</div>';
}

function cloud() {
  const c = {};
  KB.forEach(e => e.topics.forEach(t => t.keywords.slice(0, 3).forEach(k => c[k] = (c[k] || 0) + t.score)));
  const top = Object.entries(c).sort((a, b) => b[1] - a[1]).slice(0, 25);
  if (top.length) document.getElementById('cloud').innerHTML = top.map(([k, v]) =>
    `<span class="tag" style="font-size:${Math.min(11 + v / 10, 20)}px;cursor:pointer" data-k="${esc(k)}">${esc(k)}</span>`).join(' ');
  document.querySelectorAll('[data-k]').forEach(el => el.onclick = () => { document.getElementById('q').value = el.dataset.k; render(); });
}

function download(name, text, type) {
  if (window.__saveFile) return window.__saveFile(name, text);
  const a = document.createElement('a');
  a.href = URL.createObjectURL(new Blob([text], { type }));
  a.download = name; a.click();
}

function toMarkdown() {
  return '# Bilim bazasi\n\n' + KB.map(e => `## ${e.day}\n\n` + e.topics.map(t =>
    `### ${t.topic}\n\n${t.summary}\n\nKalit so'zlar: ${t.keywords.join(', ')}\n\n**Ilmiy asoslar:**\n\n` +
    t.sources.map((s, i) => `${i + 1}. ${s.authors} (${s.year}). *${s.title}*. ${s.venue}. ${s.url}`).join('\n') +
    '\n\n**Manba sahifalar:**\n\n' + t.pages.map(p => `- [${p.title || p.url}](${p.url})`).join('\n')
  ).join('\n\n')).join('\n\n');
}

document.getElementById('q').oninput = render;
document.getElementById('json').onclick = () => download('bilim-bazasi.json', JSON.stringify(KB, null, 2), 'application/json');
document.getElementById('md').onclick = () => download('bilim-bazasi.md', toMarkdown(), 'text/markdown');

chrome.storage.local.get('kb').then(({ kb = [] }) => {
  KB = kb; render(); cloud();
  if (location.hash) document.getElementById(location.hash.slice(1))?.scrollIntoView();
});
