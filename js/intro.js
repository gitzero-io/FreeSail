// FreeSail launch animation (intro.mp4: the logo on black), shared by the download page and
// the store. Include it as the first thing in <body>, with no async/defer, so the overlay
// covers the page before anything else is drawn.
//
// It plays once per browser session (across both pages), never for people who asked for less
// motion, and any key, click or tap skips it. A video that can't play or stalls ends it too.
// Other scripts can wait for it: FreeSailIntro.then(function () { ... }).
(function () {
  var base = document.currentScript.src.replace(/js\/intro\.js.*$/, '');
  var waiting = [], over = false;
  window.FreeSailIntro = { then: function (fn) { over ? fn() : waiting.push(fn); } };

  function finish() {
    over = true;
    try { sessionStorage.setItem('intro', '1'); } catch (e) {}
    while (waiting.length) waiting.shift()();
  }

  var seen = false; try { seen = sessionStorage.getItem('intro') === '1'; } catch (e) {}
  var still = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (seen || still) { over = true; return; }

  var style = document.createElement('style');
  style.textContent =
    '#fs-intro{position:fixed;inset:0;z-index:2147483647;background:#000;display:grid;place-items:center;transition:opacity .5s}' +
    '#fs-intro video{width:min(70vh,70vw);height:min(70vh,70vw)}' +
    '#fs-intro.out{opacity:0;pointer-events:none}';
  document.head.appendChild(style);

  var box = document.createElement('div'), video = document.createElement('video');
  box.id = 'fs-intro';
  video.src = base + 'intro.mp4';
  video.muted = true; video.playsInline = true; video.autoplay = true; video.preload = 'auto';
  video.setAttribute('muted', ''); video.setAttribute('playsinline', '');
  box.appendChild(video);
  document.body.appendChild(box);

  var ended = false;
  function end() {
    if (ended) return; ended = true;
    box.className = 'out'; video.pause();
    document.removeEventListener('keydown', skip, true);
    setTimeout(function () { box.remove(); style.remove(); }, 500);
    finish();
  }
  function skip(e) { e.preventDefault(); e.stopPropagation(); end(); }
  video.addEventListener('ended', end);
  video.addEventListener('error', end);
  box.addEventListener('click', end);
  document.addEventListener('keydown', skip, true);
  var p = video.play(); if (p && p.catch) p.catch(end);
  setTimeout(end, 5000);
})();
