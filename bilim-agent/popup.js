(async () => {
  const day = await getDay();
  const pages = Object.values(day.pages);
  const s = await getSettings();
  document.getElementById('time').textContent = fmtTime(pages.reduce((a, p) => a + p.seconds, 0));
  document.getElementById('acts').textContent = pages.reduce((a, p) => a + p.likes + p.saves + p.comments.length, 0);
  const top = pages.sort((a, b) => score(b) - score(a))[0];
  document.getElementById('top').textContent = top ? `Eng ko'p diqqat: ${top.title || top.domain}` : "Hali ma'lumot yo'q.";
  document.getElementById('state').textContent = day.confirmed ? '· bugun tasdiqlangan' : '';
  const t = document.getElementById('toggle');
  t.textContent = s.enabled ? 'Pauza' : 'Davom ettirish';
  t.onclick = async () => {
    await chrome.storage.local.set({ settings: { ...s, enabled: !s.enabled } });
    window.close();
  };
  document.querySelectorAll('[data-go]').forEach(b => b.onclick = () => chrome.tabs.create({ url: b.dataset.go }));
})();
