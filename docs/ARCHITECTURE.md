# Architecture

Magazine Library is a small, dependency-free Android client. It requests the selected magazine
results through the system WebView's session, renders response data in native views, and
downloads PDFs with its own session-aware downloader.

```text
MainActivity
├── NativeCatalog ── CatalogRequests ── WebView (selected response only)
│   ├── catalog-request.js (same-origin browser fetch)
│   ├── catalog.js (HTML response → native view data)
│   └── CatalogImages ── catalog-images.js ── same WebView session for covers
│       └── CatalogCover (native states) + one native decoder worker
├── Library / Downloads / Settings (native views, SQLite via Store)
├── DownloadService (foreground worker)
│   └── Files (transfers, PDF validation, covers, publishing)
├── StorageCleanupActivity (private unfinished-output management)
└── ReaderActivity (PdfRenderer)
```

Local-library search dispatches immediately to LibraryPane's existing query worker.
Its generation advances with each text change, so a delayed older result cannot become
the settled result for a newer term. Native rows remain recycled; covers decode on workers.
This local search does not request website catalog pages or share the site's session data.

## Activities and navigation

`MainActivity` owns four tabs: Discover, Library, Downloads and Settings. Discover is a
`LinearLayout` stack; the WebView is kept alive behind it because the site session and the
selected response are the data source. Reader, unfinished-output cleanup and About are
separate activities. Cleanup is reached from Settings, preserving the four primary tabs.

`NativeCatalog` builds the Discover UI and asks the WebView for the page the user selected:
search, category, month, detail, previous/next page or page jump. It never crawls or
pre-fetches the site. It caches the last eight parsed responses in memory and renders cards,
covers and PDF buttons from the selected response.

The first route opens a real document to establish the browser session. Subsequent list
operations use `CatalogRequests` and `catalog-request.js` for one same-origin browser fetch;
they do not navigate another document and repeat its request. Search, category, month and
page selection are sent to the server. A newer operation aborts and invalidates the old one.

Catalog position uses the selected magazine/PDF identity and relative points within its
card and viewport. This keeps the same issue visible when column count or text size changes.
Sixteen recent route anchors are saved with Activity state; legacy pixel positions remain a
fallback when a saved item is absent. An explicit sort change still returns to the top.

Cover loading follows the browser document lifecycle. A restored snapshot can display its
cards immediately, while uncached covers stay queued until the document has produced valid
catalog data. Navigation aborts the old image batch and preserves its pending weak targets;
readiness resumes them with fresh timers. Changing results discards old bindings. A genuine
image failure remains an explicit local retry. Batch cancellation checks its generation
token so an old callback cannot abort a newer document's image jobs.

`catalog.js` reads either that detached HTML response or a loaded document. It returns the
heading, categories, cover URL, date, description, PDF anchors, navigation options and
pagination state as JSON. Detached responses never execute their scripts. The app does not
assume the website exposes a complete JSON listing API, nor request every page to implement
search. No JavaScript interface is exposed to the page.

Details keep a real document for the site's PDF preparation handlers. Actual verification
markup falls back to a visible browser under a verification card: the card explains the manual
step, polls the document for challenge markers, flushes cookies and resumes the interrupted
catalog request or download. "I have finished" forces an immediate check. Ordinary network
errors retain the native results and offer retry. See
[transport boundaries](CATALOG-TRANSPORT.md).

## Downloads

`DownloadService` is a foreground service with a single worker. Tasks are persisted in
`library.db` as `queued`, `running`, `paused`, `waiting`, `auth`, `ready` or `failed`.

- Each request reads cookies for that exact URL from the WebView's `CookieManager` and stores
  `Set-Cookie` responses back. Cookies never cross hosts and are not written to SQLite.
- Redirects are followed manually (max 12 hops). VK preview pages are reported as `waiting`,
  not as a verification failure; Cloudflare challenge markers become `auth`.
- If the server provides `ETag`/`Last-Modified` and accepts `Range`, interrupted transfers
  resume. Otherwise the file restarts.
- A completed transfer is validated (`%PDF-` header plus `PdfRenderer` page count), a JPEG
  cover is rendered, and the file is published to `Downloads/Magazine Library` or the
  user-selected folder. Validation failures never publish a file.
