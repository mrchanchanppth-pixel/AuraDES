(function () {
  "use strict";

  var injected = false;

  function runInPage(jsSource) {
    try {
      var el = document.createElement("script");
      el.textContent = jsSource;
      (document.head || document.documentElement).appendChild(el);
      el.remove();
    } catch (_) {}
  }

  function showErudaPanel() {
    var initCall =
      "(function(){" +
      "if(window.eruda){" +
      "  if(!window.__auraErudaInit){" +
      "    window.__auraErudaInit=true;" +
      "    window.eruda.init({" +
      "      tool:['console','network','elements','resources','info']," +
      "      useShadowDom:true," +
      "      autoScale:true," +
      "      defaults:{displaySize:48,transparency:0.96,theme:'Dark'}" +
      "    });" +
      "  }" +
      "  window.eruda.show();" +
      "}" +
      "})();";

    if (injected) {
      runInPage(initCall);
      return;
    }

    function mountScript() {
      if (injected) {
        runInPage(initCall);
        return;
      }
      injected = true;
      try {
        var script = document.createElement("script");
        script.src = browser.runtime.getURL("eruda.js");
        script.onload = function () {
          runInPage(initCall);
          script.remove();
        };
        script.onerror = function () {
          injected = false;
          script.remove();
        };
        (document.head || document.documentElement).appendChild(script);
      } catch (_) {
        injected = false;
      }
    }

    if (document.documentElement) {
      mountScript();
    } else {
      document.addEventListener("DOMContentLoaded", mountScript, { once: true });
    }
  }

  function hideErudaPanel() {
    runInPage(
      "(function(){if(window.eruda){try{window.eruda.destroy();}catch(e){}}window.__auraErudaInit=false;})();"
    );
    injected = false;
  }

  try {
    var port = browser.runtime.connectNative("aurapod_devtools");
    port.onMessage.addListener(function (msg) {
      if (!msg || msg.type !== "SET_DEVTOOLS") return;
      if (msg.enabled) {
        showErudaPanel();
      } else {
        hideErudaPanel();
      }
    });
    port.postMessage({ type: "CONTENT_READY", url: window.location.href });
  } catch (_) {}
})();
