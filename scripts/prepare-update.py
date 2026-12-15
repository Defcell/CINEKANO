#!/usr/bin/env python3
"""Prepare local release assets. This script never uploads anything."""
import argparse, hashlib, json, os, re, subprocess
from pathlib import Path
parser = argparse.ArgumentParser()
parser.add_argument('--tag', required=True)
parser.add_argument('--repository', required=True, help='Must match the APK build property cinekanoUpdateRepository')
parser.add_argument('--notes', default='')
parser.add_argument('--include-tv', action='store_true', help='Include a separately validated TV build')
args = parser.parse_args()
if not re.fullmatch(r'[A-Za-z0-9._-]+', args.tag):
    parser.error('Invalid tag')
if not re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', args.repository):
    parser.error('Expected owner/repository')
root = Path(__file__).resolve().parents[1]
android = root / 'android'
properties = android / 'local.properties'
sdk = Path(properties.read_text().split('sdk.dir=', 1)[1].strip() if properties.exists() else os.environ['ANDROID_HOME'])
aapt = sdk / 'build-tools/37.0.0/aapt'
out = root / 'artifacts'
out.mkdir(exist_ok=True)
builds = []
variants = [('smartphone', 'CINEKANO-Android.apk')]
if args.include_tv:
    variants.append(('tv', 'CINEKANO-TV.apk'))
for variant, name in variants:
    src = android / f'app/build/outputs/apk/{variant}/release/app-{variant}-release.apk'
    if not src.is_file():
        parser.error('Build both release APKs first')
    dest = out / name
    dest.write_bytes(src.read_bytes())
    info = subprocess.check_output([str(aapt), 'dump', 'badging', str(dest)], text=True)
    def value(key):
        return re.search(r"\b" + re.escape(key) + r"='([^']+)'", info).group(1)
    builds.append(dict(variant=variant, packageName=value('name'), versionCode=int(value('versionCode')), versionName=value('versionName'), minSdk=int(re.search(r"sdkVersion:'(\d+)'", info).group(1)), url=f'https://github.com/{args.repository}/releases/download/{args.tag}/{name}', sha256=hashlib.sha256(dest.read_bytes()).hexdigest(), size=dest.stat().st_size))
manifest = dict(schema=1, app='cinekano', notes=args.notes, builds=builds)
(out / 'cinekano-update.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n')
(out / 'SHA256SUMS.txt').write_text(''.join(f'{b["sha256"]}  {Path(b["url"]).name}\n' for b in builds))
print('Local artifacts prepared; nothing uploaded:', out)