- Notifications show progress; the app can be closed while downloads continue.

Task details expose the next action directly for paused, failed, waiting, authentication and
completed states. Before acting, the dialog fetches the current task again: a removed task
closes the dialog, while a changed state reopens its current details. This prevents an old
Continue control from starting a task that now needs manual verification. The existing
Awaiting save actions remain in the same position.

Copy address is a wrapping full-width control inside the scrollable dialog body; Close is
the single native footer action. This keeps both reachable in a short window at large text.
Copy keeps the detail open. API 33+ uses the platform clipboard feedback, with an app toast
retained on earlier supported versions.

## Storage

`Store` (SQLite, schema version 5) keeps one row per download/library item: title, series,
status, byte counts, output URI, folder grant, ETag, user agent, last verification URL,
original and resolved links, reading page, page count, and whether the download record is
hidden. Recovery transfers also retain the original book ID and URI snapshot. A validated
replacement is merged into that same book in a transaction, while history keeps its transfer
row. The library excludes recovery transfer rows. Cookies and page content are never stored.

`Files` uses private app storage for `.part` files, MediaStore Downloads or a SAF document for
output, and the cache directory for covers. Backup and device transfer are disabled.

## Interrupted output saving

`PendingSave` reserves each newly created destination in an app-private AtomicFile before
copying PDF bytes. A retry into the same destination truncates and rewrites that reserved
output, instead of creating another document. The reservation is removed only after the
library publication commits. Cancelled tasks reclaim their owned pending output.

Startup recovery distinguishes validated, complete local PDFs from unfinished transfers:
the former become Awaiting save, retaining their bytes and exposing folder/save actions.
Changing destination first tries to remove the old partial output. If its grant is no
longer available, the private ownership record is deferred so saving elsewhere can proceed.
Reclamation is retried for the owning task when its destination becomes authorized again.
Settings exposes the local deferred-output count and a private cleanup page, even after
the owning download has been removed. Each entry supports deleting its tracked output or
removing only the private record while retaining the physical file. Cleanup rechecks library
URI references immediately before deletion; a library PDF is retained. Same-named documents
are not enumerated or selected as deletion targets.

An unavailable folder opens the system tree picker. The returned content URI must match
the original provider and tree ID, contain no query/fragment and include write permission.
Selecting another folder keeps the file/record and does not persist that unrelated grant.
The default download directory is unchanged. Only newly borrowed grant modes are released,
and only after no destination, library item or deferred record still uses that tree.
Picker identity, active action, record-only intent, list position and confirmation dialogs
survive recreation; an outstanding system picker can return after ordinary process death.

Reservation and cleanup I/O use per-task locks off the UI thread. Different tasks do not
hold a single global monitor during provider calls. The cleanup Activity is unexported;
internal change events use a non-exported receiver on API 33+ and a signature permission on
older supported versions. No nested intent from the picker result is forwarded.
The provider-create/private-journal gap and device power loss are separate untested cases.

## Reader

`ReaderActivity` uses `PdfRenderer` on one background thread. Page aspect ratios are measured
once so continuous mode can lay out offsets before pages render.

- Single-page mode renders at up to 8 megapixels, supports pinch zoom, double-tap reset and
  horizontal swipe.
- Continuous mode renders visible and adjacent pages only, keeping at most 8 bitmaps or 24 MB.
  It supports fling, pinch zoom and page tracking while scrolling.
- Reading progress is written to SQLite on every page change and restored on reopen.
- Normalized PDF coordinates retain the content point across resize, mode changes and
  ordinary process death. Jump-editor state separately retains text, selection, focus,
  keyboard visibility and validation. Selection is clamped to the restored text, and the
  IME request waits for the dialog's window focus. A fresh jump selects the current page;
  a deliberately hidden keyboard stays hidden after recovery. Inline validation also marks
  the input accessibility node invalid and exposes its error; editing clears that state.

## Selected document recovery

Selected replacement PDFs have their own app-private pending state in `FileRecovery`.
Before validation copying starts, an AtomicFile records the book, original URI, selected
content URI and operation token. Reader startup checks it on the worker and resumes the
selection when the original URI still matches. A completed/stale record is resolved against
the current book. Publication checks the latest token and the existing conditional relink;
reader generations reject old callbacks.

