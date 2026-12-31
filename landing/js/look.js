// Dark, light, or what the device says (decision 0036). Dark unless something else was chosen in the store.
// Loaded in <head>, before anything shows, so a page never flashes in the other look.
var FSLook = (function () {
  "use strict";
  var KEY = "fs-look", device = window.matchMedia ? matchMedia("(prefers-color-scheme: light)") : null;
  function get() { var v = null; try { v = localStorage.getItem(KEY); } catch (e) { /* blocked: dark */ } return v === "light" || v === "system" ? v : "dark"; }
  function apply() {
    var look = get(), light = look === "light" || (look === "system" && !!device && device.matches);
    document.documentElement.setAttribute("data-look", light ? "light" : "dark");
    var theme = document.querySelector("m3e-theme");   // the store's buttons and menus have their own switch
    if (theme) theme.setAttribute("scheme", light ? "light" : "dark");
  }
  function set(look) { try { localStorage.setItem(KEY, look); } catch (e) { /* only for this page then */ } apply(); }
  if (device) { if (device.addEventListener) device.addEventListener("change", apply); else if (device.addListener) device.addListener(apply); }
  window.addEventListener("storage", function (e) { if (e.key === KEY) apply(); });   // changed in another tab
  apply();
  return { get: get, set: set, apply: apply };
})();
