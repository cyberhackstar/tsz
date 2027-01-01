// Never cache account pages, API responses, credentials, payment links or entry passes.
const offlinePage = '/connection.html';
const storeName = 'tsz-connection-v1';
self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(storeName).then((cache) => cache.add(offlinePage)));
});
self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys
            .filter((k) => k.startsWith('tsz-connection-') && k !== storeName)
            .map((k) => caches.delete(k)),
        ),
      ),
  );
});
self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url);
  if (
    event.request.mode !== 'navigate' ||
    event.request.method !== 'GET' ||
    url.origin !== self.location.origin ||
    url.pathname.startsWith('/api/')
  )
    return;
  event.respondWith(
    fetch(event.request).catch(() =>
      caches.open(storeName).then((cache) => cache.match(offlinePage)),
    ),
  );
});
