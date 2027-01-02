// Never cache account pages, API responses, credentials, payment links or entry passes.
const offlinePage = '/connection.html';
const crest = '/tsz.svg';
const storeName = 'tsz-connection-v2';
self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(storeName).then((cache) => cache.addAll([offlinePage, crest])));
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
self.addEventListener('push', (event) => {
  let note = {};
  try {
    note = event.data.json();
  } catch {
    // An unreadable message still has to show something.
  }
  event.waitUntil(
    self.registration.showNotification(note.title || 'Club update', {
      body: note.body || '',
      icon: '/club-192.png',
      data: { url: note.url },
    }),
  );
});
self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  // Only ever open pages of this app.
  const path = String(event.notification.data?.url || '');
  event.waitUntil(self.clients.openWindow(path.startsWith('/app/') ? path : '/app/home'));
});
self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url);
  if (event.request.method === 'GET' && url.href === self.location.origin + crest) {
    event.respondWith(
      fetch(event.request).catch(() => caches.open(storeName).then((cache) => cache.match(crest))),
    );
    return;
  }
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
