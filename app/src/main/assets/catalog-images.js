((token, urls) => {
  const previous = window.__mlCoverBatch;
  if (previous?.token !== token) {
    for (const job of Object.values(previous?.jobs || {})) job.controller.abort();
    window.__mlCoverBatch = {token, jobs: {}};
  }
  const batch = window.__mlCoverBatch;
  for (const url of urls) {
    if (batch.jobs[url]) continue;
    const controller = new AbortController();
    const job = batch.jobs[url] = {controller, state: 'loading'};
    (async () => {
      let objectUrl = '', image;
      try {
        if (new URL(url).origin !== location.origin) throw new Error('Origin changed');
        const response = await fetch(url, {credentials: 'same-origin', signal: controller.signal});
        if (!response.ok || new URL(response.url).origin !== location.origin
            || !/^image\//i.test(response.headers.get('Content-Type') || '')) throw new Error('Not an image');
        const blob = await response.blob();
        if (blob.size > 8 * 1024 * 1024 || controller.signal.aborted) throw new Error('Image unavailable');
        objectUrl = URL.createObjectURL(blob);image = new Image();
        await new Promise((resolve, reject) => {
          const abort = () => reject(new DOMException('Aborted', 'AbortError'));
          controller.signal.addEventListener('abort', abort, {once: true});
          image.onload = () => {controller.signal.removeEventListener('abort', abort);resolve();};
          image.onerror = () => {controller.signal.removeEventListener('abort', abort);reject(new Error('Image decode failed'));};
          image.src = objectUrl;
          if (controller.signal.aborted) abort();
        });
        if (controller.signal.aborted || batch !== window.__mlCoverBatch) return;
        const canvas = document.createElement('canvas');
        const scale = Math.min(190 / image.naturalWidth, 260 / image.naturalHeight, 1);
        canvas.width = Math.max(1, Math.round(image.naturalWidth * scale));
        canvas.height = Math.max(1, Math.round(image.naturalHeight * scale));
        canvas.getContext('2d').drawImage(image, 0, 0, canvas.width, canvas.height);
        job.data = canvas.toDataURL('image/jpeg', .72).split(',')[1];job.state = 'ready';
      } catch (error) {
        if (!controller.signal.aborted && batch === window.__mlCoverBatch) job.state = 'failed';
      } finally {
        if (image) {image.onload = image.onerror = null;image.src = 'data:,';}
        if (objectUrl) URL.revokeObjectURL(objectUrl);
      }
    })();
  }
  return true;
})
