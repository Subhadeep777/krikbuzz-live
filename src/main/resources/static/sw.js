"use strict";

const CACHE = "krikbuzz-pwa-v1";

const ASSETS = [
    "/offline-scorecard.html",
    "/manifest.webmanifest",
    "/images/pwa-192.png",
    "/images/pwa-512.png"
];

self.addEventListener("install", event => {
    event.waitUntil(
        caches.open(CACHE)
            .then(cache => cache.addAll(ASSETS))
            .then(() => self.skipWaiting())
    );
});

self.addEventListener("activate", event => {
    event.waitUntil(
        caches.keys()
            .then(keys => Promise.all(
                keys
                    .filter(key =>
                        key.startsWith("krikbuzz-pwa-") &&
                        key !== CACHE
                    )
                    .map(key => caches.delete(key))
            ))
            .then(() => self.clients.claim())
    );
});

self.addEventListener("fetch", event => {

    const request = event.request;
    const url = new URL(request.url);

    if (
        request.method !== "GET" ||
        url.origin !== self.location.origin
    ) return;

    const isAppPage = [
        "/",
        "/index.html",
        "/offline-scorecard.html"
    ].includes(url.pathname);

    if (request.mode === "navigate" && isAppPage) {
        event.respondWith(
            fetch(request).catch(async () => {
                const cache = await caches.open(CACHE);
                return cache.match("/offline-scorecard.html");
            })
        );
        return;
    }

    if (ASSETS.includes(url.pathname)) {
        event.respondWith(
            caches.open(CACHE).then(async cache => {
                return await cache.match(url.pathname)
                    || fetch(request);
            })
        );
    }
});