"""Generate the offline KivBoard catalog from emojibase-data 18.0.0.

Run from the repository root with the npm tarball as the only argument:
https://registry.npmjs.org/emojibase-data/-/emojibase-data-18.0.0.tgz
"""

import json
from pathlib import Path
import sys
import tarfile


GROUPS = {0: 'Faces', 1: 'People', 3: 'Nature', 4: 'Food', 5: 'Travel',
          6: 'Activity', 7: 'Objects', 8: 'Symbols', 9: 'Flags'}

with tarfile.open(sys.argv[1], 'r:gz') as archive:
    english = json.load(archive.extractfile('package/en/data.json'))
    vietnamese = json.load(archive.extractfile('package/vi/data.json'))


def words(item):
    return [item['label'], *item.get('tags', [])]


vi = {variant['hexcode']: variant for base in vietnamese for variant in (base, *base.get('skins', []))}
asset = Path('android/app/src/main/assets/emoji.tsv')
asset.parent.mkdir(parents=True, exist_ok=True)
with asset.open('w', encoding='utf-8', newline='\n') as output:
    for base in sorted(english, key=lambda item: item.get('order', -1)):
        if base.get('group') not in GROUPS:
            continue  # Skip standalone modifiers and regional indicators.
        for item in (base, *base.get('skins', [])):
            terms = words(base) + words(vi[base['hexcode']])
            if item is not base:
                terms += words(item) + words(vi[item['hexcode']])
            output.write('\t'.join((item['emoji'], GROUPS[base['group']], item['label'],
                                    ' '.join(dict.fromkeys(terms)), '-' if item is base else base['emoji'])) + '\n')
