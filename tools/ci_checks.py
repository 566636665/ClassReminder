# -*- coding: utf-8 -*-
"""CI checks for ClassReminder: mojibake / windows-reserved-names / md relative links.
Usage: python tools/ci_checks.py {mojibake|reserved|links}
"""
import re
import sys
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TEXT_EXT = {'.md', '.py', '.ps1', '.yml', '.yaml', '.json', '.txt', '.cff', '.html', '.js', '.ts', '.csv',
            '.java', '.kt', '.xml', '.gradle', '.sh', '.pro', '.properties', '.gitignore'}
BINARY_EXT = {'.apk', '.png', '.jpg', '.jpeg', '.gif', '.zip', '.jar', '.so', '.dex', '.pdf', '.docx', '.ico', '.webp', '.aar'}
RESERVED = {'con', 'prn', 'aux', 'nul', 'com1', 'com2', 'com3', 'com4', 'com5', 'com6', 'com7', 'com8', 'com9',
            'lpt1', 'lpt2', 'lpt3', 'lpt4', 'lpt5', 'lpt6', 'lpt7', 'lpt8', 'lpt9'}


def files():
    for p in sorted(ROOT.rglob('*')):
        if p.is_file() and '.git' not in p.parts:
            yield p


def mojibake():
    bad = []
    for p in files():
        if p.suffix.lower() in BINARY_EXT:
            continue
        if p.suffix.lower() not in TEXT_EXT and p.name not in {'LICENSE', 'AUTHORS', 'CITATION', 'README', 'version'}:
            continue
        t = p.read_text(encoding='utf-8', errors='replace')
        if re.search(r'\?{3,}', t) or chr(0xFFFD) in t:
            bad.append(str(p.relative_to(ROOT)))
    if bad:
        print('MOJIBAKE:', bad)
        return 1
    print('mojibake: clean')
    return 0


def reserved():
    bad = []
    for p in files():
        for seg in p.relative_to(ROOT).parts:
            if seg.lower().split('.')[0] in RESERVED:
                bad.append(str(p.relative_to(ROOT)))
    if bad:
        print('RESERVED NAMES:', bad)
        return 1
    print('reserved: clean')
    return 0


def links():
    bad = []
    for p in files():
        if p.suffix != '.md':
            continue
        for m in re.finditer(r'\]\(([^)]+)\)', p.read_text(encoding='utf-8')):
            href = m.group(1).split('#')[0].strip()
            if not href or re.match(r'^[a-zA-Z][a-zA-Z0-9+.-]*:', href):
                continue
            target = (p.parent / href).resolve()
            if not target.exists():
                bad.append(f'{p.relative_to(ROOT)} -> {href}')
    if bad:
        print('BROKEN LINKS:', bad)
        return 1
    print('links: clean')
    return 0


def secrets():
    import re as _re
    pats = [r'ghp_[A-Za-z0-9]{36}', r'github_pat_[A-Za-z0-9_]{20,}', r'AKIA[0-9A-Z]{16}',
            r'-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----']
    bad = []
    for p in files():
        if p.suffix.lower() in BINARY_EXT:
            continue
        t = p.read_text(encoding='utf-8', errors='replace')
        if any(_re.search(pat, t) for pat in pats):
            bad.append(str(p.relative_to(ROOT)))
    if bad:
        print('SECRETS:', bad)
        return 1
    print('secrets: clean')
    return 0


def versionjson():
    v = json.loads((ROOT / 'version.json').read_text(encoding='utf-8'))
    ok = isinstance(v.get('versionCode'), int) and isinstance(v.get('versionName'), str) \
        and str(v.get('apkUrl', '')).startswith('https://') and isinstance(v.get('releaseNotes'), str)
    if not ok:
        print('VERSIONJSON invalid')
        return 1
    print('versionjson: clean', v['versionName'])
    return 0


if __name__ == '__main__':
    cmd = sys.argv[1] if len(sys.argv) > 1 else 'mojibake'
    sys.exit({'mojibake': mojibake, 'reserved': reserved, 'links': links, 'secrets': secrets, 'versionjson': versionjson}[cmd]())
