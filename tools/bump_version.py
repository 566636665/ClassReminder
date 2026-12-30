# -*- coding: utf-8 -*-
"""Bump app version for a REAL APK release: python tools/bump_version.py 5.3 "notes"
Updates versionCode+1, versionName, apkUrl (tag v<name>), releaseNotes. Then build+attach APK.
"""
import json, sys
from pathlib import Path
p = Path(__file__).resolve().parent.parent / 'version.json'
v = json.loads(p.read_text(encoding='utf-8'))
name, notes = sys.argv[1], sys.argv[2]
v['versionCode'] = int(v['versionCode']) + 1
v['versionName'] = name
v['apkUrl'] = 'https://github.com/566636665/ClassReminder/releases/download/v%s/ClassReminder-v%s.apk' % (name, name)
v['releaseNotes'] = notes
p.write_text(json.dumps(v, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print('bumped to', name, 'code', v['versionCode'])
