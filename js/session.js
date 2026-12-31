// FreeSail web sign-in (GitHub, through Supabase Auth). Shared by the store and
// the post page. No library: Supabase's sign-in redirect hands the tokens back
// in the address bar after '#', we keep them in this browser's localStorage and
// refresh the short-lived access token when it runs out.
//
// Usage: FS.init(API, KEY); FS.signIn(); FS.token() -> Promise<string|null>;
//        FS.user() -> {id, name, avatar} | null; FS.signOut();
//        FS.anyone(make) -> Promise<string|null>: also a guest, for rating without signing in.
(function () {
  "use strict";
  var KEY_NAME = "fs-session";
  var api = "", key = "";

  function load() { try { return JSON.parse(localStorage.getItem(KEY_NAME) || "null"); } catch (e) { return null; } }
  function save(s) { if (s) localStorage.setItem(KEY_NAME, JSON.stringify(s)); else localStorage.removeItem(KEY_NAME); }

  // The access token is a JWT; its middle part says who it's for. Read-only use,
  // for showing the name; the server checks the signature on every request.
  function claims(jwt) {
    try { return JSON.parse(atob(jwt.split(".")[1].replace(/-/g, "+").replace(/_/g, "/"))); } catch (e) { return {}; }
  }

  // Back from GitHub: "#access_token=...&refresh_token=...&expires_in=...".
  // Store it and put back the page's own #route, so the tokens don't stay in the
  // address bar (or end up in a bookmark or a shared link).
  function takeRedirect() {
    var h = new URLSearchParams(location.hash.slice(1));
    if (h.get("error_description")) {
      sessionStorage.setItem("fs-signin-error", h.get("error_description"));
    } else if (h.get("access_token") && h.get("refresh_token")) {
      var c = claims(h.get("access_token"));
      save({
        access: h.get("access_token"), refresh: h.get("refresh_token"),
        expires: Math.floor(Date.now() / 1000) + Number(h.get("expires_in") || 3600),
        user: {
          id: c.sub,
          name: (c.user_metadata && (c.user_metadata.user_name || c.user_metadata.full_name || c.user_metadata.name)) || c.email || "you",
          avatar: (c.user_metadata && c.user_metadata.avatar_url) || "",
        },
      });
    } else {
      return;
    }
    var back = sessionStorage.getItem("fs-return") || "";
    sessionStorage.removeItem("fs-return");
    history.replaceState(null, "", location.pathname + location.search + back);
  }

  // A new access token for a session that ran out; null if the session is gone.
  function refresh(s) {
    return fetch(api + "/auth/v1/token?grant_type=refresh_token", {
      method: "POST", headers: { "apikey": key, "content-type": "application/json" },
      body: JSON.stringify({ refresh_token: s.refresh }),
    }).then(function (r) {
      if (r.status >= 500 || r.status === 429) throw new Error("HTTP " + r.status);   // their trouble, not ours
      return r.ok ? r.json() : null;
    }).then(function (d) {
      if (!d || !d.access_token) return null;
      s.access = d.access_token; s.refresh = d.refresh_token;
      s.expires = Math.floor(Date.now() / 1000) + Number(d.expires_in || 3600);
      return s;
    });
  }
  function fresh(s) { return s.expires - 60 > Date.now() / 1000; }

  var refreshing = null;
  function token() {
    var s = load();
    if (!s) return Promise.resolve(null);
    if (fresh(s)) return Promise.resolve(s.access);
    if (!refreshing) {
      refreshing = refresh(s).then(function (n) {
        refreshing = null;
        save(n);   // null: signed out elsewhere, or expired
        return n && n.access;
      }).catch(function () { refreshing = null; return s.access; }); // offline: let the request fail normally
    }
    return refreshing;
  }

  // For rating without signing in: an account without a name, like the one every TV has. It lives in
  // this browser only and is made at the first rating, never by just looking at a page.
  var GUEST = "fs-guest", guesting = null;
  function loadGuest() { try { return JSON.parse(localStorage.getItem(GUEST) || "null"); } catch (e) { return null; } }
  function keepGuest(s) { localStorage.setItem(GUEST, JSON.stringify(s)); return s.access; }
  function newGuest() {
    return fetch(api + "/auth/v1/signup", {
      method: "POST", headers: { "apikey": key, "content-type": "application/json" }, body: "{}",
    }).then(function (r) { if (!r.ok) throw new Error(r.status === 429 ? "guest_rate_limited" : "guest_failed"); return r.json(); }).then(function (d) {
      return keepGuest({ access: d.access_token, refresh: d.refresh_token, expires: Math.floor(Date.now() / 1000) + Number(d.expires_in || 3600) });
    });
  }
  // The signed-in person, else this browser's guest; with `make`, a new guest if there is none.
  function anyone(make) {
    if (load()) return token().then(function (t) { return t || anyone(make); });
    if (guesting) return guesting;
    var g = loadGuest();
    if (g && fresh(g)) return Promise.resolve(g.access);
    if (!g && !make) return Promise.resolve(null);
    guesting = (g ? refresh(g).then(function (n) {
      if (n) return keepGuest(n);
      localStorage.removeItem(GUEST);
      return make ? newGuest() : null;
    }) : newGuest());
    var done = function () { guesting = null; };
    guesting.then(done, done);
    return guesting;
  }

  window.FS = {
    init: function (a, k) {
      api = a.replace(/\/$/, ""); key = k; takeRedirect();
      // If the sign-in comes back to a page that's already open, only the #... part
      // changes and nothing reloads. This listener runs before the page's own.
      window.addEventListener("hashchange", takeRedirect);
    },
    user: function () { var s = load(); return s ? s.user : null; },
    token: token,
    anyone: anyone,
    // Whose link this browser came through (?ref=, decision 0031). Stays here for 30 days, and is only sent on if that app is rated.
    from: function (code, ref) {
      var all = {}, old = Date.now() - 30 * 864e5;
      try { all = JSON.parse(localStorage.getItem("fs-from")) || {}; } catch (e) {}
      Object.keys(all).forEach(function (c) { if (!(all[c][1] > old)) delete all[c]; });
      if (ref === undefined) return all[code] && all[code][0];
      if (ref) all[code] = [ref, Date.now()]; else delete all[code];
      try { localStorage.setItem("fs-from", JSON.stringify(all)); } catch (e) {}
    },
    // The code for this account's own links; null without an account.
    myRef: function () {
      return anyone(false).then(function (jwt) {
        if (!jwt) return null;
        var id = JSON.parse(atob(jwt.split(".")[1].replace(/-/g, "+").replace(/_/g, "/"))).sub;
        return fetch(api + "/rest/v1/users?select=ref_code&id=eq." + id, { headers: { "apikey": key, "authorization": "Bearer " + jwt } })
          .then(function (r) { return r.ok ? r.json() : []; }).then(function (d) { return d[0] ? d[0].ref_code : null; });
      }).catch(function () { return null; });
    },
    // Remembers where to come back to (the page's own #route) and goes to GitHub.
    signIn: function () {
      sessionStorage.setItem("fs-return", location.hash.indexOf("access_token") >= 0 ? "" : location.hash);
      var back = location.origin + location.pathname + location.search;
      location.href = api + "/auth/v1/authorize?provider=github&redirect_to=" + encodeURIComponent(back);
    },
    signOut: function () {
      var s = load();
      save(null);
      if (s) fetch(api + "/auth/v1/logout", { method: "POST", headers: { "apikey": key, "authorization": "Bearer " + s.access } }).catch(function () {});
    },
    signInError: function () { var e = sessionStorage.getItem("fs-signin-error"); sessionStorage.removeItem("fs-signin-error"); return e; },
  };
})();
