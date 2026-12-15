#!/usr/bin/env python3
"""Create the release asset index locally; no uploads or credentials are used."""
import argparse,hashlib,json,re,subprocess
from pathlib import Path
parser=argparse.ArgumentParser()
parser.add_argument('directory',type=Path)
parser.add_argument('--tag',required=True)
parser.add_argument('--notes',default='')
parser.add_argument('--aapt',required=True,type=Path)
args=parser.parse_args()
if not re.fullmatch(r'[A-Za-z0-9._-]+',args.tag):parser.error('Invalid tag')
files={
 'firetv32':'AniWorld-FireTV-armeabi-v7a.apk',
 'firetv64':'AniWorld-FireTV-arm64-v8a.apk',
 'webview':'AniWorld-WebView.apk',
 'mobile32':'AniWorld-Android-armeabi-v7a.apk',
 'mobile64':'AniWorld-Android-arm64-v8a.apk',
}
builds=[]
for variant,name in files.items():
 p=args.directory/name
 if not p.is_file():parser.error('Missing '+name)
 info=subprocess.check_output([str(args.aapt),'dump','badging',str(p)],text=True)
 package=re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'",info)
 minimum=re.search(r"sdkVersion:'(\d+)'",info)
 if not package or not minimum:parser.error('Invalid APK '+name)
 expected='de.aniworld.mobile' if variant.startswith('mobile') else 'de.aniworld.tv'
 if package[1]!=expected:parser.error('Wrong package '+name)
 builds.append(dict(variant=variant,packageName=package[1],versionCode=int(package[2]),versionName=package[3],minSdk=int(minimum[1]),url=f'https://github.com/Defcell/AniWorld-app/releases/download/{args.tag}/{name}',sha256=hashlib.sha256(p.read_bytes()).hexdigest(),size=p.stat().st_size))
if len({b['versionCode'] for b in builds})!=1:parser.error('All editions must have the same version code')
manifest=dict(schema=1,app='aniworld-app',notes=args.notes,builds=builds)
(args.directory/'AniWorld-update.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n')
(args.directory/'SHA256SUMS.txt').write_text(''.join(f'{b["sha256"]}  {files[b["variant"]]}\n' for b in builds))
print('Created update manifest and checksums for all five editions.')
