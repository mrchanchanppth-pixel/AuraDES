(function () {
  "use strict";

  var devToolsEnabled = false;

  try {
    var port = browser.runtime.connectNative("aurapod_devtools");
    port.onMessage.addListener(function (msg) {
      if (msg && msg.type === "SET_DEVTOOLS") {
        devToolsEnabled = Boolean(msg.enabled);
      }
    });
    port.postMessage({ type: "BG_READY" });
  } catch (_) {}

  // Strip Content-Security-Policy strictly while Developer Tools is explicitly toggled ON
  // so the bundled offline Eruda panel can inspect strict-CSP sites (YouTube, GitHub, etc.).
  try {
    browser.webRequest.onHeadersReceived.addListener(
      function (details) {
        if (!devToolsEnabled || !details.responseHeaders) {
          return {};
        }
        var filtered = details.responseHeaders.filter(function (header) {
          var name = (header.name || "").toLowerCase();
          return (
            name !== "content-security-policy" &&
            name !== "content-security-policy-report-only"
          );
        });
        return { responseHeaders: filtered };
      },
      { urls: ["<all_urls>"], types: ["main_frame", "sub_frame"] },
      ["blocking", "responseHeaders"]
    );
  } catch (_) {}
})();
