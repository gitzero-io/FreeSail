// The box with the stars and reviews, for the store and the page behind a shared link.
// Its look: ../css/reviews.css. Needs session.js, for FS.anyone.
//
// Usage: FS.reviews({ api, key, h, btn, ic, ago, many, rest, changed }).box(app, reviews, split) -> an element.
//        The page hands over its own helpers; changed(app) runs after new numbers came in.
//        code: the app's short code, when the app the page has doesn't include it.
FS.reviews = function (o) {
  "use strict";
  var h = o.h, btn = o.btn, ic = o.ic, ago = o.ago, many = o.many, rest = o.rest;

  // How the ratings split over the stars, five first.
  function breakdown(split, total) {
    return h("div", { class: "split5" }, [5, 4, 3, 2, 1].map(function (s) {
      var n = split.filter(function (x) { return x.stars === s; }).map(function (x) { return x.ratings; })[0] || 0;
      return h("div", { "aria-label": many(s, "star") + ": " + many(n, "rating") }, h("span", { text: s }), h("i", null, h("b", { style: "width:" + (total ? 100 * n / total : 0) + "%" })));
    }));
  }
  // ---- Ratings and reviews: what others wrote, and your own. One press on a star saves it, without an account
  // (decision 0014). Words go the way the phone page's do, so they pass the same filter.
  var REVIEW_ERRORS = {
    review_app_gone: "That app isn't on FreeSail any more.",
    rating_rate_limited: "Too many ratings just now. Try again later.", guest_rate_limited: "Too many new visitors from your network just now. Try again later, or sign in.",
    rating_new_account_limit: "You can rate 10 apps on your first day. Try again tomorrow.",
    review_locked: "A moderator hid this review, so it can't be changed.",
  };
  function reviewCall(path, body, make, extra, method) {
    return FS.anyone(make).then(function (jwt) {
      if (!jwt) return null;
      return fetch(o.api + path, {
        method: method || "POST",
        headers: Object.assign({ "apikey": o.key, "authorization": "Bearer " + (extra ? o.key : jwt), "content-type": "application/json" }, extra),
        body: body ? JSON.stringify(body) : undefined,
      }).then(function (r) {
        return r.text().then(function (t) {
          var d = null; try { d = t ? JSON.parse(t) : null; } catch (e) { /* not JSON */ }
          if (r.ok) return d;
          var first = d && d.errors && d.errors[0];
          throw new Error(first ? first.message : REVIEW_ERRORS[d && d.message] || "Couldn't save that. Try again.");
        });
      });
    }).catch(function (e) { throw new Error(REVIEW_ERRORS[e.message] || (/^(Couldn't|[A-Z].*[.!)])$/.test(e.message) ? e.message : "Couldn't save that. Check your connection and try again.")); });
  }
  function reviewsBox(a, reviews, split) {
    function fill(el) { el.replaceChildren.apply(el, h("div", null, Array.prototype.slice.call(arguments, 1).reduce(function (all, x) { return all.concat(x); }, [])).childNodes); }
    var shown = h("div", { class: "others" }), mine = h("div", { class: "mine" });
    var stars = 0, text = "", busy = false;
    var note = h("p", { class: "mine-note", role: "status" });
    var picks = [1, 2, 3, 4, 5].map(function (n) {
      return h("button", { type: "button", class: "pick", "aria-label": n + (n === 1 ? " star" : " stars"), "aria-pressed": "false", text: "☆", onclick: function () { rate(n); } });
    });
    var words = h("textarea", { id: "rv-text", maxlength: "500", rows: "3", placeholder: "What works well? What doesn't?" });
    var nick = h("input", { id: "rv-name", maxlength: "30", autocomplete: "nickname", placeholder: "Shown with your review" });
    var send = btn("filled", "Post review", { onclick: write });
    var more = h("div", { class: "wordy", hidden: "" },
      h("label", { for: "rv-text", text: "Your review (optional)" }), words,
      h("label", { for: "rv-name", text: "Name (optional)" }), nick,
      h("div", { class: "line" }, send, btn("text", "Remove my rating", { onclick: remove })));

    function paint() {
      picks.forEach(function (b, i) { b.textContent = i < stars ? "★" : "☆"; b.classList.toggle("on", i < stars); b.setAttribute("aria-pressed", String(i + 1 === stars)); });
      more.hidden = !stars;
      mine.firstChild.textContent = stars ? "Your rating" : "Rate this app";
    }
    function say(t, bad) { note.textContent = t; note.classList.toggle("bad", !!bad); }
    // One request at a time; a failed one puts the stars back.
    function run(job, ok) {
      if (busy) return;
      busy = true; mine.setAttribute("aria-busy", "true");
      job().then(function (d) { ok(d); paint(); say(after); return again(); }).catch(function (e) { say(e.message, true); paint(); }).then(function () { busy = false; mine.removeAttribute("aria-busy"); send.loading = false; });
    }
    var after = "";
    function rate(n) {
      var was = stars;
      run(function () {
        stars = n; paint(); say("Saving…");
        return reviewCall("/rest/v1/rpc/rate_app", { p_app_id: a.id, p_stars: n }, true).then(function (d) { thank(); return d; }, function (e) { stars = was; throw e; });
      }, function () { after = text ? "Saved." : "Saved, thank you! Want to add a few words?"; });
    }
    // They came through someone's link: that person gets miles (decision 0031). Nothing here waits for it.
    function thank() {
      var code = a.short_code || o.code, ref = code && FS.from(code);
      if (ref) reviewCall("/rest/v1/rpc/credit_share", { p_code: code, p_ref: ref }, false).then(function () { FS.from(code, null); }).catch(function () {});
    }
    function write() {
      var t = words.value.trim();
      run(function () {
        send.loading = true; say("Saving…");
        return reviewCall("/rest/v1/rpc/start_review_pairing", { p_app_id: a.id }, true).then(function (p) {
          return reviewCall("/functions/v1/ingest/note", { note: t, stars: stars, name: nick.value }, true, { "x-freesail-pair-token": p[0].token });
        });
      }, function (d) { text = (d && d.note) || ""; words.value = text; after = text ? "Thanks, your review is up." : "Saved."; });
    }
    function remove() {
      run(function () { say("Removing…"); return reviewCall("/rest/v1/reviews?app_id=eq." + a.id, null, false, null, "DELETE"); },
        function () { stars = 0; text = ""; words.value = ""; nick.value = ""; after = "Your rating was removed."; });
    }
    // Fresh numbers after a change. If they don't load, the old ones stay.
    function again() {
      return Promise.all([rest("/rest/v1/rpc/catalog_app", { p_app_id: a.id, p_adult: !!a.is_adult }), rest("/rest/v1/rpc/app_reviews", { p_app_id: a.id, p_limit: 20 }), rest("/rest/v1/rpc/review_breakdown", { p_app_id: a.id })]).then(function (r) {
        if (!r[0]) return;
        a.rating_avg = r[0].rating_avg; a.rating_count = r[0].rating_count; reviews = r[1]; split = r[2]; others();
        if (o.changed) o.changed(a);
      }).catch(function () {});
    }
    function others() {
      fill(shown,
        a.rating_avg == null ? h("p", { text: "No ratings yet. Yours would be the first." })
          : h("div", { class: "score" }, h("span", { class: "avg", text: Number(a.rating_avg).toFixed(1) }), split.length ? breakdown(split, a.rating_count) : null),
        reviews.map(function (x, i) {
          return h("div", { class: "report rev", hidden: i > 2 ? "" : null },
            h("span", { class: "stars", role: "img", "aria-label": x.stars + " out of 5 stars", text: "★★★★★".slice(0, x.stars) + "☆☆☆☆☆".slice(x.stars) }),
            x.author ? h("b", { text: x.author }) : null, x.verified ? h("span", { class: "vbadge", text: "Verified user" }) : null, h("span", { class: "when", text: ago(x.updated_at) }), h("p", { text: x.body }));
        }),
        reviews.length > 3 ? btn("text", "Show " + (reviews.length === 20 ? "the latest 20" : "all " + reviews.length) + " reviews", { cls: "all", onclick: function () {
          Array.prototype.forEach.call(shown.querySelectorAll(".report[hidden]"), function (e) { e.hidden = false; }); this.remove(); } }) : null);
      head.textContent = a.rating_avg == null ? "" : many(a.rating_count, "rating");
    }
    var head = h("span", { class: "end quiet" });
    fill(mine, h("h3", { text: "Rate this app" }), h("div", { class: "picks", role: "group", "aria-label": "Your rating" }, picks), note, more,
      h("p", { class: "quiet small", text: FS.user() ? "Your review shows a Verified user badge." : "No account needed. Reviews are public." }));
    others(); paint();
    // What you gave it before, on this browser. Nothing is asked for a first-time visitor.
    reviewCall("/rest/v1/rpc/my_review", { p_app_id: a.id }, false).then(function (r) {
      if (busy || !r || !r[0]) return;
      stars = r[0].stars; text = words.value = r[0].body || ""; paint();
      if (r[0].hidden) say(REVIEW_ERRORS.review_locked, true);
      var my = reviews.filter(function (x) { return x.id === r[0].id; })[0];
      if (my) nick.value = my.author || "";
    }).catch(function () {});
    return h("div", { class: "box", id: "reviews" }, h("h2", null, ic("star"), "Ratings and reviews", head), mine, shown);
  }

  return { box: reviewsBox };
};
