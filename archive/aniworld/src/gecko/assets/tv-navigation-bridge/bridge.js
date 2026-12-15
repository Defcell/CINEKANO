(() => {
    'use strict';

    const navigation = window.AniWorldTv;
    if (!navigation) {
        return;
    }
    let connection = null;
    let sentLanguage = null;

    function pageLanguage() {
        if (location.protocol !== 'https:' ||
                !['aniworld.to', 'www.aniworld.to'].includes(location.hostname)) return null;
        const selected = document.querySelector('.language-switcher a.active[href]');
        if (selected) {
            try {
                const url = new URL(selected.getAttribute('href'), location.href);
                const match = url.pathname.match(/^\/locale\/(de|en)\/?$/);
                if (url.origin === location.origin && match) return match[1];
            } catch (error) { }
        }
        const button = document.getElementById('languageDropdown');
        const label = button ? button.textContent.trim().toLowerCase() : '';
        if (/^(english|englisch)$/.test(label)) return 'en';
        if (/^(deutsch|german)$/.test(label)) return 'de';
        const language = (document.documentElement.lang || '').trim().toLowerCase().split(/[-_]/)[0];
        return ['de', 'en'].includes(language) ? language : null;
    }

    function publishLanguage() {
        if (!connection) return;
        const language = pageLanguage();
        if (!language || language === sentLanguage) return;
        try {
            connection.postMessage({ type: 'language', language });
            sentLanguage = language;
        } catch (error) {
            // A navigation may disconnect the port before its callback runs.
        }
    }

    function run(action, argument) {
        switch (action) {
            case 'language': return pageLanguage();
            case 'media': return window.AniWorldMedia ? window.AniWorldMedia.command(argument) : false;
            case 'navigate': return navigation.navigate(argument);
            case 'selectionPoint': return navigation.selectionPoint();
            case 'activate': return navigation.activate();
            case 'isEditing': return navigation.isEditing();
            case 'dismiss': return navigation.dismiss() || navigation.finishEditing();
            case 'clearFocus':
                navigation.clearFocus();
                return true;
            default: return null;
        }
    }

    function connect() {
        if (connection) {
            return;
        }
        const port = browser.runtime.connectNative('tv-navigation');
        connection = port;
        sentLanguage = null;
        port.onMessage.addListener(message => {
            if (connection !== port || !message || !Number.isSafeInteger(message.id)) {
                return;
            }
            let value = null;
            try {
                value = run(message.action, message.argument);
            } catch (error) {
                // The document may have changed between the input event and command.
            }
            if (message.id !== 0 && connection === port) {
                port.postMessage({ id: message.id, value });
            }
        });
        port.onDisconnect.addListener(() => {
            if (connection === port) {
                connection = null;
                sentLanguage = null;
            }
        });
        publishLanguage();
    }

    new MutationObserver(publishLanguage).observe(document.documentElement,
            { attributes: true, attributeFilter: ['lang'] });
    const languageWidget = document.querySelector('.language-switcher') ||
            document.getElementById('languageDropdown');
    if (languageWidget) {
        new MutationObserver(publishLanguage).observe(languageWidget,
                { subtree: true, childList: true, characterData: true,
                    attributes: true, attributeFilter: ['class', 'href'] });
    }
    window.addEventListener('pageshow', connect);
    window.addEventListener('pagehide', () => {
        if (connection) {
            const port = connection;
            connection = null;
            port.disconnect();
        }
    });
    connect();
})();
