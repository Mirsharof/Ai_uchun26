(() => {
  const send = m => { try { chrome.runtime.sendMessage(m); } catch { /* kengaytma qayta yuklangan */ } };
  const clean = s => (s || '').replace(/\s+/g, ' ').trim();
  const meta = n => document.querySelector(`meta[name="${n}"],meta[property="${n}"]`)?.content || '';
  const host = location.hostname.replace(/^www\./, '');
  const SOCIAL = ['youtube.com', 'instagram.com', 'x.com', 'twitter.com', 'facebook.com', 'tiktok.com',
    'reddit.com', 'linkedin.com', 'threads.net', 'vk.com'];
  const isSocial = SOCIAL.some(d => host === d || host.endsWith('.' + d));

  // 1) Sahifa haqida ma'lumot (SPA'larda URL o'zgarganda ham)
  function report() {
    const main = document.querySelector('article, main, [role=main]') || document.body;
    send({
      type: 'page', url: location.href, title: document.title,
      desc: meta('description') || meta('og:description'),
      text: clean(main?.innerText).slice(0, 1500)
    });
  }
  let last = location.href;
  setTimeout(report, 2500);
  setInterval(() => { if (location.href !== last) { last = location.href; setTimeout(report, 2500); } }, 1000);

  if (!isSocial) return;

  // 2) Ijtimoiy tarmoqlarda like, saqlash va izohlarni aniqlash
  const LIKE = /(^|\b)(like|нравится|yoqdi|layk|upvote|love)(\b|$)/i;
  const NOT_LIKE = /(unlike|dislike|liked|не нравится|remove|undo)/i;
  const SAVE = /(save|bookmark|сохран|закладк|saqla|watch later|add to playlist)/i;
  const NOT_SAVE = /(unsave|remove|saved|удалить)/i;
  const SUBMIT = /^(post|reply|comment|send|publish|отправить|ответить|опубликовать|yuborish|javob|joylash)/i;

  const labelOf = el => clean([
    el.getAttribute('aria-label'), el.getAttribute('title'), el.getAttribute('data-testid'),
    el.querySelector('svg[aria-label]')?.getAttribute('aria-label'), el.innerText?.slice(0, 40)
  ].filter(Boolean).join(' ')).slice(0, 120);

  const contextOf = el => {
    const c = el.closest('article,[role=article],[data-testid=tweet],shreddit-post,ytd-reel-video-renderer,ytd-comment-thread-renderer,ytd-watch-metadata');
    return clean((c || document.querySelector('h1') || document.body).innerText || document.title).slice(0, 600);
  };

  const action = (kind, el, text) =>
    send({ type: 'action', kind, url: location.href, title: document.title, snippet: contextOf(el), text });

  let editable = null, draft = '';
  document.addEventListener('input', e => {
    const t = e.target.closest?.('textarea, [contenteditable=""], [contenteditable=true]');
    if (!t || t.matches('[type=search],[role=searchbox],[role=combobox]')) return;
    editable = t; draft = clean(t.value ?? t.innerText);
  }, true);

  const commitComment = el => {
    if (draft.length > 2) { action('comment', editable || el, draft); draft = ''; }
  };

  document.addEventListener('keydown', e => {
    if (e.key === 'Enter' && !e.shiftKey && editable && e.target.closest?.('textarea,[contenteditable]') === editable) {
      commitComment(editable);
    }
  }, true);

  document.addEventListener('click', e => {
    const b = e.target.closest?.('button,[role=button],a[aria-label]');
    if (!b) return;
    const label = labelOf(b);
    const pressed = b.getAttribute('aria-pressed') === 'true';
    if (SUBMIT.test(label) && draft) return commitComment(b);
    if (!pressed && LIKE.test(label) && !NOT_LIKE.test(label)) return action('like', b);
    if (!pressed && SAVE.test(label) && !NOT_SAVE.test(label)) return action('save', b);
  }, true);
})();
