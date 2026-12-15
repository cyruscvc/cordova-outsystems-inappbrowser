# Branded InAppBrowser — O11 Cordova companion (0.1.0 proof of concept)

A separate plugin ID and JS namespace. No dependency declaration, source replacement, Gradle dependency override, WebView creation, native bridge injection, method swizzling, reflection of private fields, or storage isolation opt-out. Install the official OutSystems InAppBrowser separately as usual. This branch is a standalone package, not a fork to replace the official browser; do not merge it into the upstream fork.

## Status
Experimental, not production-ready. Source-reviewed against upstream Cordova 2.2.2 (native Android AAR 2.1.1 / iOS pod 3.0.0). The source trees of the native libraries were inspected on main; exact binary layout and MABS packaging must still be validated. No Android/iOS native compilation or device testing has been completed. Unknown official plugin versions automatically open with the normal toolbar. Existing unwrapped actions remain untouched.

## Service Studio
Create a separate mobile plugin wrapper module, set its Extensibility Configurations to the pinned Git URL of this branch, and keep the original Forge InAppBrowser dependency. Build a fresh native package in a nonproduction app. For the first pilot only, create a client action with an asynchronous JavaScript node calling the companion API (device only):

```js
cordova.plugins.BrandedInAppBrowser.open(
  "https://example.com",
  { title: "Example", icon: "", closeIcon: "", start: "#E0EFEE", end: "#F5F8FA", text: "#101820", enabled: true },
  { clearCache: false, clearSessionCache: false },
  () => console.log("Browser opened"),
  err => console.error(err.code),
  { onbrowserClosed: () => console.log("Closed") }
);
```

Use client-action success/error outputs and complete the asynchronous JS node exactly once on open success or error. Handle browser lifecycle events separately; do not resolve that same node on close. Raw PNG/JPEG base64, no data URI, max 128 KiB encoded per icon, dimensions <=1024. Supply actual host app icon as closeIcon for predictable appearance. Optional sixth argument after callbacks is custom headers (the seventh argument overall); do not log credentials. The official close API remains available. For existing applications keep using the original client actions unchanged. A remote flag can set enabled:false; the wrapper then opens the normal official browser. The wrapper requires HTTPS and intentionally retains the native URL/close toolbar for fallback, forces Android isolation on API 28+, and uses top toolbar placement. No URL or cookie state is copied.

## Architecture and evidence
- Official Cordova API and storage isolation: https://github.com/OutSystems/cordova-outsystems-inappbrowser/blob/main/README.md
- Native dependencies: https://github.com/OutSystems/cordova-outsystems-inappbrowser/blob/main/plugin.xml and https://github.com/OutSystems/cordova-outsystems-inappbrowser/blob/main/src/android/build.gradle
- Android manifest declares :OSInAppBrowser and a separate same-process activity. https://github.com/OutSystems/OSInAppBrowserLib-Android/blob/main/src/main/AndroidManifest.xml
- Android router supplies the initial URL via WEB_VIEW_URL_EXTRA; native close button finishes activity and library sends close lifecycle event. https://github.com/OutSystems/OSInAppBrowserLib-Android/tree/main/src/main/java/com.outsystems.plugins.inappbrowser/osinappbrowserlib
- Android providers register Application.ActivityLifecycleCallbacks independently in each process, never instantiate a WebView; one-shot TTL config is written to private cache using atomic rename, matched to SHA-256 of initial URL, then consumed. Toolbar is replaced only when known view IDs exist and original close listener exists. Cross-origin navigation restores original toolbar on the next poll.
- iOS official plugin emits success after presentation. https://github.com/OutSystems/cordova-outsystems-inappbrowser/blob/main/src/ios/OSInAppBrowser.swift
- iOS uses a private SwiftUI hosting controller subclass whose dismiss override emits the original close callback. https://github.com/OutSystems/OSInAppBrowserLib-iOS/blob/main/Sources/OSInAppBrowserLib/RouterAdapters/OSIABWebViewRouterAdapter.swift
- iOS overlays only a measured existing top toolbar gap after matching the expected controller class and WKWebView origin. It does not change SwiftUI internals or WebView delegates. Missing/unknown geometry or cross-origin pages leave the original toolbar. This is still a private layout contract, not an official customization API.
- Android lifecycle: https://developer.android.com/reference/android/app/Application.ActivityLifecycleCallbacks
- Cordova plugin registration: https://cordova.apache.org/docs/en/latest/plugin_ref/spec.html

## Security and limits
Branded view includes current trusted origin in secondary text. Origin polling (200 ms) is only a visual guard, NOT a navigation security policy. Use only reviewed HTTPS internal apps; ordinary/authentication/external flows should use the original browser. No TLS bypass or cookie sharing. The one-shot Android config is app-private, bounded and expires after 15 seconds; concurrent native browser launches with the same URL are not supported; serialize launches. The companion does not change the existing official browser's own security behavior. Provider process initialization, view identifiers, native resource merging, iOS gap and accessibility behavior, configuration changes, app-shield compatibility and lifecycle timing require real-device verification. Browser crash or process recreation may remove branding; normal controls remain. No additional browser controls or minimization in v0.1.

## Release gates
1. Verify actual installed Cordova plugin version (not Forge wrapper version), AAR/pod and MABS runtime. Pin an audited upstream version; expand compatibility only with tests.
2. Build Android and iOS using MABS; verify manifest merge, no duplicate providers and isolated WebView data directory remains unchanged.
3. Validate branded and ordinary launch, app icon close, original close event exactly once, native back, loading/error, PDFs/files, auth redirects, background/resume, rotation, foldables, dark mode, large text and VoiceOver/TalkBack. Verify no header covers web content or obscures official controls when fallback occurs.
4. Run redirects to a different host, same-origin return, expired config, rapid repeated opens, failed native attach, upgrade to unknown official version. Confirm no private config survives as active and native URL remains visible on fallback.
5. Validate support policy and security review with OutSystems; enable only in test until approved.

No upstream files on the default branch were modified.
