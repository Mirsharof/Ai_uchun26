#!/usr/bin/env python3
"""Oliy sud ro'yxati PDF'idan (sud.uz) restricted.json yasaydi.
Foydalanish: python3 tools/parse_restricted.py ro'yxat.pdf bilim-agent/restricted.json
"""
import json, re, subprocess, sys

SECTIONS = [("Facebook", "facebook"), ("Telegram", "telegram"), ("Instagram", "instagram"), ("Threads", "threads"),
            ("YouTube", "youtube"), ("Одноклассники", "ok"), ("TikTok", "tiktok"),
            ("сайтлар", "site"), ("Бошқа манбалар", "other")]

def main(pdf, out):
    text = subprocess.run(["pdftotext", "-layout", pdf, "-"], capture_output=True, text=True, check=True).stdout
    date = (re.search(r"(\d{4}) йил (\d+) (\w+) ҳолатига", text) or [None])[0]
    items, sec = [], None
    for line in text.splitlines():
        s = line.strip()
        hdr = next((k for h, k in SECTIONS if h in s and not re.match(r"^\d+\.", s)), None)
        if hdr and len(s) < 80:
            sec = hdr; continue
        if not sec:
            continue
        # Bir qatorda bir nechta ustun: "12. Nom   13. Nom ..."
        for m in re.finditer(r"(?:^|\s)(\d{1,3})\.\s+(.+?)(?=\s{2,}\d{1,3}\.\s|$)", line):
            name = re.sub(r"\s{2,}", " ", m.group(2)).strip()
            if name:
                items.append([sec, name])
    out_items = []
    for sec, name in items:
        links = re.findall(r"(?:https?://)?(?:www\.)?((?:t\.me|tiktok\.\s?com|instagram\.com|youtube\.com|ok\.ru|facebook\.com|"
                           r"dailymotion\.com|play\.google\.com|apps\.\s?apple\.com)/[^\s)\"”]+|[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:com|info|org|net|uz|ru)\b)", name, re.I)
        links = [l.replace(" ", "").rstrip(".,") for l in links]
        handles = [h.strip("@-.") for h in re.findall(r"@[\w.-]+", name)]
        out_items.append({"p": sec, "name": name, "links": sorted(set(links)), "handles": sorted(set(handles))})
    json.dump({"source": "O'zbekiston Respublikasi Oliy sudi ro'yxati (sud.uz)", "asOf": date, "items": out_items},
              open(out, "w"), ensure_ascii=False, indent=0)
    from collections import Counter
    print(date, len(out_items), Counter(i["p"] for i in out_items))

if __name__ == "__main__":
    main(*sys.argv[1:3])
