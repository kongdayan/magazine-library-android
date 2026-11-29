((id, url, extract) => {
  // A request made by the browser keeps its ordinary cookies and network context.
  // Never execute scripts from this detached response or enumerate its next links.
  if (new URL(url).origin !== location.origin || !window.fetch) return false;
  window.__mlCatalogFetch?.controller.abort();
  const controller = new AbortController();
  const job = window.__mlCatalogFetch = {id, controller, state: 'loading'};
  fetch(url, {credentials: 'same-origin', signal: controller.signal,
    headers: {'Accept': 'text/html'}}).then(async response => {
    if (new URL(response.url).origin !== location.origin) {
      job.state = 'navigate'; return;
    }
    if (!/text\/html/i.test(response.headers.get('Content-Type') || '')) {
      job.state = 'navigate'; return;
    }
    const html = await response.text();
    if (html.length > 2 * 1024 * 1024) { job.state = 'navigate'; return; }
    const page = extract(new DOMParser().parseFromString(html, 'text/html'), response.url);
    // Only actual challenge content opens verification. HTTP/network failures do not.
    if (page.challenge) { job.state = 'navigate'; return; }
    if (!response.ok) { job.state = 'error'; return; }
    if (!page.detail && !page.empty && !page.items?.length) {
      job.state = 'navigate'; return;
    }
    job.data = page;
    job.state = 'ready';
  }).catch(error => { if (error.name !== 'AbortError') job.state = 'error'; });
  return true;
})
