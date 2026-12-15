(() => {
    'use strict';

    if (window.AniWorldTv) {
        return;
    }

    const controls = [
        'a[href]', 'button', 'input:not([type="hidden"])', 'textarea', 'select', 'summary',
        'label[for]', '[contenteditable]:not([contenteditable="false"])',
        '[role="button"]', '[role="link"]', '[role="menuitem"]', '[role="tab"]',
        '[role="option"]', '[role="checkbox"]', '[role="radio"]', '[role="switch"]',
        '[tabindex]:not([tabindex^="-"])', '[onclick]', 'iframe', 'video[controls]', 'audio[controls]'
    ].join(',');
    const outline = {
        'outline-width': '3px',
        'outline-style': 'solid',
        'outline-color': '#53dcff',
        'outline-offset': '-3px'
    };
    let selection = null;
    let previousOutline = null;
    let scrollAnchor = null;

    function viewport() {
        const visual = window.visualViewport;
        const left = visual ? visual.offsetLeft : 0;
        const top = visual ? visual.offsetTop : 0;
        const width = visual ? visual.width : document.documentElement.clientWidth;
        const height = visual ? visual.height : document.documentElement.clientHeight;
        return { left, top, width, height, right: left + width, bottom: top + height };
    }

    function clip(box, boundary, horizontal, vertical) {
        return {
            left: horizontal ? Math.max(box.left, boundary.left) : box.left,
            right: horizontal ? Math.min(box.right, boundary.right) : box.right,
            top: vertical ? Math.max(box.top, boundary.top) : box.top,
            bottom: vertical ? Math.min(box.bottom, boundary.bottom) : box.bottom
        };
    }

    function hasArea(box) {
        return box.right - box.left >= 2 && box.bottom - box.top >= 2;
    }

    function visibleBox(element, screen) {
        let box = clip(element.getBoundingClientRect(), screen, true, true);
        if (!hasArea(box) || element.matches(':disabled') ||
                element.closest('[aria-disabled="true"], [aria-hidden="true"], [inert], [hidden]')) {
            return null;
        }

        const ownStyle = getComputedStyle(element);
        if (ownStyle.visibility !== 'visible' || Number(ownStyle.opacity) === 0) {
            return null;
        }
        for (let parent = element.parentElement; parent && parent !== document.documentElement;
                parent = parent.parentElement) {
            const style = getComputedStyle(parent);
            if (Number(style.opacity) === 0) {
                return null;
            }
            const clipX = style.overflowX !== 'visible';
            const clipY = style.overflowY !== 'visible';
            if (parent !== document.body && (clipX || clipY)) {
                const bounds = parent.getBoundingClientRect();
                const left = bounds.left + parent.clientLeft;
                const top = bounds.top + parent.clientTop;
                box = clip(box, {
                    left, top, right: left + parent.clientWidth, bottom: top + parent.clientHeight
                }, clipX, clipY);
                if (!hasArea(box)) {
                    return null;
                }
            }
        }
        return box;
    }

    function center(box) {
        return { x: (box.left + box.right) / 2, y: (box.top + box.bottom) / 2 };
    }

    function hitPoint(element, box) {
        const middle = center(box);
        const insetX = (box.right - box.left) / 4;
        const insetY = (box.bottom - box.top) / 4;
        const points = [
            middle,
            { x: box.left + insetX, y: middle.y },
            { x: box.right - insetX, y: middle.y },
            { x: middle.x, y: box.top + insetY },
            { x: middle.x, y: box.bottom - insetY },
            { x: box.left + insetX, y: box.top + insetY },
            { x: box.right - insetX, y: box.top + insetY },
            { x: box.left + insetX, y: box.bottom - insetY },
            { x: box.right - insetX, y: box.bottom - insetY }
        ];
        return points.find(point => element.contains(document.elementFromPoint(point.x, point.y))) || null;
    }

    function setSelection(element) {
        if (selection === element) {
            return;
        }
        if (selection) {
            for (const property of Object.keys(outline)) {
                const original = previousOutline[property];
                selection.style.setProperty(property, original.value, original.priority);
            }
        }
        selection = element;
        previousOutline = null;
        if (selection) {
            previousOutline = {};
            for (const property of Object.keys(outline)) {
                previousOutline[property] = {
                    value: selection.style.getPropertyValue(property),
                    priority: selection.style.getPropertyPriority(property)
                };
                selection.style.setProperty(property, outline[property], 'important');
            }
        }
    }

    function activeElement() {
        let active = document.activeElement;
        while (active) {
            let inner = active.shadowRoot && active.shadowRoot.activeElement;
            if (active.tagName === 'IFRAME' && active.contentDocument) {
                inner = active.contentDocument.activeElement;
            }
            if (!inner) {
                break;
            }
            active = inner;
        }
        return active;
    }

    function isEditable(element) {
        if (!element || element.readOnly || element.disabled) {
            return false;
        }
        return element.isContentEditable || element.tagName === 'TEXTAREA' ||
            (element.tagName === 'INPUT' && /^(text|search|email|url|tel|password|number)$/.test(element.type));
    }

    function isEditing() {
        return isEditable(activeElement());
    }

    function finishEditing() {
        const active = activeElement();
        if (!isEditable(active)) {
            return false;
        }
        active.blur();
        return true;
    }

    function directionalScore(box, origin, horizontal, sign) {
        const from = center(origin);
        const to = center(box);
        const along = sign * (horizontal ? to.x - from.x : to.y - from.y);
        if (along < 2) {
            return Infinity;
        }

        const across = Math.abs(horizontal ? to.y - from.y : to.x - from.x);
        const fromStart = horizontal ? origin.top : origin.left;
        const fromEnd = horizontal ? origin.bottom : origin.right;
        const toStart = horizontal ? box.top : box.left;
        const toEnd = horizontal ? box.bottom : box.right;
        const crossGap = Math.max(0, toStart - fromEnd, fromStart - toEnd);
        return along + across * 0.4 + crossGap * 2.5;
    }

    function initialScore(box, screen, horizontal, sign) {
        const middle = center(box);
        const start = horizontal ? screen.left : screen.top;
        const end = horizontal ? screen.right : screen.bottom;
        const along = horizontal ? middle.x : middle.y;
        const across = horizontal ? middle.y : middle.x;
        const guide = scrollAnchor ? (horizontal ? scrollAnchor.y : scrollAnchor.x) :
            (horizontal ? screen.top : screen.left);
        return (sign > 0 ? along - start : end - along) + Math.abs(across - guide) * 0.15;
    }

    function closestControl(screen, origin, horizontal, sign) {
        let best = null;
        let bestScore = Infinity;
        for (const element of document.querySelectorAll(controls)) {
            if (origin && (selection.contains(element) || element.contains(selection))) {
                continue;
            }
            if (!element.style) {
                continue;
            }
            const box = visibleBox(element, screen);
            if (!box) {
                continue;
            }
            const score = origin ? directionalScore(box, origin, horizontal, sign) :
                initialScore(box, screen, horizontal, sign);
            if (score < bestScore && hitPoint(element, box)) {
                best = element;
                bestScore = score;
            }
        }
        return best;
    }

    function scrollElement(element, horizontal, sign) {
        if (!element) {
            return false;
        }
        const position = horizontal ? 'scrollLeft' : 'scrollTop';
        const size = horizontal ? element.clientWidth : element.clientHeight;
        const before = element[position];
        element[position] += sign * Math.max(1, Math.round(size * 0.65));
        return element[position] !== before;
    }

    function scrollInDirection(horizontal, sign) {
        for (let parent = selection && selection.parentElement; parent; parent = parent.parentElement) {
            if (parent === document.scrollingElement) {
                break;
            }
            const style = getComputedStyle(parent);
            if (/^(auto|scroll|overlay)$/.test(horizontal ? style.overflowX : style.overflowY) &&
                    scrollElement(parent, horizontal, sign)) {
                return true;
            }
        }
        const root = document.scrollingElement || document.documentElement;
        const overflow = getComputedStyle(root)[horizontal ? 'overflowX' : 'overflowY'];
        const bodyOverflow = document.body && getComputedStyle(document.body)[horizontal ? 'overflowX' : 'overflowY'];
        return overflow !== 'hidden' && overflow !== 'clip' &&
            !(overflow === 'visible' && /^(hidden|clip)$/.test(bodyOverflow)) &&
            scrollElement(root, horizontal, sign);
    }

    function navigate(direction) {
        if (!/^(left|right|up|down)$/.test(direction) || isEditing()) {
            return false;
        }
        const screen = viewport();
        const horizontal = direction === 'left' || direction === 'right';
        const sign = direction === 'left' || direction === 'up' ? -1 : 1;

        let origin = selection && selection.isConnected ? visibleBox(selection, screen) : null;
        if (origin && !hitPoint(selection, origin)) {
            origin = null;
        }
        const next = closestControl(screen, origin, horizontal, sign);
        if (next) {
            setSelection(next);
            scrollAnchor = null;
            return true;
        }
        if (scrollInDirection(horizontal, sign)) {
            scrollAnchor = origin ? center(origin) : scrollAnchor;
            return true;
        }
        if (!origin) {
            setSelection(null);
        }
        return Boolean(origin);
    }

    function selectionPoint() {
        if (!selection || !selection.isConnected || isEditing()) {
            return null;
        }
        const screen = viewport();
        const box = visibleBox(selection, screen);
        const point = box && hitPoint(selection, box);
        if (!point) {
            return null;
        }
        return { x: point.x - screen.left, y: point.y - screen.top, width: screen.width, height: screen.height };
    }

    function activate() {
        if (isEditing()) {
            return false;
        }
        if (!selectionPoint()) {
            const next = closestControl(viewport(), null, false, 1);
            setSelection(next);
            return Boolean(next);
        }
        if (selection.tagName === 'IFRAME' || typeof selection.click !== 'function') {
            return false;
        }
        if (isEditable(selection)) {
            selection.focus();
        }
        selection.click();
        return true;
    }

    function clearFocus() {
        setSelection(null);
        scrollAnchor = null;
    }

    function dismiss() {
        const screen = viewport();
        const dialogs = document.querySelectorAll('.modal.show, dialog[open]');
        const closeControl = [
            '[data-bs-dismiss="modal"]', '[data-dismiss="modal"]', '[data-dialog-close]', '.btn-close',
            'button[aria-label="Close" i]', 'button[aria-label="Schließen" i]',
            'button[title="Close" i]', 'button[title="Schließen" i]'
        ].join(',');
        for (let index = dialogs.length - 1; index >= 0; index -= 1) {
            const dialog = dialogs[index];
            if (!visibleBox(dialog, screen)) {
                continue;
            }
            for (const control of dialog.querySelectorAll(closeControl)) {
                const box = visibleBox(control, screen);
                if (box && hitPoint(control, box) && typeof control.click === 'function') {
                    clearFocus();
                    control.click();
                    return true;
                }
            }
        }
        return false;
    }

    function refresh() {
        if (selection && !selection.isConnected) {
            clearFocus();
        }
    }

    window.AniWorldTv = { navigate, activate, selectionPoint, isEditing, finishEditing, clearFocus, dismiss, refresh };
})();
