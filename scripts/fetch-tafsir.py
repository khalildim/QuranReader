"""Fetch an unmodified QuranEnc Muyassar snapshot for manual release review.

Writes only target/tafsir-candidate.zip. Never updates the bundled edition or hash.
Run with Python 3: python scripts/fetch-tafsir.py
"""
import concurrent.futures
import hashlib
import json
import pathlib
import re
import urllib.request
import zipfile
from datetime import datetime, timezone

ROOT = pathlib.Path(__file__).resolve().parents[1]
BASE = "https://quranenc.com"
KEY = "arabic_moyassar"


def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "QuranReader source verification", "Accept": "application/json,text/html"})
    with urllib.request.urlopen(req, timeout=45) as response:
        if response.url.split('/')[2] != "quranenc.com":
            raise ValueError("Unexpected source redirect")
        data = response.read(12_000_001)
    if len(data) > 12_000_000:
        raise ValueError("Source response too large")
    return data


def source_card():
    # Arabic tafsirs currently appear on the website, but not in the API catalogue.
    page = get(BASE + "/en/home").decode("utf-8")
    position = page.index('/en/browse/' + KEY)
    start = page.rfind('<div class="tab_card ', 0, position)
    end = page.find('<div class="tab_card ', position)
    if start < 0 or end < 0:
        raise ValueError("Source page structure changed; review manually")
    card = page[start:end]
    if "Issued by the King Fahd Complex" not in card or "At-Tafsir Al-Muyassar" not in card:
        raise ValueError("Publisher attribution changed; review manually")
    version = re.search(r'(\d{2}/\d{2}/\d{4})\s*-\s*V(\d+\.\d+\.\d+)', card)
    if not version:
        raise ValueError("Missing edition metadata")
    return card.encode("utf-8"), version.group(2), version.group(1)


def main():
    card, version, edition_date = source_card()
    counts = {}
    for line in (ROOT / 'src/main/resources/data/quran-uthmani.txt').read_text(encoding='utf-8').splitlines():
        if line and not line.startswith('#'):
            surah, ayah, _ = line.split('|', 2)
            counts[int(surah)] = int(ayah)

    def surah(number):
        data = get(f'{BASE}/api/v1/translation/sura/{KEY}/{number}')
        rows = json.loads(data)['result']
        if len(rows) != counts[number]:
            raise ValueError(f'Incomplete surah {number}')
        offset = sum(counts[n] for n in range(1, number))
        for ayah, row in enumerate(rows, 1):
            if (int(row['sura']), int(row['aya']), int(row['id'])) != (number, ayah, offset + ayah):
                raise ValueError(f'Incorrect reference {number}:{ayah}')
            if not isinstance(row['translation'], str) or not row['translation'].strip() or not isinstance(row['footnotes'], str):
                raise ValueError(f'Missing text {number}:{ayah}')
            # Do not silently strip or interpret markup in a new edition.
            if re.search(r'<[^>]+>', row['translation'] + row['footnotes']):
                raise ValueError(f'Markup needs review {number}:{ayah}')
        return number, data

    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as executor:
        responses = dict(executor.map(surah, range(1, 115)))
    _, final_version, final_date = source_card()
    if (version, edition_date) != (final_version, final_date):
        raise ValueError('Edition changed during download; discard this candidate')
    metadata = dict(key=KEY, version=version, edition_date=edition_date,
                    publisher='King Fahd Glorious Quran Printing Complex',
                    title='التفسير الميسر', language='ar',
                    provider='QuranEnc.com', source=BASE+'/en/browse/'+KEY,
                    api=BASE+'/api/v1/translation/sura/'+KEY+'/{surah}',
                    terms=BASE+'/en/home/about/',
                    retrieved=datetime.now(timezone.utc).isoformat(),
                    verses=6236,
                    sha256={str(n): hashlib.sha256(responses[n]).hexdigest() for n in range(1, 115)})
    terms = get(metadata['terms'])
    output = ROOT / 'target/tafsir-candidate.zip'
    output.parent.mkdir(exist_ok=True)
    with zipfile.ZipFile(output, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        def write(name, data):
            info = zipfile.ZipInfo(name, date_time=(2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            archive.writestr(info, data)
        write('metadata.json', json.dumps(metadata, ensure_ascii=False, indent=2).encode('utf-8'))
        write('source-card.html', card)
        write('terms.html', terms)
        for number in range(1, 115):
            write(f'{number:03}.json', responses[number])
    print(f'Edition {version} ({edition_date}): 114 surahs, 6236 ayahs; {output.stat().st_size} bytes')
    print('SHA-256:', hashlib.sha256(output.read_bytes()).hexdigest())
    print('Candidate only: review source terms, content differences and tests before replacing the bundled edition.')


if __name__ == '__main__':
    main()
