"use strict";

browser.webRequest.onBeforeRequest.addListener(
    request => globalThis.AniWorldSiteContentFilter.blocks(request.url) ? {cancel: true} : {},
    {urls: ["http://*/*", "https://*/*"]},
    ["blocking"]
);
