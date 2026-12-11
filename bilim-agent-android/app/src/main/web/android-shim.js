// Android ilovasi uchun: chrome.storage o'rniga ilovaning ko'prigi (window.Android) ishlatiladi
(() => {
  const A = window.Android;
  if (!A) return;
  const ok = v => Promise.resolve(v);
  window.chrome = {
    storage: {
      local: {
        get: k => ok(JSON.parse(A.get(JSON.stringify(k === undefined ? null : k)))),
        set: o => ok(A.set(JSON.stringify(o))),
        remove: k => ok(A.remove(JSON.stringify(k)))
      }
    }
  };
  window.__saveFile = (name, text) => A.saveFile(name, text);

  // Ilovalar vaqti va yuklamalarni yangilash (sahifa skriptlaridan oldin)
  try { A.refresh(); } catch (e) { console.warn(e); }

  // Taqiqlangan manbalar ro'yxatini kuniga bir marta yangilash
  (async () => {
    try {
      const { listCheckedAt = 0 } = await chrome.storage.local.get('listCheckedAt');
      if (Date.now() - listCheckedAt < 86400000) return;
      const { settings = {} } = await chrome.storage.local.get('settings');
      const url = settings.listUrl || 'https://raw.githubusercontent.com/Mirsharof/ai_uchun26/claude/bilim-agent/bilim-agent/restricted.json';
      const list = await (await fetch(url, { cache: 'no-store' })).json();
      if (Array.isArray(list.items) && list.items.length > 100) await chrome.storage.local.set({ restricted: list });
      await chrome.storage.local.set({ listCheckedAt: Date.now() });
    } catch (e) { console.warn(e); }
  })();

  const perms = st => { const o = JSON.parse(st); return [o.usage, o.a11y, o.notif].join(); };
  let last = A.status();
  window.__onResume = () => { if (perms(A.status()) !== perms(last)) location.reload(); };
  window.__pickFile = cb => A.pickFile(cb);

  document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('nav a[href="options.html"]').forEach(a => a.textContent = 'Sozlamalar');
    const nav = document.querySelector('nav');
    if (nav && !nav.querySelector('a[href="vault.html"]') && !/vault/.test(location.pathname)) {
      const a = document.createElement('a'); a.href = 'vault.html'; a.textContent = '🔐 Seyf'; nav.appendChild(a);
    }
    const s = JSON.parse(last);
    const wrap = document.querySelector('.wrap');
    if (!wrap || !/review/.test(location.pathname)) return;
    const items = [];
    if (!s.usage) items.push(['Ilovalardan foydalanish vaqti', 'openUsage',
      "Qaysi ilovada qancha vaqt o'tganini bilish uchun. Ro'yxatdan «Bilim Agenti» ni topib, ruxsat bering."]);
    if (!s.a11y) items.push(['Maxsus imkoniyatlar (Accessibility)', 'openA11y',
      "Ijtimoiy tarmoqlardagi postlar, like, saqlash va izohlarni yozib olish uchun. «O'rnatilgan ilovalar» bo'limida «Bilim Agenti» ni yoqing. " +
      "Agar «Cheklangan sozlama» degan xabar chiqsa: Ilova haqida → ⋮ → «Cheklangan sozlamalarga ruxsat berish», keyin qayta urinib ko'ring."]);
    if (!s.notif) items.push(["Ko'rilgan video va audio (bildirishnomalarga kirish)", 'openNotif',
      "YouTube va boshqa pleyerlarda qaysi video ko'rilganini (nomi, kanali, vaqti) bilish uchun. Ro'yxatdan «Bilim Agenti» ni yoqing. Bildirishnomalar matni o'qilmaydi."]);
    if (s.a11y) {
      const st = s.a11yStat || {};
      const info = document.createElement('p');
      info.className = 'small muted';
      info.style.margin = '0 0 12px';
      info.innerHTML = st.t
        ? `✅ Maxsus imkoniyat xizmati ishlayapti: oxirgi faollik ${new Date(st.t).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })} (${esc(st.pkg)}), saqlangan postlar: ${st.saved || 0}`
        : "⚠️ Maxsus imkoniyat xizmati yoqilgan, lekin hali ishlamadi. Instagram yoki YouTube'ni ochib ko'ring. Agar bu xabar qolsa, xizmatni o'chirib qayta yoqing yoki telefonni qayta ishga tushiring.";
      wrap.insertBefore(info, wrap.children[1]);
    }
    if (!items.length) return;
    const box = document.createElement('div');
    box.className = 'card';
    box.innerHTML = '<h2>Ruxsatlar kerak</h2>' + items.map(([t, f, d]) =>
      `<p><b>${t}</b><br><span class="small muted">${d}</span><br><button class="primary" data-f="${f}">Ruxsat berish</button></p>`).join('') +
      (!s.a11y ? '<button data-f="openAppInfo">Ilova haqida</button>' : '');
    box.querySelectorAll('button').forEach(b => b.onclick = () => A[b.dataset.f]());
    wrap.insertBefore(box, wrap.children[1]);
  });
})();
