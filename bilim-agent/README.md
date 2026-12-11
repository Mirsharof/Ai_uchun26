# Bilim Agenti (Chrome kengaytmasi, MVP)

Kun davomida brauzerda nimaga diqqat qaratganingizni yig'adi: saytlarda o'tgan vaqt, ijtimoiy tarmoqlardagi like, saqlash va izohlar, yuklangan fayllar.
Kun oxirida tasdiqlashingizni so'raydi. Tasdiqlangan eng muhim mavzular ilmiy manbalar (OpenAlex) bilan birga bilim bazasiga yoziladi.

## O'rnatish
1. Chrome'da `chrome://extensions` sahifasini oching va **Developer mode** ni yoqing.
2. **Load unpacked** tugmasini bosib, shu `bilim-agent` papkasini tanlang.
3. (Ixtiyoriy) Sozlamalarga Anthropic API kalitini kiriting. Shunda mavzularni Claude ajratadi va o'zbekcha xulosa yozadi.

## Qanday ishlaydi
- **Vaqt:** faqat faol oyna va faol tabdagi vaqt hisoblanadi. 90 soniya harakatsizlikdan keyin hisob to'xtaydi.
- **Ijtimoiy tarmoqlar** (YouTube, Instagram, X, Facebook, TikTok, Reddit, LinkedIn, Threads, VK): like, saqlash va yozilgan izoh, post matni bilan birga yoziladi.
- **Diqqat bahosi:** har 30 soniya 1 ball (sahifa uchun eng ko'pi 20), like +3, saqlash +5, izoh +8.
- **Kun oxirida** (standart vaqt 21:00) bildirishnoma chiqadi. "Kun tahlili" sahifasida "Tahlil qilish", keyin "Tasdiqlash" bosiladi.
- **Bilim bazasida** qidirish, takrorlanuvchi mavzular va Markdown yoki JSON eksporti bor.

## Taqiqlangan manbalar nazorati
Ochilgan sahifa yoki kanal O'zbekiston Respublikasi Oliy sudi ro'yxati (sud.uz, `restricted.json`, 2026-yil 3-noyabr holati, 2055 ta yozuv) bilan solishtiriladi.
- **Aniq moslik:** havola, domen yoki @handle mos keladi. **Ehtimoliy moslik:** faqat kanal nomi mos keladi, xato bo'lishi mumkin.
- Ro'yxatdagi manba ochilsa, ogohlantirish chiqadi. A'zolik aniqlansa (Join, Subscribe yoki Follow bosilgan), "A'zolikdan chiqdim" bosilmaguncha **har soatda jiddiy signal** chiqadi.
- Bunday sahifalar bilim bazasiga va ilmiy tahlilga kiritilmaydi.
- Ro'yxat kuniga ikki marta GitHub'dan yangilanadi. Yangi PDF chiqqanda: `python3 tools/parse_restricted.py yangi.pdf bilim-agent/restricted.json`.

## Maxfiylik
Barcha ma'lumot faqat brauzerning o'zida (`chrome.storage.local`) saqlanadi. Tashqariga faqat ikki so'rov ketadi: OpenAlex'ga mavzu nomi, Claude'ga esa (kalit kiritilgan bo'lsa) eng muhim 40 ta sahifaning sarlavhasi va qisqa matni.
Tasdiqlashdan keyin sahifalarning xom matni o'chiriladi. Pochta, Telegram va WhatsApp standart holatda kuzatilmaydi.

## Fayllar
`background.js` (vaqt va hodisalar), `content.js` (sahifa matni, like/saqlash/izoh), `analysis.js` (mavzu va manbalar),
`review.*` (kun tahlili), `knowledge.*` (bilim bazasi), `options.*` (sozlamalar), `popup.*`.
