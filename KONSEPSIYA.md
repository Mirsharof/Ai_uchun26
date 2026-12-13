# Bilim Agenti — loyiha konsepsiyasi

Dec 13, 2026

Bilim Agenti — foydalanuvchining kunlik raqamli faolligini uning roziligi bilan kuzatib, eng ko'p e'tibor qaratilgan mavzularni ilmiy manbalarga tayangan shaxsiy bilim bazasiga aylantiruvchi va shu bilan birga uni xavfli kontent hamda ma'lumot o'g'irlanishidan himoya qiluvchi agent.

## Muammo va maqsad

Inson kuniga soatlab video, post va maqolalarni ko'radi, lekin ulardan qolgan bilim tartibsiz va tez unutiladi. Ijtimoiy tarmoqlardagi ma'lumot ko'pincha ilmiy asosga ega emas, ayrim manbalar esa O'zbekistonda qonun bilan taqiqlangan.

Loyihaning maqsadlari:

1. Kun davomida qaysi mavzularga diqqat qaratilganini avtomatik aniqlash.
2. Har bir mavzuga ishonchli ilmiy maqolalarni topib, foydalanuvchi tasdiqlagan bilimni bazada saqlash.
3. Taqiqlangan manbalarga duch kelinganda ogohlantirish, a'zolik aniqlansa jiddiy signal berish.
4. Login va parollarni hamda muhim fayllarni ruxsatsiz kirishdan himoya qilish.

## Yechim g'oyasi va kunlik ish sikli

Agent kun davomida signallarni jim yig'adi, kun oxirida esa qarorni foydalanuvchiga qoldiradi: hech narsa uning tasdig'isiz bilim bazasiga yozilmaydi.

1. **Yig'ish (kun davomida).** Saytlarda va ilovalarda o'tgan vaqt, ko'rilgan video nomi va kanali, like, saqlash, izohlar, ulashilgan havolalar va yuklangan fayllar qayd etiladi.
2. **Tekshirish (darhol).** Har bir ochilgan kanal va sayt taqiqlangan manbalar ro'yxati bilan solishtiriladi; moslik bo'lsa — ogohlantirish.
3. **Baholash.** Har bir kontentga diqqat bahosi beriladi; ilovalar vaqti kontentdan alohida hisoblanadi.
4. **Tahlil (kun oxiri, standart 21:00).** Eng yuqori ball olgan kontentdan 3–5 ta mavzu ajratiladi va har biriga OpenAlex bazasidan ilmiy maqolalar topiladi.
5. **Tasdiqlash.** Foydalanuvchi keraksiz mavzularni olib tashlaydi va qolganlarini tasdiqlaydi.
6. **Saqlash.** Tasdiqlangan mavzular xulosa, kalit so'zlar va ilmiy manbalar bilan bilim bazasiga yoziladi; xom matn o'chiriladi.

## Asosiy funksiyalar

Loyiha to'rtta moduldan iborat; ular bitta ma'lumotlar omborini va bitta interfeysni bo'lishadi.

| Modul | Vazifasi | Platforma |
| --- | --- | --- |
| Bilim Agenti | Faollikni yig'ish, mavzularni ajratish, ilmiy manbalar bilan bilim bazasini to'ldirish | Chrome kengaytmasi, Android |
| Taqiqlangan manbalar nazorati | Ochilgan kanal va saytlarni Oliy sud ro'yxati (sud.uz, 2055 yozuv) bilan solishtirish; ko'rilganda ogohlantirish, a'zolikda har soatlik jiddiy signal | Chrome kengaytmasi, Android |
| Parollar seyfi | Login va parollarni shifrlangan faylda saqlash; telefonning asosiy paroli yoki barmoq izi bilan ochish | Android |
| Himoyachi | Papkadagi fayllarga qaysi dastur kirganini kuzatish, notanish dasturga ruxsat so'rash, hujumlarni sanash | Windows 10/11 |

