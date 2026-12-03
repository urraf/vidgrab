(function () {
  'use strict';
  var root = document.documentElement;
  var reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  /* ---------------------------------------------------------- theme */
  function isDark() {
    var t = root.dataset.theme;
    if (t) return t === 'dark';
    return window.matchMedia('(prefers-color-scheme: dark)').matches;
  }
  document.getElementById('theme').addEventListener('click', function () {
    var next = isDark() ? 'light' : 'dark';
    root.dataset.theme = next;
    localStorage.setItem('theme', next);
  });

  /* ---------------------------------------------------------- nav border */
  var nav = document.querySelector('.nav');
  function onScroll() { nav.classList.toggle('scrolled', window.scrollY > 8); }
  window.addEventListener('scroll', onScroll, { passive: true });
  onScroll();

  /* ---------------------------------------------------------- headline, word by word */
  document.querySelectorAll('.split').forEach(function (el) {
    var i = 0;
    var out = document.createDocumentFragment();
    function word(node) {
      var w = document.createElement('span'); w.className = 'w';
      var inner = document.createElement('span'); inner.style.setProperty('--i', i++);
      inner.appendChild(node); w.appendChild(inner);
      return w;
    }
    Array.prototype.slice.call(el.childNodes).forEach(function (n) {
      if (n.nodeType === 3) {
        n.textContent.split(/(\s+)/).forEach(function (part) {
          if (!part) return;
          if (/^\s+$/.test(part)) out.appendChild(document.createTextNode(' '));
          else out.appendChild(word(document.createTextNode(part)));
        });
      } else if (n.nodeName === 'BR') {
        out.appendChild(n.cloneNode());
      } else {
        out.appendChild(word(n.cloneNode(true)));
      }
    });
    el.textContent = '';
    el.appendChild(out);
  });

  /* ---------------------------------------------------------- reveal on scroll */
  var io = new IntersectionObserver(function (entries) {
    entries.forEach(function (e) {
      if (e.isIntersecting) { e.target.classList.add('in'); io.unobserve(e.target); }
    });
  }, { threshold: 0.15 });
  document.querySelectorAll('.reveal').forEach(function (el) { io.observe(el); });

  /* ---------------------------------------------------------- hero download card */
  (function () {
    var segBox = document.getElementById('heroSegs');
    var mbEl = document.getElementById('heroMb');
    var pctEl = document.getElementById('heroPct');
    var etaEl = document.getElementById('heroEta');
    var N = 16, TOTAL = 255, DUR = 6500, HOLD = 1800;
    var segs = [], rates = [];
    for (var k = 0; k < N; k++) { var s = document.createElement('i'); segBox.appendChild(s); segs.push(s); }
    function newRates() {
      rates = segs.map(function () { return 0.72 + Math.random() * 0.28; });
      rates[Math.floor(Math.random() * N)] = 1; // the slowest piece sets the finish
    }
    newRates();
    var start = performance.now();
    function frame(now) {
      var t = now - start;
      if (t > DUR + HOLD) { start = now; newRates(); t = 0; }
      var x = Math.min(t / DUR, 1);
      var sum = 0;
      segs.forEach(function (s, j) {
        var p = Math.min(x / rates[j], 1);
        s.style.setProperty('--p', p.toFixed(3));
        sum += p;
      });
      var frac = sum / N;
      mbEl.textContent = Math.round(frac * TOTAL);
      pctEl.textContent = Math.round(frac * 100) + '%';
      var left = Math.max(0, Math.ceil((1 - x) * 25));
      etaEl.textContent = frac >= 1 ? 'saved to gallery' : '~' + left + ' s left';
      requestAnimationFrame(frame);
    }
    if (reduced) {
      segs.forEach(function (s) { s.style.setProperty('--p', 0.7); });
      mbEl.textContent = '182'; pctEl.textContent = '71%';
    } else {
      requestAnimationFrame(frame);
    }
  })();

  /* ---------------------------------------------------------- demo video: only play when on screen */
  var demo = document.getElementById('demo');
  if (demo) {
    if (reduced) { demo.removeAttribute('autoplay'); demo.pause(); }
    else {
      new IntersectionObserver(function (es) {
        es.forEach(function (e) {
          if (e.isIntersecting) { var p = demo.play(); if (p && p.catch) p.catch(function () {}); }
          else demo.pause();
        });
      }, { threshold: 0.2 }).observe(demo);
    }
  }

  /* ---------------------------------------------------------- how it works: phone follows the steps */
  (function () {
    var layers = document.querySelectorAll('#howScreen .layer');
    var dots = document.querySelectorAll('#howDots li');
    var steps = document.querySelectorAll('.step');
    function show(n) {
      layers.forEach(function (l) { l.classList.toggle('active', +l.dataset.layer === n); });
      dots.forEach(function (d, j) { d.classList.toggle('on', j === n); });
      steps.forEach(function (s) { s.classList.toggle('on', +s.dataset.step === n); });
    }
    show(0);
    var obs = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) { if (e.isIntersecting) show(+e.target.dataset.step); });
    }, { rootMargin: '-48% 0px -48% 0px' });
    steps.forEach(function (s) { obs.observe(s); });
  })();

  /* ---------------------------------------------------------- the speed race */
  (function () {
    var race = document.getElementById('race');
    var one = document.getElementById('raceOne');
    var multiBox = document.getElementById('raceMulti');
    var tOne = document.getElementById('tOne');
    var tMulti = document.getElementById('tMulti');
    // Measured: 245 MB in 40 s on one connection, 25 s on sixteen. Shown 5x faster.
    var SPEEDUP = 5, ONE = 40, MULTI = 25;
    var cells = [];
    for (var k = 0; k < 16; k++) { var c = document.createElement('i'); multiBox.appendChild(c); cells.push(c); }
    var ends = [], raf = 0, running = false;

    function run() {
      cancelAnimationFrame(raf);
      running = true;
      ends = cells.map(function () { return MULTI * (0.78 + Math.random() * 0.2); });
      ends[Math.floor(Math.random() * 16)] = MULTI;
      var start = performance.now();
      function frame(now) {
        var sec = (now - start) / 1000 * SPEEDUP;
        one.style.width = Math.min(sec / ONE, 1) * 100 + '%';
        cells.forEach(function (c, j) {
          // a little unevenness, like real connections
          var p = Math.min(sec / ends[j], 1);
          c.style.setProperty('--p', p.toFixed(3));
        });
        tOne.textContent = Math.min(Math.floor(sec), ONE) + ' s';
        tMulti.textContent = Math.min(Math.floor(sec), MULTI) + ' s';
        if (sec < ONE) raf = requestAnimationFrame(frame);
        else running = false;
      }
      raf = requestAnimationFrame(frame);
    }
    if (reduced) {
      one.style.width = '100%';
      cells.forEach(function (c) { c.style.setProperty('--p', 1); });
      tOne.textContent = ONE + ' s'; tMulti.textContent = MULTI + ' s';
    } else {
      new IntersectionObserver(function (es, o) {
        es.forEach(function (e) { if (e.isIntersecting) { run(); o.disconnect(); } });
      }, { threshold: 0.5 }).observe(race);
    }
    document.getElementById('raceAgain').addEventListener('click', run);
  })();

  /* ---------------------------------------------------------- counting numbers */
  (function () {
    var obs = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (!e.isIntersecting) return;
        obs.unobserve(e.target);
        var el = e.target, to = +el.dataset.count, start = null;
        var from = to === 0 ? 3 : 0; // zero counts down, for effect
        if (reduced) { el.textContent = to; return; }
        function frame(now) {
          if (start === null) start = now;
          var x = Math.min((now - start) / 1100, 1);
          var eased = 1 - Math.pow(1 - x, 3);
          el.textContent = Math.round(from + (to - from) * eased);
          if (x < 1) requestAnimationFrame(frame);
        }
        requestAnimationFrame(frame);
      });
    }, { threshold: 0.6 });
    document.querySelectorAll('[data-count]').forEach(function (el) { obs.observe(el); });
  })();

  /* ---------------------------------------------------------- drag to scroll the screenshots */
  (function () {
    var strip = document.getElementById('strip');
    var down = false, startX = 0, startLeft = 0;
    strip.addEventListener('pointerdown', function (e) {
      if (e.pointerType !== 'mouse') return;
      down = true; startX = e.clientX; startLeft = strip.scrollLeft;
      strip.classList.add('drag');
    });
    window.addEventListener('pointermove', function (e) {
      if (down) strip.scrollLeft = startLeft - (e.clientX - startX);
    });
    window.addEventListener('pointerup', function () {
      if (down) { down = false; strip.classList.remove('drag'); }
    });
  })();
})();
