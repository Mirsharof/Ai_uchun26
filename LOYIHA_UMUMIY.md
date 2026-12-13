# Loyiha: Bilim Agenti + Himoyachi + Parollar seyfi

> To'liq konsepsiya: [KONSEPSIYA.md](KONSEPSIYA.md)

Bitta loyihada uchta qism bor. Barcha shaxsiy ma'lumotlar faqat sizning qurilmangizda saqlanadi.

| Qism | Qayerda ishlaydi | Papka |
|------|------------------|-------|
| **Bilim Agenti**: diqqat tahlili va bilim bazasi | Chrome kengaytmasi va Android ilova | `bilim-agent/`, `bilim-agent-android/` |
| **Taqiqlangan manbalar nazorati** | Kengaytma va Android ilova | `bilim-agent/restricted.*`, `tools/parse_restricted.py` |
| **Parollar seyfi**: telefon paroli bilan ochiladi | Android ilova | `bilim-agent-android/.../Vault.kt`, `web/vault.*` |
| **Himoyachi**: papkadagi fayllar qo'riqchisi | Windows 10/11 | `himoyachi/` |

## 1. Bilim Agenti
- Saytlarda va ilovalarda o'tgan vaqtni, like, saqlash va izohlarni, yuklangan fayllarni kuzatadi.
- Kun oxirida tasdiqlash so'raydi. Eng ko'p diqqat qaratilgan mavzular ilmiy manbalar (OpenAlex) bilan bilim bazasiga yoziladi.

## 2. Taqiqlangan manbalar nazorati
- Ochilgan kanal va saytlar O'zbekiston Oliy sudi ro'yxati (sud.uz) bilan solishtiriladi.
- Ro'yxatdagi manba ochilsa, ogohlantirish chiqadi.
- A'zolik aniqlansa, "A'zolikdan chiqdim" bosilmaguncha har soatda jiddiy signal chiqadi.

## 3. Parollar seyfi (Android)
- Login va parollar **AES-256-GCM** bilan shifrlangan `vault.enc` faylida saqlanadi. Shifr kaliti **Android Keystore** ichida turadi va undan tashqariga chiqmaydi.
- Seyfni ochish uchun **telefonning asosiy paroli** (PIN, chizma, parol) yoki barmoq izi so'raladi. Ekran qulfi o'rnatilmagan telefonda seyf ishlamaydi.
- 2 daqiqa harakatsizlikdan keyin yoki ilovadan chiqilganda seyf avtomatik qulflanadi.
- Seyf ochiq paytida skrinshot olish va "oxirgi ilovalar" oynasida ko'rinish bloklanadi.
- Nusxalangan parol 45 soniyadan keyin buferdan o'chiriladi.
- **Himoyachi g'oyalari seyfda ham ishlaydi:**
  - jurnal: jami kirishlar, ruxsat berilganlar va hujum yoki urinishlar soni, oxirgi hodisalar ro'yxati;
  - saytga o'tishdan oldin ruxsat so'raladi;
  - 60 soniyada 10 tadan ortiq parol ochilsa, bu ommaviy urinish hisoblanadi: seyf qulflanadi va hujum deb yoziladi;
  - barmoq izi mos kelmasa yoki ko'p xato urinish bilan bloklansa, bu ham hujum deb sanaladi.
- Chrome, Google Password Manager, Firefox yoki Bitwarden'dan eksport qilingan CSV faylni import qilish mumkin. Importdan keyin asl CSV faylni o'chiring, chunki u shifrlanmagan.
- **Diqqat:** telefon qulfini o'chirsangiz, Android seyf kalitini yo'q qiladi va eski seyfni ochib bo'lmay qoladi. Muhim parollarning zaxira nusxasini alohida saqlang.

## 4. Himoyachi (Windows)
- Tanlangan papka uchun Windows'ning fayl auditini yoqadi. Har bir faylni qaysi dastur ochgani, o'zgartirgani yoki o'chirgani ko'rinadi.
- Notanish dastur papkaga kirsa, ruxsat so'raydi: doimiy ruxsat, bloklash yoki faqat shu safar.
- Panelda jami kirishlar, ruxsat berilganlar, hujumlar va to'xtatilgan dasturlar soni turadi. Bitta dastur 10 soniyada 50 dan ortiq faylni o'zgartirsa, bu shifrlovchi virus belgisi deb hisoblanadi.
- Batafsil: `himoyachi/QOLLANMA.md`.
- Androidda bunday kuzatuv imkonsiz: tizim boshqa ilovalarning fayllarga kirishini ko'rsatmaydi. Shuning uchun telefonda bu vazifani Parollar seyfining jurnali bajaradi.
