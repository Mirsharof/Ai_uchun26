# Bilim Agenti — Android ilova

Kengaytmaning Android versiyasi. Tahlil, bilim bazasi va sozlamalar sahifalari kengaytma bilan umumiy (`../bilim-agent`): Gradle ularni yig'ish paytida ilova ichiga ko'chiradi.

## APK
APK'ni GitHub Actions yig'adi (`.github/workflows/bilim-agent-apk.yml`): `claude/bilim-agent` branchiga har push'da yangi APK repoda **Releases** bo'limiga chiqadi.
Mahalliy yig'ish: Android SDK o'rnatilgan holda `gradle assembleDebug` (shu papkada).

## O'rnatgandan keyin beriladigan ruxsatlar
1. **Ilovalardan foydalanish vaqti** (Usage access): har bir ilovada o'tgan vaqt.
2. **Maxsus imkoniyatlar** (Accessibility): ijtimoiy tarmoqlardagi postlar, like, saqlash, izohlar va taqiqlangan manbalar tekshiruvi.
   Android 13+ da avval: *Sozlamalar → Ilovalar → Bilim Agenti → ⋮ → Cheklangan sozlamalarga ruxsat berish*.
3. **Bildirishnomalar**: kun oxiridagi tasdiqlash va ogohlantirishlar.

## Nima kuzatiladi
- Instagram, Threads, TikTok, YouTube, X, Facebook, Reddit, LinkedIn, VK, OK va Chrome'da ekrandagi post, unda o'tgan vaqt, like, saqlash va izohlar.
- Telegram'da **faqat** ochilgan kanal yoki guruh nomi taqiqlangan manbalar ro'yxati bilan solishtiriladi. Yozishmalar o'qilmaydi va saqlanmaydi.
- Bugun yuklangan fayllar (Android ruxsat bergan doirada).

## Parollar seyfi
"🔐 Seyf" bo'limi login va parollarni shifrlangan faylda saqlaydi. Uni ochish uchun telefonning asosiy paroli (PIN, chizma, parol) yoki barmoq izi so'raladi.
Shifrlash AES-256-GCM, kalit Android Keystore'da. Seyf o'zi qulflanadi, ochiq paytida skrinshot bloklanadi. Himoya jurnalida kirishlar, ruxsatlar va hujumlar yoziladi.
Batafsil: `../LOYIHA_UMUMIY.md`.

## Taqiqlangan manbalar nazorati
Ro'yxat: O'zbekiston Respublikasi Oliy sudi ro'yxati (sud.uz, `../bilim-agent/restricted.json`).
- Ro'yxatdagi kanal yoki sahifa ochilsa, ogohlantirish chiqadi.
- A'zolik aniqlansa (Join, Subscribe, Follow bosilgan yoki "Subscribed", "Mute" kabi holat ko'rinsa), **har soatda jiddiy signal** chiqadi. Signal "A'zolikdan chiqdim" bosilmaguncha takrorlanadi.
- Ro'yxat kuniga bir marta GitHub'dan yangilanadi. Yangi PDF chiqqanda: `python3 tools/parse_restricted.py yangi.pdf bilim-agent/restricted.json`.
