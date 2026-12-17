#!/usr/bin/env python3
"""Artwork matching service. API credentials are read from private environment variables."""
import collections
import json
import os
import re
import threading
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

TMDB_KEY = os.environ.get('CINEKANO_TMDB_KEY', '')
WATCHMODE_KEY = os.environ.get('CINEKANO_WATCHMODE_KEY', '')
CACHE = collections.OrderedDict()
LOCK = threading.Lock()
SLOTS = threading.BoundedSemaphore(4)
RATE = collections.OrderedDict()

def normalize(value):
    return ''.join(c for c in unicodedata.normalize('NFKD', value).casefold() if c.isalnum())

def api(origin, path, values):
    url = origin + path + '?' + urllib.parse.urlencode(values)
    request = urllib.request.Request(url, headers={'Accept': 'application/json', 'User-Agent': 'cinekano-artwork/1.0'})
    with urllib.request.urlopen(request, timeout=12) as response:
        data = response.read(2_000_001)
        if len(data) > 2_000_000:
            raise ValueError('Response limit')
        return json.loads(data)

def tmdb(path, **values):
    return api('https://api.themoviedb.org/3', path, dict(values, api_key=TMDB_KEY))

def watchmode(path, **values):
    return api('https://api.watchmode.com/v1', path, dict(values, apiKey=WATCHMODE_KEY))

def matching_year(value, year):
    try:
        return not year or abs(int(value[:4]) - year) <= 1
    except (ValueError, TypeError):
        return True

def artwork(title, aliases, media, year, language):
    names = list(dict.fromkeys([title, *aliases]))[:3]
    desired = {normalize(v) for v in names}
    found = {}
    for name in names:
        data = tmdb('/search/' + media, query=name, language=language, include_adult='false')
        for item in data.get('results', []):
            if not matching_year(item.get('release_date' if media == 'movie' else 'first_air_date', ''), year):
                continue
            item_names = [item.get('title', ''), item.get('name', ''), item.get('original_title', ''), item.get('original_name', '')]
            if any(normalize(v) in desired for v in item_names):
                found[item['id']] = item
        if found:
            break
    # The second database confirms a shared identifier when it has a matching title.
    confirmed = set()
    if WATCHMODE_KEY:
        wm = watchmode('/search/', search_field='name', search_value=title)
        for item in wm.get('title_results', [])[:6]:
            if normalize(item.get('name', '')) not in desired or not matching_year(str(item.get('year', '')), year):
                continue
            if item.get('type') not in (('movie',) if media == 'movie' else ('tv_series', 'tv_miniseries', 'tv_special')):
                continue
            detail = watchmode('/title/' + str(int(item['id'])) + '/details/')
            if detail.get('tmdb_id'):
                confirmed.add(int(detail['tmdb_id']))
        if confirmed:
            found = {key: value for key, value in found.items() if key in confirmed}
    if len(found) != 1:
        return {'backdrop': '', 'logo': ''}
    key, item = next(iter(found.items()))
    images = tmdb('/' + media + '/' + str(key) + '/images', include_image_language=language[:2] + ',en,null')
    backdrops = sorted(images.get('backdrops', []), key=lambda v: (v.get('iso_639_1') is not None, -v.get('width', 0), -v.get('vote_average', 0)))
    logos = sorted(images.get('logos', []), key=lambda v: (0 if v.get('iso_639_1') == language[:2] else 1 if v.get('iso_639_1') == 'en' else 2, -v.get('vote_average', 0), -v.get('width', 0)))
    def image(path, size):
        return 'https://image.tmdb.org/t/p/' + size + path if isinstance(path, str) and re.fullmatch(r'/[A-Za-z0-9._-]+', path) else ''
    backdrop = backdrops[0].get('file_path') if backdrops else item.get('backdrop_path')
    return {'backdrop': image(backdrop, 'w1280'), 'logo': image(logos[0].get('file_path'), 'w500') if logos else ''}

class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass  # Never log query strings or upstream URLs containing credentials.

    def reply(self, status, value):
        data = json.dumps(value, ensure_ascii=False).encode('utf-8')
        self.send_response(status)
        self.send_header('Content-Type', 'application/json; charset=utf-8')
        self.send_header('Content-Length', str(len(data)))
        self.send_header('X-Content-Type-Options', 'nosniff')
        self.send_header('Cache-Control', 'public, max-age=86400' if status == 200 else 'no-store')
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        parts = urllib.parse.urlsplit(self.path)
        if parts.path != '/v1/artwork' or len(parts.query) > 1800:
            self.reply(404, {'error': 'Not found'})
            return
        params = urllib.parse.parse_qs(parts.query)
        title = params.get('title', [''])[0].strip()
        aliases = params.get('alias', [])[:2]
        media = params.get('type', [''])[0]
        language = params.get('language', ['en-US'])[0]
        try:
            year = int(params.get('year', ['0'])[0])
            if not title or len(title) > 250 or any(len(a) > 250 for a in aliases) or media not in ('tv', 'movie') or language not in ('de-DE', 'en-US') or not (year == 0 or 1900 <= year <= 2200):
                raise ValueError()
        except ValueError:
            self.reply(400, {'error': 'Invalid request'})
            return
        if not TMDB_KEY or not WATCHMODE_KEY:
            self.reply(503, {'error': 'Metadata not configured'})
            return
        cache_key = (title, tuple(aliases), media, year, language)
        now = time.monotonic()
        with LOCK:
            cached = CACHE.get(cache_key)
            if cached and now - cached[0] < 86400:
                CACHE.move_to_end(cache_key)
            else:
                cached = None
            client = self.client_address[0]
            recent = [t for t in RATE.pop(client, []) if now-t < 60]
            permitted = len(recent) < 60
            recent.append(now)
            RATE[client] = recent[-61:]
            while len(RATE) > 2048:
                RATE.popitem(last=False)
        if cached:
            self.reply(200, cached[1])
        elif not permitted:
            self.reply(429, {'error': 'Try again later'})
        elif not SLOTS.acquire(blocking=False):
            self.reply(503, {'error': 'Try again later'})
        else:
            try:
                result = artwork(title, aliases, media, year, language)
                with LOCK:
                    CACHE[cache_key] = (time.monotonic(), result)
                    CACHE.move_to_end(cache_key)
                    while len(CACHE) > 512:
                        CACHE.popitem(last=False)
                self.reply(200, result)
            except (OSError, ValueError, KeyError, TypeError):
                self.reply(502, {'error': 'Metadata temporarily unavailable'})
            finally:
                SLOTS.release()

if __name__ == '__main__':
    # Bind locally. Production hosting must terminate HTTPS before forwarding here.
    ThreadingHTTPServer(('127.0.0.1', int(os.environ.get('PORT', '8090'))), Handler).serve_forever()
