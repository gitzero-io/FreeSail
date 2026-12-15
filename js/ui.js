// FreeSail web: small shared interface helpers (styles in css/fs.css).
//   FSUI.toast("Link copied")  a short message at the bottom of the screen
//   <img class="art">          fades in once loaded (or failed), instead of popping in
(function () {
  var bar, timer;
  function toast(text) {
    if (!bar) {
      bar = document.createElement("div");
      bar.className = "snackbar";
      bar.setAttribute("role", "status");
      bar.setAttribute("aria-live", "polite");
      document.body.appendChild(bar);
    }
    bar.textContent = text;
    bar.offsetWidth; // restart the entrance if one is already showing
    bar.classList.add("show");
    clearTimeout(timer);
    timer = setTimeout(function () { bar.classList.remove("show"); }, 2600);
  }

  function ready(img) { if (img.classList && img.classList.contains("art")) img.classList.add("ready"); }
  ["load", "error"].forEach(function (type) {
    document.addEventListener(type, function (e) { if (e.target.tagName === "IMG") ready(e.target); }, true);
  });
  // Images that finished before they reached the page (cache) never send a load event here.
  function sweep(root) {
    var list = root.querySelectorAll ? root.querySelectorAll("img.art:not(.ready)") : [];
    Array.prototype.forEach.call(list, function (img) { if (img.complete) ready(img); });
    if (root.tagName === "IMG" && root.complete) ready(root);
  }
  new MutationObserver(function (records) {
    records.forEach(function (r) { Array.prototype.forEach.call(r.addedNodes, function (n) { if (n.nodeType === 1) sweep(n); }); });
  }).observe(document.documentElement, { childList: true, subtree: true });
  document.addEventListener("DOMContentLoaded", function () { sweep(document); });

  window.FSUI = { toast: toast };
})();
