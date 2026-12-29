// FreeSail launch animation (intro.mp4: the logo on black, with the slogan under it), shared by the download page and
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
    '@font-face{font-family:"FS Slogan";src:url("' + base + 'fonts/slogan.woff2?v=2") format("woff2");font-weight:700;font-display:block}' +
    '#fs-intro>div{position:relative;--s:min(70vh,70vw);width:var(--s);height:var(--s)}' +
    '#fs-intro video{display:block;width:100%;height:100%}' +
    // The logo in the video ends 80% of the way down; the slogan is as wide as its wordmark.
    '#fs-intro p{position:absolute;left:0;right:0;top:83.5%;margin:0;text-align:center;white-space:nowrap;color:#F4F5FA;' +
      'font:700 calc(var(--s)*.083)/1.2 "FS Slogan",sans-serif;letter-spacing:-.03em;opacity:0}' +
    '#fs-intro p b{font-weight:inherit;color:#3D9BFF}' +
    '#fs-intro.playing p{animation:fs-slogan .45s 1s cubic-bezier(.2,0,0,1) both}' +
    '@keyframes fs-slogan{from{opacity:0;transform:translateY(25%)}to{opacity:1;transform:none}}' +
    '#fs-intro.out{opacity:0;pointer-events:none}';
  document.head.appendChild(style);

  var box = document.createElement('div'), logo = document.createElement('div');
  var video = document.createElement('video'), slogan = document.createElement('p');
  box.id = 'fs-intro';
  video.src = base + 'intro.mp4?v=2';
  video.muted = true; video.playsInline = true; video.autoplay = true; video.preload = 'auto';
  video.setAttribute('muted', ''); video.setAttribute('playsinline', '');
  slogan.innerHTML = 'Freedom to <b>Explore</b>';
  video.addEventListener('playing', function () { box.classList.add('playing'); });
  logo.appendChild(video); logo.appendChild(slogan); box.appendChild(logo);
  document.body.appendChild(box);

  var ended = false;
  function end() {
    if (ended) return; ended = true;
    box.classList.add('out'); video.pause();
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
