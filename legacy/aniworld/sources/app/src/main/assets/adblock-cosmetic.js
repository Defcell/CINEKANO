(() => {
    'use strict';

    if (window.AniWorldAdCosmetic) {
        return;
    }

    const adSlots = [
        'ins.adsbygoogle',
        'iframe[id^="google_ads_iframe_"]',
        '[id^="div-gpt-ad-"]',
        '[data-google-query-id]',
        '[data-ad-slot]',
        '[data-ad-unit]',
        '.ad-slot',
        '.ad-placeholder',
        '.ad-banner',
        '.advertisement',
        'iframe[src^="https://llvpn.com/"]',
        'iframe[src^="https://ueuee.com/"]'
    ].join(',\n');
    const styles = new WeakMap();
    let enabled = false;

    function onFrameLoad(event) {
        if (event.target.tagName === 'IFRAME' && event.target.contentDocument) {
            updateDocument(event.target.contentDocument);
        }
    }

    function updateDocument(doc) {
        let style = styles.get(doc);
        if (enabled) {
            if (!style || !style.parentNode) {
                style = doc.createElement('style');
                style.textContent = adSlots + ' { display: none !important; }';
                (doc.head || doc.documentElement).appendChild(style);
                styles.set(doc, style);
            }
            doc.addEventListener('load', onFrameLoad, true);
        } else {
            if (style) {
                style.remove();
                styles.delete(doc);
            }
            doc.removeEventListener('load', onFrameLoad, true);
        }

        for (const frame of doc.querySelectorAll('iframe')) {
            if (frame.contentDocument) {
                updateDocument(frame.contentDocument);
            }
        }
    }

    window.AniWorldAdCosmetic = {
        setEnabled(value) {
            enabled = Boolean(value);
            updateDocument(document);
        }
    };
})();
