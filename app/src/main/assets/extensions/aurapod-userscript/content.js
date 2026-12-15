(function () {
  "use strict";

  function runUserScript(code) {
    if (!code || typeof code !== "string" || !code.trim()) return;
    try {
      var runner = new Function(code);
      runner();
    } catch (err) {
      try {
        console.warn("[AuraPod CustomJS]", err);
      } catch (_) {}
    }
  }

  try {
    var port = browser.runtime.connectNative("aurapod_js");
    port.onMessage.addListener(function (msg) {
      if (msg && msg.type === "RUN_USER_JS" && typeof msg.code === "string") {
        runUserScript(msg.code);
      }
    });
    port.postMessage({ type: "READY", url: window.location.href });
  } catch (_) {
    try {
      browser.runtime
        .sendNativeMessage("aurapod_js", {
          type: "GET_USER_JS",
          url: window.location.href
        })
        .then(function (resp) {
          if (resp && typeof resp.code === "string") {
            runUserScript(resp.code);
          }
        });
    } catch (_) {}
  }
})();
