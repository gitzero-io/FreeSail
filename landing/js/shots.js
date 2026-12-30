// The row of screenshots, for the store and the page behind a shared link. Its look: ../css/shots.css.
// A click enlarges a picture on the page, with arrows, the arrow keys or a swipe for the others. Escape, the
// Back button and a click beside the picture close it. Ctrl- or middle-click still opens a picture in a new tab.
//
// Usage: FS.shots(links, name) -> an element, or null without pictures.
window.FS = window.FS || {};
FS.shots = function (urls, name) {
  "use strict";
  if (!urls.length) return null;
  var many = urls.length > 1, at = 0, pushed = false;
  function el(tag, cls, attrs) {
    var e = document.createElement(tag); if (cls) e.className = cls;
    for (var k in attrs || {}) e.setAttribute(k, attrs[k]);
    return e;
  }
  var PATHS = { prev: "M15 5l-7 7 7 7", next: "M9 5l7 7-7 7", close: "M6 6l12 12M18 6L6 18" };
  function round(kind, label, click) {
    var b = el("button", "shots-btn " + kind, { type: "button", "aria-label": label });
    b.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="' + PATHS[kind] + '"/></svg>';
    b.onclick = click;
    return b;
  }

  // ---- The row
  var box = el("div", "shots-box"), row = el("div", "shots", { role: "group", "aria-label": "Screenshots" });
  var links = urls.map(function (u, i) {
    var a = el("a", "", { href: u, target: "_blank", rel: "noopener", "aria-haspopup": "dialog", "aria-label": "Enlarge picture " + (i + 1) + " of " + urls.length });
    var p = el("img", "", { src: u, alt: "", loading: "lazy", decoding: "async" });
    a.appendChild(p); row.appendChild(a);
    a.onclick = function (e) {
      if (e.ctrlKey || e.metaKey || e.shiftKey || e.altKey || !view.showModal) return;
      e.preventDefault(); open(i);
    };
    return a;
  });
  // A screenful at a time. The arrow that leads nowhere hides.
  function slide(by) { row.scrollBy({ left: by * Math.max(200, row.clientWidth * 0.8), behavior: "smooth" }); }
  var left = round("prev", "Earlier pictures", function () { slide(-1); }), right = round("next", "More pictures", function () { slide(1); });
  function ends() {
    left.hidden = row.scrollLeft < 8;
    right.hidden = row.scrollLeft > row.scrollWidth - row.clientWidth - 8;
  }
  row.addEventListener("scroll", ends, { passive: true });
  if (window.ResizeObserver) { var sized = new ResizeObserver(ends); sized.observe(row); }
  row.addEventListener("load", ends, true);
  ends();
  box.appendChild(row); box.appendChild(left); box.appendChild(right);

  // ---- The enlarged picture
  var view = el("dialog", "shots-view", { "aria-label": "Screenshots" + (name ? " of " + name : "") });
  var stage = el("div", "shots-stage"), big = el("img", "", { decoding: "async" }), wrong = el("p", "shots-wrong", { role: "status" });
  var where = el("span", "shots-count", { "aria-live": "polite" });
  function show(i) {
    at = (i + urls.length) % urls.length;
    var u = urls[at];
    wrong.textContent = ""; big.hidden = false; view.classList.add("loading");
    big.removeAttribute("src");   // not the last picture under the new number while this one loads
    big.alt = (name ? name + ", s" : "S") + "creenshot " + (at + 1) + " of " + urls.length;
    big.src = u;
    where.textContent = many ? at + 1 + " / " + urls.length : "";
    if (many) [at + 1, at - 1].forEach(function (n) { new Image().src = urls[(n + urls.length) % urls.length]; });
  }
  big.onload = function () { view.classList.remove("loading"); };
  big.onerror = function () { if (!big.getAttribute("src")) return; view.classList.remove("loading"); big.hidden = true; wrong.textContent = "This picture didn't load."; };
  function open(i) {
    show(i); view.showModal();
    // So that Back on a phone closes the picture instead of leaving the app's page.
    history.pushState({ shots: 1 }, ""); pushed = true;
    window.addEventListener("popstate", back);
  }
  function back() { pushed = false; if (view.open) view.close(); }
  view.addEventListener("close", function () {
    window.removeEventListener("popstate", back);
    if (pushed) { pushed = false; if (view.isConnected) history.back(); }
    links[at].scrollIntoView({ block: "nearest", inline: "center" });
    links[at].focus({ preventScroll: true });
    big.removeAttribute("src");
  });
  view.addEventListener("keydown", function (e) {
    if (!many || e.ctrlKey || e.metaKey || e.altKey) return;
    var to = { ArrowLeft: at - 1, ArrowRight: at + 1, Home: 0, End: urls.length - 1 }[e.key];
    if (to != null) { e.preventDefault(); show(to); }
  });
  view.addEventListener("click", function (e) { if (!swiped && (e.target === view || e.target === stage)) view.close(); });
  // A swipe with one finger. Two fingers zoom, as on any page.
  var x = null, y = 0, swiped = false;
  stage.addEventListener("touchstart", function (e) { swiped = false; x = e.touches.length === 1 ? e.touches[0].clientX : null; y = e.touches[0].clientY; }, { passive: true });
  stage.addEventListener("touchend", function (e) {
    if (x == null || !many || (window.visualViewport && visualViewport.scale > 1.05)) return;
    var dx = e.changedTouches[0].clientX - x, dy = e.changedTouches[0].clientY - y; x = null;
    if (Math.abs(dx) > 45 && Math.abs(dx) > 1.5 * Math.abs(dy)) { swiped = true; setTimeout(function () { swiped = false; }, 400); show(at + (dx < 0 ? 1 : -1)); }
  }, { passive: true });
  stage.appendChild(big); stage.appendChild(wrong); view.appendChild(stage);
  if (many) { view.appendChild(round("prev", "Previous picture", function () { show(at - 1); })); view.appendChild(round("next", "Next picture", function () { show(at + 1); })); }
  view.appendChild(where); view.appendChild(round("close", "Close", function () { view.close(); }));
  box.appendChild(view);
  return box;
};
