"""Preflight for the public working tree. Run before pushing from a clean checkout."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
APPROVED = set("""
api.ani.zip api.aniskip.com api.github.com api.introdb.app api.jikan.moe
api.themoviedb.org api.tvmaze.com api.watchmode.com cdn.myanimelist.net
github.com graphql.anilist.co image.tmdb.org m.media-amazon.com
myanimelist.net v3.sg.media-imdb.com
""".split())
UNEXPECTED = {
    "catalogs.json", "LoginForm.kt", "SessionStore.kt", "CatalogHttp.kt",
    "MovieCatalog.kt", "SeriesCatalog.kt", "StreamVerificationDialog.kt",
    "AnimeTestSource.kt", "metadata.properties", "signing-v2.properties",
    "signing.properties",
}
errors = []
for path in ROOT.rglob("*"):
    rel = path.relative_to(ROOT)
    if {".git", ".gradle", ".kotlin", "build"} & set(rel.parts) or not path.is_file():
        continue
    if path.name in UNEXPECTED or path.suffix.lower() in {".p12", ".jks", ".keystore", ".apk", ".aab", ".pem", ".key"}:
        errors.append(f"{rel} requires removal or explicit review")
    if path.suffix not in {".kt", ".java", ".json", ".tsv", ".js", ".py"}:
        continue
    text = path.read_text(encoding="utf-8").replace("[.]", ".")
    for host in re.findall(r"https?://([a-z0-9._-]+)", text.lower()):
        if host not in APPROVED:
            errors.append(f"{rel} contains an unreviewed host")
    if path.suffix == ".kt" and re.search(r"fun\s+(login|loginSeries)\s*\(|/login\b", text):
        errors.append(f"{rel} contains a remote login entry point")
if errors:
    sys.exit("\n".join(sorted(set(errors))))
print("Public source preflight passed. Review dynamic URLs and the complete diff separately.")