Pending choices count as references when releasing persisted read access. Completing,
cancelling or deleting a book removes its pending record and releases access only after
checking the library, selected destination and remaining pending choices. Validation copies
are registered while a worker uses them; retries can prune old process leftovers without
deleting another live worker's copy. The selected-file status is distinct from ordinary
opening. This does not cover the normal reader's non-seekable fallback-copy interruption.

## Localization

English is the default resource set. `values-zh-rCN`, `values-ja`, `values-ko` and
`values-ru` mirror it. On Android 13+ the app uses the platform per-app locale API and
`res/xml/locales_config.xml`; before that, `LocaleHelper` wraps the base context with the saved
locale. `T.s()` reads application-level strings for services and file helpers, so a language
change updates notifications and errors as well as activities.

## Security boundaries

- HTTPS-only navigation and downloads; certificate errors cancel the connection.
- No JavaScript bridge, no file/content access in the WebView, no mixed content.
- The user completes any site verification manually in the WebView; the app never solves a
  CAPTCHA. It only detects that the challenge has cleared and continues the interrupted work.
- External links from the About screen open in the user's browser; the app does not load
  untrusted local files.
- The community signing key is public by design and only guarantees sideload upgrade
  continuity.

## Known limits

- The extractor depends on the site's current markup; when it changes, the Website button
  remains as a fallback.
- `blob:` downloads, password-protected PDFs, batch crawling, OCR and full-text search are not
  supported.
- Series grouping uses title prefixes plus month/issue heuristics and can be corrected by hand.
- Cloudflare verification can still appear; it is a manual step by design. The verification
  card keeps the browser session, so a passed challenge is reused by the native request and by
  the downloader.


## Missing-file recovery

The reader replaces an opening-error dead end with a scrollable recovery screen. Users can
select a PDF with `ACTION_OPEN_DOCUMENT`, retry access, or open the original magazine page.
Selected files receive only a persisted read grant; cancellation and failed validation keep
the original record. A valid replacement keeps the book ID, personal title/collection and
reading place, clamping to the last page only when the new PDF is shorter. Read-only linked
files allow a library-title rename without renaming the external document. Unused exact
read grants are released when no book/folder reference needs them.

Original-page recovery displays its target book and asks the user to confirm the selected
PDF link. A separate persisted transfer leaves the original book intact until publishing
succeeds. Publication preserves current personal metadata and checks the original URI
snapshot so another file choice cannot be overwritten by an older recovery. Deleting the
original book also removes its recovery tasks. Recovery context and the selected-link
confirmation survive Activity recreation; actual process death remains a separate audit.


## Discovery covers

CatalogCover reserves a stable image area and labels loading, missing and retry states.
Queued jobs use static feedback; at most four active jobs can animate, and reduced-motion
mode uses text throughout. The retry target identifies its book and keeps the current card.
CatalogImages retains an 8MiB bitmap cache and weak view references. Browser fetches use
same-origin credentials and AbortController; resetting a route aborts its outstanding jobs.
The browser scales each image to 190×260 or smaller, then one magazine-covers worker decodes
the native bitmap. Generation and bound-URL checks reject late images. Response scripts
are never executed, and an ordinary image failure does not initiate website verification.


## Discovery editors and Back

The month field advertises date input and the local option filter advertises list-filter
input. Text, selection, focus, error and keyboard visibility still survive recreation.
Floating input reserves space beside text and below the field for its toolbar/candidates;
normal spacing returns when the IME hides. A handwriting transition can retain the old
visible frame, so the centered dialog's physical position is checked against task bounds.
Short docked-keyboard windows place Close beside the field and hide the whole single-child
footer wrapper, preserving list space. Hidden-IME layout uses task height before returning
to wrap-content sizing, avoiding a stale constrained frame.

The application explicitly enables platform Back callbacks. MainActivity registers its
existing navigation at default priority. Editor dialogs own an overlay-priority callback
for their visible lifetime: visible IME hides first, otherwise the dialog cancels. Dismissal
unregisters it; API <33 retains the guarded key fallback. There is no handwriting opt-out or
system input-method preference change. Platform guidance:
[Dialog Back dispatch](https://developer.android.com/reference/android/app/Dialog#getOnBackInvokedDispatcher())
and [predictive Back](https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture).