Ma'lumot manbalari: brauzer tablari, Android ilovalardan foydalanish statistikasi, Accessibility xizmati (postlar, like, saqlash, izoh), media sessiyasi (YouTube va boshqa pleyerlarda ijro etilgan video nomi va kanali), "Ulashish" menyusi va Google Takeout'dan YouTube tarixi.

## Diqqat bahosi va tahlil usuli

Faol harakat passiv ko'rishdan kuchliroq qiziqish belgisi hisoblanadi, shuning uchun vaqt uchun ball 5 bilan cheklangan, harakatlar esa cheklanmagan.

| Signal | Ball |
| --- | --- |
| Ko'rish vaqti | har 12 soniya = 1 ball, sahifa uchun eng ko'pi 5 |
| Like | +3 |
| Saqlash yoki "Ulashish → Bilim Agenti" | +5 |
| Izoh yozish | +8 |

Kamida 1 ball olgan kontent tahlilga kiradi; ilovalar (Kamera, Soat va h.k.) va taqiqlangan manbalar tahlildan chiqariladi.

Mavzular ikki usulda ajratiladi:

- **Lokal usul (kalitsiz):** sarlavha, tavsif va izohlardagi so'zlar diqqat bahosi bilan vaznlanadi; bir xil sahifalarga tegishli so'zlar bitta mavzuga birlashtiriladi.
- **Claude bilan (API kaliti bo'lsa):** eng muhim 40 ta kontent yuboriladi, natijada o'zbekcha mavzu nomi, 2–3 gaplik xulosa va inglizcha ilmiy qidiruv so'rovi qaytadi.

Har bir mavzu uchun [OpenAlex](https://openalex.org) bazasidan DOI'ga ega 5 ta maqola olinadi: muallif, yil, jurnal va iqtiboslar soni bilan.

## Arxitektura va texnologiyalar

Ma'lumot oqimi bitta yo'nalishda boradi: **yig'ish → mahalliy saqlash → tahlil → tasdiqlash → bilim bazasi**. Taqiqlangan manbalar tekshiruvi esa yig'ish bosqichida darhol ishlaydi.

| Qatlam | Kompyuter (Chrome) | Telefon (Android) |
| --- | --- | --- |
| Yig'ish | Kontent skript (vaqt, like, saqlash, izoh), yuklamalar, faollik holati | Ilovalardan foydalanish statistikasi, Accessibility xizmati, media sessiyalari (YouTube va boshqalar), yuklamalar, "Ulashish" orqali havolalar |
| Saqlash | `chrome.storage.local` | Ichki JSON fayllar (Store), WebView uchun `chrome.storage` emulyatsiyasi |
| Tahlil | Mahalliy kalit so'zlar yoki Claude API; manbalar OpenAlex orqali | Aynan shu kod WebView ichida |
| Ogohlantirish | Bildirishnoma, har soatlik signal | AlarmManager, har soatlik DangerReceiver |
| Himoya | — | Parol seyfi: AES-256-GCM, Android Keystore, telefon qulfi yoki barmoq izi |
| Windows | Himoyachi (PowerShell): fayllarga kirishni nazorat qilish | — |

**Texnologiyalar:** JavaScript (Manifest V3), Kotlin (Android 8+), WebView, OpenAlex API, Claude API (ixtiyoriy), PowerShell. APK GitHub Actions orqali avtomatik yig'iladi va Releases bo'limiga joylanadi.

## Maxfiylik va xavfsizlik tamoyillari

Barcha shaxsiy ma'lumot faqat foydalanuvchining qurilmasida saqlanadi; tashqi serverga hech narsa avtomatik yuborilmaydi.

- **Rozilik:** har bir kuzatuv turi (foydalanish vaqti, Accessibility, media, bildirishnomalar) alohida ruxsat bilan yoqiladi va istalgan payt o'chiriladi; "Pauza" tugmasi bor.
- **Minimal yuborish:** tashqariga faqat mavzu nomi (OpenAlex) va, kalit kiritilgan bo'lsa, 40 ta sarlavha va qisqa matn (Claude) ketadi.
- **Yozishmalar o'qilmaydi:** pochta, Telegram Web va WhatsApp standart holatda kuzatilmaydi; Telegram ilovasida faqat ochilgan kanal nomi tekshiriladi.
- **Tasdiqdan keyin tozalash:** kun tasdiqlangach sahifalarning xom matni o'chiriladi.
- **Seyf:** AES-256-GCM, kalit Android Keystore'da; ochish faqat telefon paroli yoki barmoq izi bilan; 2 daqiqada avto-qulf, skrinshot taqiqi, bufer 45 soniyada tozalanadi; 60 soniyada 10 dan ortiq parol ochilsa — qulflash va "hujum" yozuvi.
- **Himoyachi:** Windows'ning o'z fayl auditi asosida ishlaydi; tizim dasturlari hech qachon to'xtatilmaydi.
- **Taqiqlangan manbalar:** nom bo'yicha moslik "ehtimoliy" deb belgilanadi va foydalanuvchi uni "Xato moslik" deb yopishi mumkin; ro'yxat har kuni yangilanadi.

## Cheklovlar va xavflar

| Cheklov / xavf | Ta'siri | Yechim yoki choralar |
| --- | --- | --- |
| Ijtimoiy tarmoqlar like va saqlanmalarni API orqali bermaydi | Ma'lumot tugma nomlari orqali olinadi; ilova yangilansa, aniqlash buzilishi mumkin | Bir necha tildagi nomlar, media sessiyasi, "Ulashish" va Takeout importi zaxira yo'l sifatida |
| iOS butun qurilmani kuzatishga ruxsat bermaydi | iPhone'da faqat brauzer kengaytmasi ishlaydi | Hozircha Android va kompyuter |
| Android boshqa ilovalarning fayllarga kirishini ko'rsatmaydi | Himoyachi telefonda ishlay olmaydi | Telefonda seyf jurnali, kompyuterda Himoyachi |
| Accessibility ruxsati Play Market tomonidan qattiq tekshiriladi | Do'konga chiqarish qiyin | Hozircha APK GitHub Releases orqali |
| Telefon qulfi o'chirilsa, seyf kaliti yo'qoladi | Parollarni tiklab bo'lmaydi | Zaxira nusxa saqlash tavsiyasi |
| Nom bo'yicha taqiqlangan manba mosligi xato bo'lishi mumkin | Noto'g'ri ogohlantirish | "Ehtimoliy" belgisi va "Xato moslik" tugmasi |
| Himoyachi ruxsatni faylga kirilgandan keyin so'raydi | Birinchi o'qish to'xtatilmaydi | Keyingi kirishlarda bloklash; to'liq oldini olish uchun drayver kerak |

## Joriy holat va rivojlanish rejasi

**Hozir tayyor:** Chrome kengaytmasi va Android APK (6-reliz, GitHub Releases). Kunlik kuzatuv, tahlil, bilim bazasi, taqiqlangan manbalar tekshiruvi (2055 ta yozuv), parol seyfi va Windows uchun Himoyachi ishlaydi. Brauzerda avtomatik testlardan o'tgan, lekin haqiqiy telefonda hali to'liq sinalmagan.

**Keyingi qadamlar:**

1. Telefonda sinash: seyfni ochish, media tinglovchi va Accessibility orqali ma'lumot yig'ish (diagnostika qatori orqali).
2. Accessibility orqali postlar yig'ilmayotgan bo'lsa, tuzatish.
3. O'zbek tilida sifatli xulosalar uchun Claude API kalitini ulash.
4. TikTok va Instagram ma'lumotlarini eksport fayldan import qilish.
5. sud.uz yangi PDF chiqarganda ro'yxatni `tools/parse_restricted.py` orqali avtomatik yangilash.
6. Seyfni shifrlangan zaxira nusxaga saqlash va tiklash.
