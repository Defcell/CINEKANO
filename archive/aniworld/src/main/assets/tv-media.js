(() => {
    'use strict';
    if (window.AniWorldMedia || !/^https?:$/.test(location.protocol)) return;
    const channel = 'aniworld-media-v1';
    const states = new Map();
    const attached = new WeakSet();
    const restored = new WeakSet();
    const savedAt = new WeakMap();
    const prefix = 'aniworld.resume.v1.';
    const actions = new Set(['play', 'pause', 'toggle', 'backward', 'forward', 'pauseAll']);
    let publishPending = false;

    function frameFor(source) {
        return Array.from(document.querySelectorAll('iframe,frame')).find(frame => frame.contentWindow === source);
    }
    function area(element) {
        const box = element.getBoundingClientRect();
        const style = getComputedStyle(element);
        return style.display === 'none' || style.visibility === 'hidden' ? 0 : box.width * box.height;
    }
    function ownVideo() {
        return Array.from(document.querySelectorAll('video')).filter(video => area(video) >= 2304)
            .sort((a, b) => area(b) - area(a))[0] || null;
    }
    function selected() {
        const video = ownVideo();
        let best = video ? {video, available: true, playing: !video.paused && !video.ended, area: area(video)} : null;
        for (const [source, state] of states) {
            const frame = frameFor(source);
            if (!frame || !frame.isConnected || area(frame) < 2304 || !state.available) continue;
            const candidate = Object.assign({}, state, {source, area: area(frame)});
            if (!best || (candidate.playing && !best.playing) || (candidate.playing === best.playing && candidate.area > best.area)) best = candidate;
        }
        return best;
    }
    function state() {
        const best = selected();
        return {available: !!best, playing: !!best && best.playing};
    }
    function publish() {
        if (publishPending) return;
        publishPending = true;
        requestAnimationFrame(() => {
            publishPending = false;
            if (window !== window.top) window.parent.postMessage({channel, kind: 'state', state: state()}, '*');
        });
    }
    function operate(video, action) {
        if (!video) return false;
        try {
            if (action === 'pause' || action === 'pauseAll') video.pause();
            else if (action === 'play' || (action === 'toggle' && video.paused)) {
                const result = video.play();
                if (result && result.catch) result.catch(() => {});
            } else if (action === 'toggle') video.pause();
            else {
                if (video.readyState === 0) return false;
                const start = video.seekable.length ? video.seekable.start(0) : 0;
                const end = video.seekable.length ? video.seekable.end(video.seekable.length - 1) : video.duration;
                if (!Number.isFinite(end) || end <= start) return false;
                video.currentTime = Math.max(start, Math.min(end, video.currentTime + (action === 'forward' ? 10 : -10)));
            }
            publish();
            return true;
        } catch (_) { return false; }
    }
    function command(action) {
        if (!actions.has(action)) return false;
        if (action === 'pauseAll') {
            document.querySelectorAll('video').forEach(video => operate(video, action));
            for (const frame of document.querySelectorAll('iframe,frame')) {
                if (frame.contentWindow) frame.contentWindow.postMessage({channel, kind: 'command', action}, '*');
            }
            return true;
        }
        const best = selected();
        if (!best) return false;
        if (best.video) return operate(best.video, action);
        best.source.postMessage({channel, kind: 'command', action}, '*');
        return true;
    }
    function storageKey(video) {
        // Embed URLs normally contain the episode ID; blob/CDN tokens are deliberately excluded.
        const url = new URL(location.href); url.hash = '';
        let hash = 2166136261;
        for (const character of url.href) hash = Math.imul(hash ^ character.charCodeAt(0), 16777619);
        return prefix + (hash >>> 0).toString(16);
    }
    function eligible(video) {
        return video === ownVideo() && !video.loop && Number.isFinite(video.duration) && video.duration >= 30
            && video.seekable.length > 0 && video.seekable.end(video.seekable.length - 1) > video.seekable.start(0);
    }
    function restore(video) {
        if (restored.has(video) || !eligible(video)) return;
        restored.add(video);
        try {
            const value = JSON.parse(localStorage.getItem(storageKey(video)) || 'null');
            if (value && Number.isFinite(value.position) && value.position >= 5
                    && value.position < video.duration - 15 && value.position < video.duration * .95
                    && Math.abs(value.duration - video.duration) < Math.max(5, video.duration * .05)
                    && Date.now() - value.updated < 90 * 86400000 && video.currentTime < 5) {
                video.currentTime = value.position;
            }
        } catch (_) { /* Storage can be unavailable in a restricted third-party frame. */ }
    }
    function save(video, force) {
        if (!eligible(video)) return;
        if (!force && Date.now() - (savedAt.get(video) || 0) < 5000) return;
        savedAt.set(video, Date.now());
        try {
            const key = storageKey(video);
            if (video.ended || video.currentTime > video.duration - 15 || video.currentTime > video.duration * .95) {
                localStorage.removeItem(key); return;
            }
            if (!Number.isFinite(video.currentTime) || video.currentTime < 5) return;
            localStorage.setItem(key, JSON.stringify({position: video.currentTime, duration: video.duration, updated: Date.now()}));
            const keys = [];
            for (let i = 0; i < localStorage.length; i++) {
                const entry = localStorage.key(i);
                if (entry && entry.startsWith(prefix)) {
                    try { keys.push({key: entry, updated: JSON.parse(localStorage.getItem(entry)).updated || 0}); } catch (_) { localStorage.removeItem(entry); }
                }
            }
            keys.sort((a, b) => b.updated - a.updated).slice(100).forEach(entry => localStorage.removeItem(entry.key));
        } catch (_) {}
    }
    function attach(video) {
        if (attached.has(video)) return;
        attached.add(video);
        video.addEventListener('loadedmetadata', () => { restored.delete(video); restore(video); publish(); });
        for (const event of ['loadeddata', 'canplay', 'progress', 'durationchange']) video.addEventListener(event, () => restore(video));
        video.addEventListener('timeupdate', () => { restore(video); save(video, false); });
        for (const event of ['play', 'pause', 'ended', 'emptied']) {
            video.addEventListener(event, () => { save(video, true); publish(); });
        }
        if (video.readyState >= 1) restore(video);
        publish();
    }
    function scan(node) {
        if (node.nodeType === 1 && node.matches('video')) attach(node);
        if (node.querySelectorAll) node.querySelectorAll('video').forEach(attach);
    }
    window.addEventListener('message', event => {
        const data = event.data;
        if (!data || data.channel !== channel) return;
        if (data.kind === 'command' && window !== window.top && event.source === window.parent && actions.has(data.action)) command(data.action);
        if (data.kind === 'state' && frameFor(event.source) && data.state && typeof data.state.available === 'boolean' && typeof data.state.playing === 'boolean') {
            states.set(event.source, {available: data.state.available, playing: data.state.playing}); publish();
        }
    });
    const observer = new MutationObserver(changes => {
        for (const change of changes) change.addedNodes.forEach(scan);
        for (const source of states.keys()) if (!frameFor(source)) states.delete(source);
        publish();
    });
    observer.observe(document, {subtree: true, childList: true});
    scan(document);
    window.addEventListener('resize', publish);
    window.addEventListener('pageshow', publish);
    window.addEventListener('pagehide', () => document.querySelectorAll('video').forEach(video => save(video, true)));
    window.AniWorldMedia = {command, state};
})();
