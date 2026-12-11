# Himoyachi — qo'llanma

Himoyachi kompyuteringizdagi bitta papkani kuzatadi:

- har bir fayl qaysi dastur tomonidan ochilgani, o'zgartirilgani yoki o'chirilganini ko'rsatadi;
- notanish dastur papkaga kirsa, oyna chiqarib ruxsat so'raydi;
- ruxsat berilsa, dastur ishlashda davom etadi; bloklansa, dastur to'xtatiladi;
- ekranda jami kirishlar, ruxsat berilganlar va **hujumlar** sonini doim ko'rsatib turadi.

Faqat **Windows 10 va 11** uchun. Administrator huquqi kerak.

---

## O'rnatish

1. `Himoyachi.ps1` va `Himoyachi.bat` fayllarini bitta papkaga yuklab oling, masalan `C:\Himoyachi\`.
   Himoya qilinadigan papkaning ichiga qo'ymang.
2. `Himoyachi.bat` ni ikki marta bosing.
3. Windows administrator ruxsatini so'raydi — **Ha** ni bosing.
4. Birinchi safar himoya qilinadigan papkani tanlash oynasi chiqadi. Papkani tanlang.
5. Qora oynada boshqaruv paneli ochiladi. Oynani yopmang: u yopilsa, kuzatuv to'xtaydi.

Keyingi safar papka eslab qolinadi, yana tanlash shart emas.

---

## Ruxsat so'rovi oynasi

Notanish dastur fayllaringizga kirganda shunday oyna chiqadi:

| Tugma | Nima bo'ladi |
|------|--------------|
| **Ha** | Dasturga doimiy ruxsat beriladi, boshqa so'ralmaydi |
| **Yo'q** | Dastur bloklanadi va darhol to'xtatiladi. Keyingi safar kirsa ham to'xtatiladi va hujum deb sanaladi |
| **Bekor qilish** | Faqat shu safar ruxsat (Himoyachi qayta ishga tushguncha) |

Fayl yoki havola (link) orqali biror dastur papkangizdagi faylni ochsa, xuddi shu oyna chiqadi.
Masalan: brauzerda havolani bosdingiz va u fayl yuklab olib papkaga yozmoqchi.

Windows'ning o'z dasturlari (Explorer, Windows Defender, qidiruv xizmati) avtomatik ruxsat oladi
va hech qachon to'xtatilmaydi. Aks holda kompyuter buzilishi mumkin.

---

## "Hujum" deb nima sanaladi

1. **Bloklangan dastur** yana fayllarga kirmoqchi bo'ldi.
2. **Windows o'zi rad etgan urinish** — dastur ruxsati yo'q faylni ochmoqchi bo'ldi.
3. **Ommaviy o'zgartirish** — bitta dastur 10 soniyada 50 dan ortiq faylni o'zgartirdi yoki o'chirdi.
   Bu fayllarni shifrlaydigan virusning (ransomware) asosiy belgisi. Bunday holatda ruxsat berilgan
   dastur uchun ham qayta so'raladi.

---

## Panelda nima ko'rinadi

```
==================== HIMOYACHI ====================
Papka:      C:\Users\Ali\Hujjatlar
Ishlayapti: 01:24:10

  Jami kirishlar:        1532
  Ruxsat berilgan:       1518
  HUJUM / urinishlar:    14
  To'xtatilgan dasturlar: 2

--- Fayllardan foydalangan dasturlar ---
     980  Ruxsat             C:\Windows\explorer.exe
     540  Ruxsat             C:\Program Files\Microsoft Office\root\Office16\WINWORD.EXE
      12  Bloklangan         C:\Users\Ali\Downloads\noma'lum.exe
--- Oxirgi hodisalar ---
  14:05:11  O'qish     hisobot.docx  <- WINWORD.EXE  [Ruxsat]
```

To'liq tarix jurnalda saqlanadi: `C:\ProgramData\Himoyachi\jurnal.csv` (Excel'da ochiladi).
Ruxsat berilgan va bloklangan dasturlar ro'yxati: `C:\ProgramData\Himoyachi\sozlamalar.json`.
Dasturni ro'yxatdan chiqarish uchun uni shu fayldan o'chirib, Himoyachi'ni qayta ishga tushiring.

---

## O'chirish

Buyruqlar qatorida (cmd):

```
C:\Himoyachi\Himoyachi.bat -Ochirish
```

Bu papka auditini va Windows fayl auditini o'chiradi. Jurnal va sozlamalar saqlanib qoladi.

---

## Muhim cheklovlar (halol aytaman)

- **Ruxsat so'rovi kirishdan keyin chiqadi.** Windows avval faylni ochishga ruxsat beradi, keyin
  jurnalga yozadi. Shuning uchun birinchi o'qish allaqachon bo'lgan bo'ladi. Himoyachi dasturni
  keyingi kirishlarida to'xtatadi. Faylni ochilishidan *oldin* to'xtatish uchun maxsus drayver kerak.
  Bunday drayverni faqat antivirus kompaniyalari yozadi.
- **Bu antivirus emas.** Windows Defender yoki boshqa antivirusni o'chirmang, Himoyachi ular bilan birga ishlaydi.
- **Administrator huquqli virus** Himoyachi'ni ham o'chirib qo'yishi mumkin.
- **Fayllar nusxasini (zaxira) saqlang** — shifrlovchi viruslarga qarshi eng ishonchli himoya shu.
- Himoyachi Windows'ning "Xavfsizlik" jurnali hajmini 200 MB gacha oshiradi, chunki kirishlar ko'p yoziladi.
- Papkada fayllar juda ko'p bo'lsa (o'n minglab), panel sekinroq yangilanishi mumkin.
  Shunda faqat eng muhim papkani himoya qiling.
