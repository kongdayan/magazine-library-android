# Catalog response transport

Discover requests only the route selected by the user. Search, category, publication month
and pagination are sent to the site's server; the app never enumerates all pages or builds
a local copy of the site's catalog. Sorting is explicitly limited to the displayed results.

The user's 26 October clarification retains this contract: use the selected page's response
for native presentation rather than fetching every catalog page. A source and installed-APK
identity review confirmed that 1.5.15 already implements it. The existing frozen-artifact
request-count and real-site evidence is linked in the
[review record](ux-evidence/20261026-selected-response-review.json); this review did not run
another catalog workflow or change the APK.

The first route loads in the existing WebView to establish its ordinary browser session.
Subsequent list requests use same-origin `fetch` in that WebView, with its browser-managed
cookies. `catalog.js` extracts the returned HTML into a small object, which Java renders
as native cards and controls. No response scripts are executed. The extractor resolves
relative links against the response URL, not the WebView's current document.

The current site returns complete search cards in HTML. Its `ajax-search.js` uses
`bimber_search` for search previews; that preview is not treated as a complete paginated
catalog. A separate JSON listing API is not assumed.

Only one request is active. A new search aborts the previous fetch and invalidates its
callbacks. At most eight parsed responses and sixteen scroll positions are retained in
memory. Next-page links are followed only after the user selects them. Visible covers use
the existing browser session and bounded image cache.

Magazine details load as real documents so the site's PDF preparation handlers still work.
The Website action opens the selected native route in the browser. A response containing
actual verification markup falls back to normal navigation, where the user can complete
verification manually. Network errors and HTTP failures show recovery controls and retain
previous results; they are not classified as authentication requirements.

The response transport is restricted to the exact current origin. Unsupported responses,
non-HTML results, cross-origin redirects and changed markup fall back to ordinary WebView
navigation. No TLS errors are ignored and no session identifier is written into the app's
catalog records or logs.

Selected-request confirmation on 25 October 2026 used the installed 1.5.8 release APK on
`emulator-5554`. Controlled requests confirmed one page-two request, no automatic further
pagination, stale-response rejection, detached-script isolation and retry without forced
authentication. The real site returned 12 Home Networking search results, its selected PDF
anchor title and page two while search/paging retained the browser document. This was not
a new phone UI test or a real Cloudflare challenge. The app APK, records, PDFs and app
preferences were unchanged; the test sidecar and owned fixtures were removed.
See the [verification record](ux-evidence/20261025-selected-request-confirmation.json) and
[native search capture](ux-evidence/20261025-selected-request-search.png). Cover image
completion was not an assertion in this transport check.


From 1.5.10, cover requests use the same browser-session origin with AbortController and a
four-job limit, rather than launching every cover at once. Retry is local to the image;
route reset aborts the old batch. Native Base64/bitmap work runs on one decoder worker.
This does not enumerate result pages or create a separate cookie/session transport.

The final 1.5.11 SDK artifact repeats the real selected-response check: twelve search
cards, twelve loaded native covers, detail PDF anchors and explicit page two. Search and
paging keep the browser document unchanged, and the strict request gate still rejects
automatic page traversal. See [round 12 evidence](ux-evidence/20261025-r12-verification.json).
The final fixed artifact has not yet been reinstalled on the disconnected physical phone.

From 1.5.12, uncached cover work waits until the browser document is ready. Navigation
pauses its pending targets and aborts only the old batch; accepting the selected response
resumes those targets. This changes image lifecycle handling, not the one-selected-page
transport or the user-driven Cloudflare boundary.


The 1.5.13 SDK artifact reconfirms this selected-request design after catalog-editor fixes:
real search returns 12 native cards and 12 loaded covers, details expose the clicked PDF
anchor title, and explicit page two keeps the browser document. The strict fixture gate
still observes one page-two request and no page-three traversal. Date input and dialog
Back changes add no catalog fetches. See [round 14](ux-evidence/20261026-r14-verification.json).


Version 1.5.15 retains the selected-response transport after input/Back fixes. Its frozen
SDK artifact passes explicit page two with one selected request, no page-three traversal,
stale-response rejection and real search/detail/page two with 12 loaded native covers.
System Back from website returns to native results. No list enumeration or independent
cookie transport was added. See [round 15](ux-evidence/20261026-r15-verification.json).

The 1.5.16 reader-state change leaves this transport unchanged. Its frozen SDK artifact
passes the 17 host-asserted integration checks, including selected page two, no automatic
further pagination and stale-response rejection. The real-site workflow was not repeated
in this reader-focused round. See [round 16](ux-evidence/20261026-r16-verification.json).

The 1.5.17 output-saving change also retains this selected-response contract. All 17 strict
integration gates pass against its frozen SDK artifact, including one selected page-two
request and no further traversal. Its storage/process fixtures do not fetch catalog pages;
the real-site workflow was not repeated. See [round 17](ux-evidence/20261026-r17-verification.json).

The 1.5.21 local-library search change leaves this transport unchanged. Its exact frozen
SDK artifact passes all 17 strict UX gates, including the selected-response page-two
request and no further automatic traversal. No real-site workflow is repeated in this
local-search round. See [round 21](ux-evidence/20261026-r21-verification.json).
