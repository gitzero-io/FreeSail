// "Send to my TV" (decision 0022), for the store, the page behind a shared link and the page that links a TV.
// Linking a TV gives this browser a secret token for that one TV, kept in localStorage. No account is needed.
//
// Usage: FS.tv.init(API, KEY); FS.tv.linked(); FS.tv.link(code) -> Promise<boolean>;
//        FS.tv.send(app id) -> Promise; FS.tv.check() -> Promise<boolean>; FS.tv.forget() -> Promise.
// A failed promise's message can be shown as it is; "tv_not_linked" means: link again.
FS.tv = (function () {
  "use strict";
  var NAME = "fs-tv", api = "", key = "";
  var ERRORS = {
    app_not_for_tv: "This app can't be installed on a TV.",
    tv_send_rate_limited: "That's a lot of apps. Try again in an hour.",
    tv_link_rate_limited: "Too many wrong codes. Try again in 10 minutes.",
  };
  function token() { try { return localStorage.getItem(NAME); } catch (e) { return null; } }
  function keep(t) { try { if (t) localStorage.setItem(NAME, t); else localStorage.removeItem(NAME); } catch (e) { /* no site data */ } return token() === t; }
  function call(fn, body) {
    return fetch(api + "/rest/v1/rpc/" + fn, {
      method: "POST", headers: { "apikey": key, "authorization": "Bearer " + key, "content-type": "application/json" }, body: JSON.stringify(body),
    }).catch(function () { throw new Error("No connection. Check it and try again."); }).then(function (r) {
      return r.text().then(function (t) {
        var d = null; try { d = t ? JSON.parse(t) : null; } catch (e) { /* not JSON */ }
        if (r.ok) return d;
        var m = d && d.message;
        if (m === "tv_not_linked") { keep(null); throw new Error(m); }
        throw new Error(ERRORS[m] || "That didn't work. Try again.");
      });
    });
  }
  // What the TV calls this browser: "Chrome on Mac".
  function browser() {
    var u = navigator.userAgent;
    var b = /Edg\//.test(u) ? "Edge" : /OPR\//.test(u) ? "Opera" : /SamsungBrowser/.test(u) ? "Samsung Internet" : /Firefox|FxiOS/.test(u) ? "Firefox" : /Chrome|CriOS/.test(u) ? "Chrome" : /Safari/.test(u) ? "Safari" : "Browser";
    var s = /iPhone/.test(u) ? "iPhone" : /iPad/.test(u) || (/Macintosh/.test(u) && navigator.maxTouchPoints > 1) ? "iPad" : /Android/.test(u) ? "Android" : /Windows/.test(u) ? "Windows" : /CrOS/.test(u) ? "Chromebook" : /Mac/.test(u) ? "Mac" : /Linux/.test(u) ? "Linux" : "";
    return s ? b + " on " + s : b;
  }
  return {
    init: function (a, k) { api = a.replace(/\/$/, ""); key = k; },
    linked: function () { return !!token(); },
    browser: browser,
    link: function (code) {
      return call("link_tv", { p_code: code, p_browser: browser() }).then(function (t) {
        if (!t) return false;
        var old = token();
        if (!keep(t)) { call("forget_tv", { p_token: t }).catch(function () {}); throw new Error("This browser doesn't let FreeSail remember your TV. Allow site data and try again."); }
        if (old) call("forget_tv", { p_token: old }).catch(function () {});
        return true;
      });
    },
    // Whether the TV still knows this browser. Unlinked on the TV: forgotten here too.
    check: function () { return token() ? call("tv_linked", { p_token: token() }).then(function (yes) { if (yes === false) keep(null); return yes; }) : Promise.resolve(false); },
    send: function (appId) { return token() ? call("send_to_tv", { p_token: token(), p_app_id: appId }) : Promise.reject(new Error("tv_not_linked")); },
    forget: function () { return call("forget_tv", { p_token: token() }).then(function () { keep(null); }); },
  };
})();
