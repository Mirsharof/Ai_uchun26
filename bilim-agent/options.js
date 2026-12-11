const $ = id => document.getElementById(id);

getSettings().then(s => {
  $('enabled').checked = s.enabled;
  $('remindAt').value = s.remindAt;
  $('excluded').value = s.excluded.join('\n');
  $('apiKey').value = s.apiKey;
  $('model').value = s.model;
});

$('save').onclick = async () => {
  await chrome.storage.local.set({ settings: {
    enabled: $('enabled').checked,
    remindAt: $('remindAt').value || '21:00',
    excluded: $('excluded').value.split('\n').map(x => x.trim().replace(/^https?:\/\/|\/.*$/g, '').replace(/^www\./, '')).filter(Boolean),
    apiKey: $('apiKey').value.trim(),
    model: $('model').value
  } });
  $('msg').textContent = 'Saqlandi ✓';
  setTimeout(() => $('msg').textContent = '', 2000);
};

$('wipe').onclick = async () => {
  if (!confirm("Barcha kunlik ma'lumot va bilim bazasi o'chiriladi. Davom etasizmi?")) return;
  const all = await chrome.storage.local.get(null);
  await chrome.storage.local.remove(Object.keys(all).filter(k => k !== 'settings'));
  $('msg').textContent = "O'chirildi";
};
