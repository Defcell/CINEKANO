(() => {
    'use strict';

    const fill = {
        top: '0px',
        left: '0px',
        right: '0px',
        bottom: '0px',
        width: '100%',
        height: '100%',
        'min-width': '0px',
        'min-height': '0px',
        'max-width': 'none',
        'max-height': 'none',
        'aspect-ratio': 'auto',
        'box-sizing': 'border-box',
        'margin-top': '0px',
        'margin-right': '0px',
        'margin-bottom': '0px',
        'margin-left': '0px',
        transform: 'none',
        translate: 'none',
        rotate: 'none',
        scale: 'none'
    };
    const positionVideo = { 'object-fit': 'contain', 'object-position': 'center center' };

    function install(win) {
        if (win.AniWorldTvFullscreen) {
            return win.AniWorldTvFullscreen;
        }
        const doc = win.document;
        const saved = new Map();
        let animationFrame = 0;
        let observedRoot = null;
        let watchFrames = false;
        const observer = new win.MutationObserver(records => {
            if (records.some(record => saved.has(record.target) || mediaChanged(record))) {
                schedule();
            }
        });

        function mediaChanged(record) {
            if (record.type !== 'childList') {
                return false;
            }
            return [...record.addedNodes, ...record.removedNodes].some(node =>
                node.nodeType === 1 && (node.matches('video, iframe') || node.querySelector('video, iframe')));
        }

        function schedule() {
            if (!animationFrame) {
                animationFrame = win.requestAnimationFrame(update);
            }
        }

        function setStyles(element, styles) {
            let properties = saved.get(element);
            if (!properties) {
                properties = new Map();
                saved.set(element, properties);
            }
            const style = element.style;
            for (const [name, value] of Object.entries(styles)) {
                if (win.CSS && !win.CSS.supports(name, value)) {
                    continue;
                }
                const current = style.getPropertyValue(name);
                const priority = style.getPropertyPriority(name);
                const previous = properties.get(name);
                const stillApplied = previous && current === previous.applied && priority === 'important';
                if (stillApplied && previous.requested === value) {
                    continue;
                }
                style.setProperty(name, value, 'important');
                properties.set(name, {
                    current: stillApplied ? previous.current : current,
                    priority: stillApplied ? previous.priority : priority,
                    requested: value,
                    applied: style.getPropertyValue(name)
                });
            }
        }

        function restore(element) {
            const style = element.style;
            for (const [name, property] of saved.get(element)) {
                if (style.getPropertyValue(name) !== property.applied
                        || style.getPropertyPriority(name) !== 'important') {
                    continue;
                }
                if (property.current) {
                    style.setProperty(name, property.current, property.priority);
                } else {
                    style.removeProperty(name);
                }
            }
            saved.delete(element);
        }

        function mediaIn(root) {
            if (root.localName === 'video' || root.localName === 'iframe') {
                return root;
            }
            const videos = Array.from(root.querySelectorAll('video'));
            if ((root === doc.documentElement || root === doc.body)
                    && (win === win.top || videos.length !== 1)) {
                return null;
            }
            let largest = null;
            let largestArea = 0;
            for (const video of videos) {
                const bounds = video.getBoundingClientRect();
                const area = bounds.width * bounds.height;
                if (area > largestArea) {
                    largest = video;
                    largestArea = area;
                }
            }
            if (largest || videos.length === 1) {
                return largest || videos[0];
            }
            const frames = root.querySelectorAll('iframe');
            return frames.length === 1 ? frames[0] : null;
        }

        function update() {
            animationFrame = 0;
            const root = doc.fullscreenElement || doc.webkitFullscreenElement
                    || doc.webkitCurrentFullScreenElement;
            if (root !== observedRoot) {
                observer.disconnect();
                observedRoot = root || null;
                if (observedRoot) {
                    observer.observe(observedRoot, {
                        subtree: true,
                        childList: true,
                        attributes: true,
                        attributeFilter: ['class', 'style', 'hidden']
                    });
                }
            }
            const media = root && mediaIn(root);
            const layers = new Set();
            if (media) {
                for (let layer = media; layer; layer = layer.parentElement) {
                    layers.add(layer);
                    const styles = { ...fill, position: layer === root ? 'fixed' : 'absolute' };
                    if (layer === media && media.localName === 'video') {
                        Object.assign(styles, positionVideo);
                    }
                    setStyles(layer, styles);
                    if (layer === root) {
                        break;
                    }
                }
            }
            for (const element of saved.keys()) {
                if (!layers.has(element)) {
                    restore(element);
                }
            }
        }

        function attachFrame(frame) {
            if (!frame || frame.localName !== 'iframe') {
                return;
            }
            try {
                const child = frame.contentWindow;
                if (child && frame.contentDocument) {
                    install(child).refresh(true);
                }
            } catch (error) {
                // In browser integrations with document-start scripts, each origin runs this itself.
            }
        }

        function refresh(includeFrames) {
            if (includeFrames) {
                if (!watchFrames) {
                    watchFrames = true;
                    doc.addEventListener('load', event => attachFrame(event.target), true);
                }
                for (const frame of doc.querySelectorAll('iframe')) {
                    attachFrame(frame);
                }
            }
            schedule();
        }

        doc.addEventListener('fullscreenchange', schedule, true);
        doc.addEventListener('webkitfullscreenchange', schedule, true);
        win.addEventListener('resize', schedule);
        win.addEventListener('pageshow', schedule);
        win.addEventListener('pagehide', () => {
            observer.disconnect();
            observedRoot = null;
            if (animationFrame) {
                win.cancelAnimationFrame(animationFrame);
                animationFrame = 0;
            }
            for (const element of saved.keys()) {
                restore(element);
            }
        });
        const api = { refresh };
        win.AniWorldTvFullscreen = api;
        refresh(false);
        return api;
    }

    install(window);
})();
