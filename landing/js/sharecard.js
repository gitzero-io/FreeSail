// The share card as a photo, for the store and the page behind a shared link. Its look: ../css/sharecard.css.
// Drawn here, in the visitor's browser: square, wide or tall, always with round, see-through corners (a PNG).
// The colours and words follow the link-preview card (scripts/share/card.html and build.mjs).
//
// Usage: FS.shareCard(app, { link: "https://…", ref: promise of a referral code or null, img: fn, shared: fn })
//   app: a row of catalog_apps (name, short_code, description, icon_url, cover_url, platforms, tv_ready, …)
//   img: turns a stored picture address into one to load; shared: called after something was really shared
window.FS = window.FS || {};
(function () {
  "use strict";
  var HERE = new URL(".", document.currentScript.src).href;
  var SHAPES = {
    square: { label: "Square", w: 1080, h: 1080, r: 84 },
    wide: { label: "Horizontal", w: 1600, h: 900, r: 84 },
    tall: { label: "Vertical", w: 1080, h: 1920, r: 96 }
  };
  var HEAD = '"Space Grotesk", sans-serif', BODY = "Inter, sans-serif";

  // ---- Words, as on the link-preview card (build.mjs: GROUPS, action, summary)
  var GROUPS = { video: "Video", music: "Music", games: "Game", live_tv: "Live TV", browsers: "Browser", network: "VPN & network", launchers: "Launcher", tools: "Tool", kids: "Kids" };
  var NAMES = { windows: "Windows", macos: "Mac", linux: "Linux", ios: "iPhone and iPad", web: "the web" };
  function action(a) {   // null: an app with a code for the TV
    var on = a.platforms || ["android"];
    function has(s) { return on.indexOf(s) >= 0; }
    if (has("android")) return a.tv_ready !== false ? null : has("ios") ? "For your phone" : "For your Android phone";
    if (has("web")) return a.category === "games" ? "Play in your browser" : "Open in your browser";
    if (on.every(function (s) { return ["chrome", "firefox", "edge", "safari"].indexOf(s) >= 0; })) return "Add it to your browser";
    var names = on.map(function (s) { return NAMES[s]; }).filter(Boolean);
    return names.length > 2 ? "For your computer" : "For " + names.join(" and ");
  }
  function summary(text, max) {
    var s = String(text || "").replace(/\s+/g, " ").trim(), out = "";
    s.replace(/([.!?]) (?=[A-Z0-9])/g, "$1\n").split("\n").every(function (p) { if ((out + " " + p).length > max) return false; out = (out + " " + p).trim(); return true; });
    return out || (s.length > max ? s.slice(0, max - 1).replace(/\s+\S*$/, "") + "…" : s);
  }
  function count(n) { return n >= 10000 ? Math.round(n / 1000) + "k" : n >= 1000 ? (n / 1000).toFixed(1).replace(/\.0$/, "") + "k" : String(n); }

  // ---- Pictures
  function load(src) {
    return new Promise(function (ok) {
      if (!src) { ok(null); return; }
      var i = new Image(), timer = setTimeout(function () { ok(null); }, 10000);
      i.crossOrigin = "anonymous";
      i.onload = function () { clearTimeout(timer); ok(i.naturalWidth ? i : null); };
      i.onerror = function () { clearTimeout(timer); ok(null); };
      i.src = src;
    });
  }
  // The page may have kept a copy that can't be drawn (loaded without cross-origin permission): asked for again.
  function picture(src) {
    return load(src).then(function (i) {
      if (i || !src) return i;
      return fetch(src, { cache: "reload" }).then(function (r) { return r.ok ? r.blob() : null; })
        .then(function (b) {
          if (!b) return null;
          var u = URL.createObjectURL(b);
          return load(u).then(function (p) { URL.revokeObjectURL(u); return p; });
        }).catch(function () { return null; });
    });
  }
  var TILES = [["#3B82F6", 217], ["#6366F1", 239], ["#8B5CF6", 258], ["#0EA5E9", 199], ["#0284C7", 200], ["#64748B", 215], ["#475569", 215]];
  function tile(name) { var n = 0, s = name.toLowerCase(); for (var i = 0; i < s.length; i++) n = (Math.imul(31, n) + s.charCodeAt(i)) | 0; return TILES[Math.abs(n % 7)]; }
  // The picture's strongest colour as a hue; null for greys.
  function hueOf(image) {
    var c = document.createElement("canvas"); c.width = c.height = 32;
    var x = c.getContext("2d"); x.drawImage(image, 0, 0, 32, 32);
    var d = x.getImageData(0, 0, 32, 32).data, bins = {};
    for (var i = 0; i < d.length; i += 4) {
      var r = d[i], g = d[i + 1], b = d[i + 2], hi = Math.max(r, g, b), lo = Math.min(r, g, b), s = hi ? (hi - lo) / hi : 0;
      if (d[i + 3] < 128 || s < .28 || hi < 50) continue;
      var hue = hi === r ? ((g - b) / (hi - lo) + 6) % 6 : hi === g ? (b - r) / (hi - lo) + 2 : (r - g) / (hi - lo) + 4;
      var k = Math.floor(hue * 2), o = bins[k] || (bins[k] = { w: 0, h: 0 }), w = s * hi; o.w += w; o.h += w * hue;
    }
    var best = Object.keys(bins).map(function (k) { return bins[k]; }).sort(function (p, q) { return q.w - p.w; })[0];
    return best && best.w > 2500 ? best.h / best.w * 60 : null;
  }
  function rgb(hue, s, l) { function f(n) { var k = (n + hue / 30) % 12; return Math.round(255 * (l - s * Math.min(l, 1 - l) * Math.max(-1, Math.min(k - 3, 9 - k, 1)))); } return f(0) + "," + f(8) + "," + f(4); }

  // ---- Drawing
  function round(x, l, t, w, h, r) {   // roundRect, which older Safari doesn't have
    x.beginPath(); x.moveTo(l + r, t);
    x.arcTo(l + w, t, l + w, t + h, r); x.arcTo(l + w, t + h, l, t + h, r); x.arcTo(l, t + h, l, t, r); x.arcTo(l, t, l + w, t, r);
    x.closePath();
  }
  function cover(x, i, l, t, w, h) {   // object-fit: cover
    var iw = i.naturalWidth || i.width, ih = i.naturalHeight || i.height, k = Math.max(w / iw, h / ih), sw = w / k, sh = h / k;
    x.drawImage(i, (iw - sw) / 2, (ih - sh) / 2, sw, sh, l, t, w, h);
  }
  // A blur by shrinking and growing in steps: canvas filters don't work in Safari.
  function blurred(i, w, h) {
    var from = i;
    [[12, 12 * h / w], [48, 48 * h / w], [192, 192 * h / w]].forEach(function (s) {
      var c = document.createElement("canvas"); c.width = Math.round(s[0]); c.height = Math.max(1, Math.round(s[1]));
      var x = c.getContext("2d"); x.imageSmoothingQuality = "high"; cover(x, from, 0, 0, c.width, c.height); from = c;
    });
    return from;
  }
  function lines(x, text, width, max) {
    var out = [], line = "", words = text.split(" "), cut = false;
    while (words.length) {
      var w = words.shift(), next = line ? line + " " + w : w;
      if (x.measureText(next).width <= width) { line = next; continue; }
      if (!line) {   // one word wider than the card
        var all = Array.from(w), n = all.length;
        while (n > 1 && x.measureText(all.slice(0, n).join("")).width > width) n--;
        line = all.slice(0, n).join(""); w = all.slice(n).join("");
      }
      if (out.length === max - 1) { cut = !!(w || words.length); break; }
      out.push(line); line = ""; if (w) words.unshift(w);
    }
    if (cut) { while (line && x.measureText(line + "…").width > width) line = Array.from(line).slice(0, -1).join(""); line = line.replace(/[\s.,;:]+$/, "") + "…"; }
    if (line) out.push(line);
    return out;
  }
  // The name as large as fits on one line, or on two when that gets too small.
  function title(x, name, width, big, small) {
    for (var s = big; s >= small; s -= 2) { x.font = "700 " + s + "px " + HEAD; if (x.measureText(name).width <= width) return { size: s, lines: [name] }; }
    var two;
    for (s = small; s >= small * .65; s -= 2) { x.font = "700 " + s + "px " + HEAD; two = { size: s, lines: lines(x, name, width, 2) }; if (two.lines.join(" ").slice(-1) !== "…") break; }
    return two;
  }
  function write(x, rows, l, top, size, step) { rows.forEach(function (t, i) { x.fillText(t, l, top + size * .8 + i * step); }); return top + rows.length * step; }

  function draw(d, shape) {
    var S = SHAPES[shape], W = S.w, H = S.h, c = document.createElement("canvas"); c.width = W; c.height = H;
    var x = c.getContext("2d"), a = d.app, pad = shape === "tall" ? 84 : 72, col = d.hue == null ? "120,138,166" : rgb(d.hue, .72, .48), col2 = d.hue == null ? "71,85,105" : rgb((d.hue + 40) % 360, .6, .38);
    x.imageSmoothingQuality = "high"; x.textBaseline = "alphabetic";
    round(x, 0, 0, W, H, S.r); x.clip();

    // The background: the app's own picture, blurred, in the app's own colours, with FreeSail's waves.
    function glow(cx, cy, r, colour, alpha) { var g = x.createRadialGradient(cx, cy, 0, cx, cy, r); g.addColorStop(0, "rgba(" + colour + "," + alpha + ")"); g.addColorStop(1, "rgba(" + colour + ",0)"); x.fillStyle = g; x.fillRect(0, 0, W, H); }
    x.fillStyle = "#0B0D11"; x.fillRect(0, 0, W, H);
    var long = Math.max(W, H);
    glow(W, 0, long * .8, col, .85); glow(0, H * 1.05, long * .7, col2, .6);
    if (d.art || d.icon) { x.globalAlpha = .4; x.drawImage(blurred(d.art || d.icon, W, H), 0, 0, W, H); x.globalAlpha = 1; }
    var g = x.createLinearGradient(0, 0, 0, H); g.addColorStop(0, "rgba(11,13,17,.42)"); g.addColorStop(.5, "rgba(11,13,17,.60)"); g.addColorStop(1, "rgba(11,13,17,.90)");
    x.fillStyle = g; x.fillRect(0, 0, W, H);
    [[H - 92, 0], [H - 58, 90]].forEach(function (w) {
      x.beginPath(); x.moveTo(0, H);
      for (var px = 0; px <= W; px += 6) x.lineTo(px, w[0] + Math.sin((px + w[1]) / 300 * 2 * Math.PI) * 20);
      x.lineTo(W, H); x.closePath(); x.fillStyle = "rgba(" + col + ",.22)"; x.fill();
    });

    // FreeSail's name, and what kind of app it is.
    var top = pad;
    if (d.logo) { x.save(); round(x, pad, top, 64, 64, 17); x.clip(); x.fillStyle = "#000"; x.fillRect(pad, top, 64, 64); x.drawImage(d.logo, pad, top, 64, 64); x.restore(); }
    x.font = "700 46px " + HEAD; x.fillStyle = "#fff"; x.fillText("Free", pad + 82, top + 48);
    var fw = x.measureText("Free").width; x.fillStyle = "#3D9BFF"; x.fillText("Sail", pad + 82 + fw, top + 48);
    var kind = GROUPS[a.category_group];
    if (kind) {
      x.font = "600 30px " + BODY; var kw = x.measureText(kind).width + 52;
      round(x, W - pad - kw, top + 1, kw, 62, 31); x.fillStyle = "rgba(11,13,17,.72)"; x.fill(); x.fillStyle = "#fff"; x.fillText(kind, W - pad - kw + 26, top + 43);
    }

    // The app's banner, or its icon where it has none.
    function shadow(on) { x.shadowColor = on ? "rgba(0,0,0,.55)" : "transparent"; x.shadowBlur = on ? 60 : 0; x.shadowOffsetY = on ? 24 : 0; }
    function art(l, t, w, h) {
      var bw = w, bh = h, r = 40;
      if (!d.art) { bw = bh = Math.min(h * .86, 440); l += (w - bw) / 2; t += (h - bh) / 2; r = bw * .25; }
      if (d.art || !d.icon) { shadow(true); round(x, l, t, bw, bh, r); x.fillStyle = d.art ? "#141A24" : tile(a.name)[0]; x.fill(); shadow(false); }
      x.save(); round(x, l, t, bw, bh, r); x.clip();
      if (d.art || d.icon) cover(x, d.art || d.icon, l, t, bw, bh);
      else { x.font = "700 " + bh * .46 + "px " + HEAD; x.fillStyle = "#fff"; x.textAlign = "center"; x.fillText(Array.from(a.name)[0].toUpperCase(), l + bw / 2, t + bh * .66); x.textAlign = "left"; }
      x.restore();
      if (d.art) { round(x, l, t, bw, bh, r); x.lineWidth = 3; x.strokeStyle = "rgba(255,255,255,.18)"; x.stroke(); }
    }
    // A link can't be pressed in a photo, so it has the link as a QR code.
    function qr(l, t, size) {
      if (!d.qr) return;
      var n = d.qr.getModuleCount(), m = Math.floor(size / (n + 6)), o = (size - m * n) / 2;
      round(x, l, t, size, size, 26); x.fillStyle = "#fff"; x.fill(); x.fillStyle = "#06101D";
      for (var r = 0; r < n; r++) for (var q = 0; q < n; q++) if (d.qr.isDark(r, q)) x.fillRect(Math.round(l + o) + q * m, Math.round(t + o) + r * m, m, m);
    }
    function pill(l, t, width) {   // what to do with it; returns its right edge
      var go = action(a), size = go ? 40 : 52, text = go || "Code " + a.short_code, f = go ? "700 %px " + BODY : "700 %px " + HEAD;
      do { x.font = f.replace("%", size); } while (x.measureText(text).width + 64 > width && (size -= 2) > 20);
      var w = x.measureText(text).width + 64;
      round(x, l, t, w, 88, 44); x.fillStyle = "#3D9BFF"; x.fill(); x.fillStyle = "#06101D"; x.fillText(text, l + 32, t + 44 + size * .35);
      return l + w;
    }
    // Small numbers say nothing about an app: shown once there is something to show.
    function stats(l, t, right) {
      [a.rating_avg != null && a.rating_count >= 3 ? ["★ " + Number(a.rating_avg).toFixed(1) + " (" + count(a.rating_count) + ")", "#FFC857"] : null, a.like_count >= 5 ? ["♥ " + count(a.like_count), "#7CBCFF"] : null].forEach(function (s) {
        if (!s) return;
        x.font = "600 34px " + BODY; var w = x.measureText(s[0]).width + 48; if (l + w > right) return;
        round(x, l, t, w, 88, 44); x.fillStyle = "rgba(11,13,17,.78)"; x.fill(); x.fillStyle = s[1]; x.fillText(s[0], l + 24, t + 56); l += w + 16;
      });
    }
    function words(l, t, w, bottom, big, small, size, max) {   // the name and what it does, above `bottom`
      var n = title(x, a.name, w, big, small); x.fillStyle = "#fff";
      var y = write(x, n.lines, l, t, n.size, n.size * 1.08) + size * .35;
      var fit = Math.floor((bottom - y) / (size * 1.34));
      x.font = "400 " + size + "px " + BODY; x.fillStyle = "#D3D9E2";
      if (fit > 0) write(x, lines(x, summary(a.description, max), w, fit), l, y, size, size * 1.34);
    }

    var q = shape === "wide" ? 240 : 216, inner = W - 2 * pad, b = H - pad;
    if (shape === "square") {
      art(pad, 168, inner, 470);
      words(pad, 676, inner - q - 40, b - 100, 84, 52, 32, 96);
      stats(pill(pad, b - 88, inner - q - 40) + 16, b - 88, W - pad - q - 24);
      qr(W - pad - q, b - q, q);
    } else if (shape === "wide") {
      var aw = 760, left = inner - aw - 64;
      art(W - pad - aw, 156, aw, aw * 9 / 16);
      words(pad, 236, left, b - 130, 104, 64, 38, 150);
      stats(pill(pad, b - 88, left) + 16, b - 88, W - pad - q - 24);
      qr(W - pad - q, b - q + 12, q);
    } else {
      art(pad, 240, inner, inner * 9 / 16);
      words(pad, 838, inner, 1390, 116, 76, 46, 260);
      round(x, pad, 1440, inner, 376, 56); x.fillStyle = "rgba(11,13,17,.66)"; x.fill();
      qr(pad + 38, 1478, 300);
      var tl = pad + 38 + 300 + 44, tw = W - pad - 38 - tl;
      x.font = "600 38px " + BODY; x.fillStyle = "#fff";
      write(x, lines(x, action(a) ? "Scan to open it on FreeSail" : "Scan it, or type the code in FreeSail on your TV", tw, 3), tl, 1490, 38, 50);
      pill(tl, 1690, tw);
      stats(pad, 1326, W - pad);
    }
    round(x, 2, 2, W - 4, H - 4, S.r - 2); x.lineWidth = 4; x.strokeStyle = "rgba(255,255,255,.14)"; x.stroke();
    return c;
  }

  var qrLib;
  function qrCode(text) {
    qrLib = qrLib || new Promise(function (ok, no) { var s = document.createElement("script"); s.src = HERE + "../vendor/qrcode.js?v=1"; s.onload = ok; s.onerror = function () { qrLib = null; no(new Error("qr")); }; document.head.appendChild(s); });
    return qrLib.then(function () { var q = window.qrcode(0, "L"); q.addData(text); q.make(); return q; });
  }
  function soon(p, ms) { return Promise.race([Promise.resolve(p).catch(function () { return null; }), new Promise(function (r) { setTimeout(r, ms, null); })]); }

  // ---- The dialog
  function el(tag, cls, attrs, text) { var e = document.createElement(tag); if (cls) e.className = cls; for (var k in attrs || {}) e.setAttribute(k, attrs[k]); if (text) e.textContent = text; return e; }
  FS.shareCard = function (app, o) {
    var link = o.link, shape = "square", made = {}, now = null, pushed = false, closed = false;
    var fonts = document.fonts ? Promise.all(["700 80px \"Space Grotesk\"", "400 32px Inter", "600 32px Inter", "700 32px Inter"].map(function (f) { return document.fonts.load(f); })) : null;
    var ready = soon(o.ref, 2500).then(function (ref) {
      if (ref) link += "?ref=" + ref;
      return Promise.all([picture(o.img(app.cover_url)), picture(o.img(app.icon_url)), load(HERE + "../sails.png?v=2"), qrCode(link).catch(function () { return null; }), soon(fonts, 4000)]);
    }).then(function (r) {
      var main = r[0] || r[1];
      return { app: app, art: r[0], icon: r[1], logo: r[2], qr: r[3], hue: main ? hueOf(main) : tile(app.name)[1] };
    });

    var box = el("dialog", "sharecard", { "aria-labelledby": "sharecard-title" }), head = el("div", "sharecard-head");
    head.appendChild(el("h2", "", { id: "sharecard-title", tabindex: "-1", autofocus: "" }, "Share " + app.name));
    var close = el("button", "sharecard-close", { type: "button", "aria-label": "Close" });
    close.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18"/></svg>';
    close.onclick = function () { box.close(); };
    head.appendChild(close);
    var stage = el("div", "sharecard-stage"), photo = el("img", "", { alt: "" }); photo.hidden = true; stage.appendChild(photo);
    var picks = el("div", "sharecard-picks", { role: "group", "aria-label": "Shape of the card" });
    Object.keys(SHAPES).forEach(function (k) {
      var b = el("button", "chip", { type: "button", "data-shape": k }, SHAPES[k].label);
      b.onclick = function () { shape = k; show(); };
      picks.appendChild(b);
    });
    var acts = el("div", "sharecard-acts"), note = el("p", "sharecard-note", { role: "status" });
    function button(text, kind, click) { var b = el("button", "btn " + kind, { type: "button" }, text); b.onclick = click; acts.appendChild(b); return b; }
    var touch = window.matchMedia && matchMedia("(pointer:coarse)").matches, hint = touch ? "You can also press and hold the picture to save it." : "";
    function say(t) { note.textContent = t; }
    function done(what) { say(what); if (o.shared) o.shared(); }

    var canFile = false;
    try { canFile = !!navigator.canShare && navigator.canShare({ files: [new File(["x"], "x.png", { type: "image/png" })] }); } catch (e) {}
    var need = [];   // buttons that need the finished picture
    if (canFile) need.push(button("Share photo", "primary", function () { navigator.share({ files: [now.file] }).then(function () { done(hint); }).catch(function (e) { if (e.name !== "AbortError") say("The photo couldn't be shared. Save it instead."); }); }));
    need.push(button("Save photo", canFile ? "" : "primary", function () {
      var a = el("a", "", { href: now.url, download: now.file.name }); document.body.appendChild(a); a.click(); a.remove(); say("Photo saved to your downloads.");
    }));
    if (!canFile && navigator.clipboard && window.ClipboardItem) need.push(button("Copy photo", "", function () {
      navigator.clipboard.write([new ClipboardItem({ "image/png": now.file })]).then(function () { done("Photo copied."); }, function () { say("The photo couldn't be copied. Save it instead."); });
    }));
    button(navigator.share ? "Share link" : "Copy link", "", function () {
      if (navigator.share) navigator.share({ title: app.name, text: app.name + " on FreeSail" + (action(app) ? "" : ": type code " + app.short_code + " on your TV."), url: link }).then(function () { done(hint); }).catch(function () {});
      else if (navigator.clipboard) navigator.clipboard.writeText(link).then(function () { done("Link copied."); }, function () { say(link); });
      else say(link);
    });

    function make(k) {
      return made[k] = made[k] || ready.then(function (d) {
        return new Promise(function (ok, no) { draw(d, k).toBlob(function (b) { b ? ok(b) : no(new Error("no picture")); }, "image/png"); });
      }).then(function (b) {
        var name = app.name.normalize("NFKD").replace(/[^A-Za-z0-9]+/g, "-").replace(/^-+|-+$/g, "") || app.short_code;
        return { file: new File([b], "FreeSail-" + name + "-" + SHAPES[k].label.toLowerCase() + ".png", { type: "image/png" }), url: URL.createObjectURL(b) };
      });
    }
    function show() {
      var k = shape; now = null; photo.hidden = true; say("");
      need.forEach(function (b) { b.disabled = true; });
      Array.prototype.forEach.call(picks.children, function (b) { b.setAttribute("aria-pressed", String(b.getAttribute("data-shape") === k)); });
      stage.classList.add("loading");
      make(k).then(function (p) {
        if (closed) { URL.revokeObjectURL(p.url); return; }
        if (shape !== k) return;
        now = p; photo.src = p.url; photo.alt = SHAPES[k].label + " share card for " + app.name; photo.hidden = false;
        need.forEach(function (b) { b.disabled = false; }); stage.classList.remove("loading"); say(hint);
      }).catch(function () { delete made[k]; if (shape === k) { stage.classList.remove("loading"); say("The card couldn't be made. You can still share the link."); } });
    }

    [head, picks, stage, acts, note].forEach(function (e) { box.appendChild(e); });
    box.addEventListener("click", function (e) { if (e.target === box) box.close(); });
    // Back on a phone closes the card instead of leaving the page.
    function back() { pushed = false; box.close(); }
    box.addEventListener("close", function () {
      closed = true; window.removeEventListener("popstate", back);
      if (pushed) { pushed = false; history.back(); }
      Object.keys(made).forEach(function (k) { made[k].then(function (p) { URL.revokeObjectURL(p.url); }).catch(function () {}); });
      box.remove();
    });
    document.body.appendChild(box); box.showModal();
    history.pushState({ card: 1 }, ""); pushed = true; window.addEventListener("popstate", back);
    show();
  };
})();
