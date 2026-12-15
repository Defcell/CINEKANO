(function (global) {
    "use strict";

    if (global.AniWorldSiteContentFilter) return;

    const brandHost = /(^|\.)hello[.-]?porn(\.|$)/i;
    const brandPath = /(^|[^a-z0-9])hello[._ -]?porn($|[^a-z0-9])/i;
    const brandLabel = /\bhello[\s._\-\u200b\u200c\u200d\u2060\ufeff]*porn\b/i;

    function parseHttp(value, base) {
        if (typeof value !== "string" || !value.trim()) return null;

        const input = value.trim();
        try {
            const url = new URL(!base && input.startsWith("//") ? "https:" + input : input, base);
            return url.protocol === "https:" || url.protocol === "http:" ? url : null;
        } catch (_) {
            return null;
        }
    }

    function hasBrand(url) {
        if (brandHost.test(url.hostname)) return true;

        let path = url.pathname;
        try {
            path = decodeURIComponent(path);
        } catch (_) {}
        return brandPath.test(path);
    }

    function blocks(value, base) {
        const url = parseHttp(value, base);
        if (!url) return false;
        if (hasBrand(url)) return true;

        for (const match of url.searchParams.values()) {
            const target = parseHttp(match);
            if (target && hasBrand(target)) return true;
        }
        return false;
    }

    global.AniWorldSiteContentFilter = {blocks};

    if (!global.document || !/^https?:$/.test(global.location.protocol)) return;

    const attributes = ["href", "src", "srcset", "data-src", "data-href", "poster", "action", "formaction", "data-url", "data-link", "data-target"];
    const labels = ["title", "alt", "aria-label", "onclick", "onmousedown", "onpointerdown", "onsubmit"];
    const links = "a,area,button,[role=link]";
    const textContainers = "p,small,span,strong,em,b,i,label,figcaption,li,h1,h2,h3,h4,h5,h6,div";
    const candidates = links + ",iframe,img,source,video,audio,script,form,[data-href]," + textContainers + "," + labels.map(name => "[" + name + "]").join(",") + ",[data-url],[data-link],[data-target]";
    const ignoredText = "script,style,noscript,template,textarea,input,[contenteditable=true]";
    const interactive = "a,button,input,select,textarea,video,audio,iframe,canvas,img,form,nav,main,header,footer,p,div,li,section,article,h1,h2,h3,h4,h5,h6";
    const documents = new WeakSet();
    const frames = new WeakSet();

    function removeBrandItem(element) {
        const parent = element.parentElement;
        if (parent && parent.localName === "li" && parent.children.length === 1
                && parent.textContent.trim() === element.textContent.trim()) {
            parent.remove();
        } else {
            element.remove();
        }
    }

    function safeTextContainer(element) {
        return element && element.matches(textContainers) && !element.closest(ignoredText)
            && brandLabel.test(element.textContent) && !element.querySelector(interactive);
    }

    function scrubText(node) {
        if (!node || node.nodeType !== 3 || !brandLabel.test(node.nodeValue || "")) return;
        const parent = node.parentElement;
        if (!parent || parent.closest(ignoredText)) return;
        const container = parent.closest(textContainers);
        if (safeTextContainer(container)) {
            removeBrandItem(container);
        } else {
            node.nodeValue = node.nodeValue.replace(new RegExp(brandLabel.source, "gi"), "");
        }
    }

    function inspect(element) {
        if (!element || !element.matches || !element.matches(candidates)) return;

        if (element.closest("style,noscript,template,textarea,[contenteditable=true]")) return;
        if ((element.matches(links) && brandLabel.test(element.textContent))
                || safeTextContainer(element)
                || labels.some(name => brandLabel.test(element.getAttribute(name) || ""))) {
            removeBrandItem(element);
            return;
        }
        for (const attribute of attributes) {
            const value = element.getAttribute(attribute);
            if (!value) continue;

            const matches = attribute === "srcset"
                ? value.split(",").some(entry => blocks(entry.trim().split(/\s+/, 1)[0], element.baseURI))
                : blocks(value, element.baseURI);
            if (matches) {
                removeBrandItem(element);
                return;
            }
        }

        if (element.localName === "iframe" && !frames.has(element)) {
            frames.add(element);
            const inspectFrame = () => {
                try {
                    const content = element.contentDocument;
                    if (content) watch(content);
                } catch (_) {}
            };
            element.addEventListener("load", inspectFrame);
            inspectFrame();
        }
    }

    function inspectTextParents(element) {
        for (let node = element, depth = 0; node && depth < 6; node = node.parentElement, depth++) {
            inspect(node);
            if (node.matches("a,button,p,div,li,figcaption,h1,h2,h3,h4,h5,h6")) break;
        }
    }

    function scan(node) {
        if (node.nodeType === 3) { scrubText(node); return; }
        inspect(node);
        if (node.querySelectorAll) {
            node.querySelectorAll(candidates).forEach(inspect);
            const owner = node.ownerDocument || node;
            const walker = owner.createTreeWalker(node, 4);
            const text = [];
            while (walker.nextNode()) text.push(walker.currentNode);
            text.forEach(scrubText);
        }
    }

    function watch(document) {
        if (documents.has(document)) return;

        documents.add(document);
        scan(document);
        const observer = new MutationObserver(changes => {
            for (const change of changes) {
                if (change.type === "characterData") {
                    const parent = change.target.parentElement;
                    if (parent) inspectTextParents(parent);
                    scrubText(change.target);
                    continue;
                }
                if (change.type === "attributes") {
                    inspect(change.target);
                    continue;
                }

                const element = change.target.nodeType === 1
                    ? change.target : change.target.parentElement;
                if (element) inspectTextParents(element);
                change.addedNodes.forEach(scan);
            }
        });
        observer.observe(document, {
            subtree: true,
            childList: true,
            characterData: true,
            attributes: true,
            attributeFilter: attributes.concat(labels)
        });
    }

    watch(global.document);
})(typeof globalThis !== "undefined" ? globalThis : window);
