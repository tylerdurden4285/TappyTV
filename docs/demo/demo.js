// A small copy of TappyTV for the web page. Every channel here is made up, and the picture is Big Buck Bunny.
(() => {
  const tv = document.getElementById('tv');
  if (!tv || !window.ResizeObserver || !tv.replaceChildren) return;      // the picture stays
  const at = (document.currentScript && document.currentScript.src || 'demo/demo.js').replace(/[^/]*$/, '');
  const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const ALL = 'All channels', FAV = 'Favorites', REC = 'Recent', FIND = 'Search';
  const QUALITY = [['Any quality', 0], ['720p and up', 720], ['1080p and up', 1080], ['4K only', 2160]];
  const channels = [
    ['Meadow TV', 'United Kingdom', 'Animation', '#2e7d32', 'Big Buck Bunny', 1080], ['Harbor News', 'United States', 'News', '#1565c0', 'The Morning Tide', 720],
    ['Kitchen Nine', 'United States', 'Cooking', '#c62828', 'Soup for Six', 2160], ['Nordlys', 'Norway', 'Documentary', '#00838f', 'Winter Light', 1080],
    ['Sakura Garden', 'Japan', 'Culture', '#ad1457', 'Tea and Rain', 720], ['Tetsudo Channel', 'Japan', 'Documentary', '#37474f', 'Night Trains', 1080],
    ['Yama Sports', 'Japan', 'Sports', '#c75300', 'Summit Cup', 720], ['Kotori Kids', 'Japan', 'Kids', '#a86400', 'Paper Birds', 2160],
    ['Umi TV', 'Japan', 'General', '#0277bd', 'By the Sea', 1080], ['Canal Brisa', 'Spain', 'General', '#6a1b9a', 'Tarde Azul', 720],
    ['Rio Musica', 'Brazil', 'Music', '#00796b', 'Samba Hour', 1080], ['Maple Movies', 'Canada', 'Movies', '#b71c1c', 'The Long Lake', 720, 'locked'],
    ['Outback One', 'Australia', 'General', '#bf360c', 'Red Road', 2160], ['Lumiere Plus', 'France', 'Movies', '#283593', 'Petit Matin', 1080],
    ['Alpen Radio', 'Switzerland', 'Music', '#455a64', 'Brass at Noon', 720], ['Polder Nieuws', 'Netherlands', 'News', '#b84300', 'Dijk en Dam', 1080],
    ['Cedar Science', 'Canada', 'Science', '#1b5e20', 'Small Planets', 720], ['Paws and Tails', 'United Kingdom', 'Kids', '#8e24aa', 'Cat Nap', 2160],
    ['Beach Day', '', 'Family', '#0277bd', '', 1080], ['Birthday', '', 'Family', '#ad1457', '', 1080], ['Snow Trip', '', 'Family', '#455a64', '', 720],
  ].map(([name, land, group, colour, show, lines, locked], i) => ({ name, land, group, colour, show, lines, locked, list: group === 'Family' ? 1 : 0, clip: i % 4 + 1 }));
  const lists = [{ name: 'Living room', on: true }, { name: 'Family videos', on: false }];
  const favorites = new Set(), recent = [];
  let screen = '', section = ALL, quality = 0, land = '', words = '', landWords = '', side = '', playing = null, cur = null, back = null, timers = {}, talk = 0;

  const el = (tag, props = {}, ...kids) => {
    const e = Object.assign(document.createElement(tag), props);
    e.append(...kids.filter(k => k != null));
    return e;
  };
  const key = (cls, props, ...kids) => el('button', { type: 'button', tabIndex: -1, className: cls, ...props }, ...kids);
  const cat = (pose, cls = '') => el('img', { src: pose === 'normal' ? at + '../tappy.png' : at + 'tappy-' + pose + '.png', alt: '', className: 'pixel ' + cls });
  const wait = (name, ms, f) => { clearTimeout(timers[name]); timers[name] = setTimeout(f, ms); };
  const quiet = () => { for (const t in timers) if (t !== 'toast') clearTimeout(timers[t]); talk++; };

  const stage = el('div', { className: 'stage', tabIndex: 0 });
  stage.setAttribute('role', 'application');
  stage.setAttribute('aria-label', 'TappyTV demo. Use the arrow keys, Enter and Escape.');
  const layer = el('div', { className: 'layer' }), toast = el('div', { className: 'toast' });
  const live = el('div', { className: 'sr' });
  live.setAttribute('aria-live', 'polite');
  stage.append(layer, toast);
  tv.replaceChildren(stage);
  tv.after(live);
  new ResizeObserver(() => {
    const w = tv.clientWidth, small = w < 620;
    tv.classList.toggle('small', small);
    const k = w / (small ? 480 : 960);
    stage.style.transform = `scale(${k})`;
    tv.style.height = Math.round((small ? 440 : 540) * k) + tv.offsetHeight - tv.clientHeight + 'px';
  }).observe(tv);

  const say = text => { toast.textContent = text; toast.classList.add('up'); live.textContent = text; wait('toast', 2200, () => toast.classList.remove('up')); };
  const active = () => channels.filter(c => lists[c.list].on);
  const filtered = () => active().filter(c => c.lines >= QUALITY[quality][1] && (!land || c.land === land));
  const shown = () => {
    const from = filtered(), q = words.trim().toLowerCase();
    if (section === FIND) return q ? from.filter(c => c.name.toLowerCase().includes(q)) : [];
    if (section === FAV) return from.filter(c => favorites.has(c));
    if (section === REC) return recent.filter(c => from.includes(c));
    return section === ALL ? from : from.filter(c => c.group === section);
  };

  // ---- Moving around

  const scope = () => layer.querySelector('.side') || layer;
  const spots = () => [...scope().querySelectorAll('button, input')].filter(b => b.offsetParent);
  function focus(e, quietly) {
    if (!e) return;
    if (cur) cur.classList.remove('on');
    cur = e;
    e.classList.add('on');
    const box = e.closest('.rail, .grid, .rows');
    if (box) {
      const top = e.offsetTop - (box.classList.contains('grid') ? 12 : 0), bottom = e.offsetTop + e.offsetHeight + 14;
      if (top < box.scrollTop) box.scrollTop = top; else if (bottom > box.scrollTop + box.clientHeight) box.scrollTop = bottom - box.clientHeight;
    }
    if (stage.contains(document.activeElement)) (e.tagName === 'INPUT' ? e : stage).focus({ preventScroll: true });
    if (!quietly) live.textContent = e.getAttribute('aria-label') || e.placeholder || e.textContent;
    if (e.dataset.section && e.dataset.section !== section) { section = e.dataset.section; words = ''; drawBrowse('rail'); }
  }
  function move(dx, dy) {
    if (screen === 'watch' && !side) {
      if (dy) { const all = shownWhilePlaying(), i = all.indexOf(playing); play(all[(i + dy + all.length) % all.length]); }
      else if (dx < 0) openChannels(); else bar();
      return;
    }
    if (screen === 'load') return;
    if (!cur || !cur.isConnected || !scope().contains(cur)) return focus(spots()[0]);
    const inGrid = cur.classList.contains('card'), inRail = cur.closest('.rail');
    if (inRail && dx > 0) return focus(layer.querySelector('.card') || layer.querySelector('.head input') || layer.querySelector('.head button'));
    const a = cur.getBoundingClientRect(), ax = a.left + a.width / 2, ay = a.top + a.height / 2;
    let best = null, least = Infinity;
    for (const b of spots()) {
      if (b === cur || inRail && dy && !b.closest('.rail') && !b.classList.contains('cog')) continue;
      const r = b.getBoundingClientRect(), x = r.left + r.width / 2 - ax, y = r.top + r.height / 2 - ay;
      const along = dx ? x * dx : y * dy, off = Math.abs(dx ? y : x);
      if (along < 2 || dx && inGrid && b.classList.contains('card') && off > 5) continue;
      const far = along + off * 2.5;
      if (far < least) { least = far; best = b; }
    }
    if (inGrid && dx < 0 && !(best && best.classList.contains('card'))) best = layer.querySelector('.rail .here');
    focus(best);
  }
  const ok = () => { if (screen === 'watch' && !side) { playing.locked ? play(playing) : bar(true); } else if (cur && cur.isConnected) cur.tagName === 'INPUT' ? cur.focus({ preventScroll: true }) : cur.click(); };
  const held = () => {
    const c = screen === 'watch' && !side ? playing : cur && cur.channel;
    if (c) star(c); else if (cur && cur.dataset.list) say('In the app, this lets you change or remove the list.');
  };
  function goBack() {
    if (side) { side = ''; if (screen === 'watch') { drawWatch(); return; } drawBrowse(); return focus(layer.querySelector('.land')); }
    if (screen === 'watch') { const c = playing; quiet(); drawBrowse(); return focus([...layer.querySelectorAll('.card')].find(b => b.channel === c) || layer.querySelector('.card') || layer.querySelector('.rail .here')); }
    if (screen === 'lists') return load();
    if (cur && !cur.closest('.rail')) return focus(layer.querySelector('.rail .here'));
    stage.blur();
  }
  function star(c) {
    const had = favorites.delete(c);
    if (!had) favorites.add(c);
    say(c.name + (had ? ' removed from Favorites' : ' added to Favorites'));
    if (screen === 'browse') {
      drawBrowse('keep');
      focus([...layer.querySelectorAll('.card')].find(b => b.channel === c) || layer.querySelector('.card') || layer.querySelector('.rail .here'), true);
    } else if (!side) drawWatch();
  }

  // ---- The screens

  const brand = cog => el('div', { className: 'brand' }, cat('normal', 'cat'), el('img', { src: at + '../wordmark.png', alt: 'TappyTV', className: 'word' }), cog);
  const cogKey = () => {
    const b = key('cog', { onclick: openLists });
    b.setAttribute('aria-label', 'Channel lists');
    b.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19.4 13a7.6 7.6 0 0 0 0-2l2.1-1.6-2-3.5-2.5 1a7.5 7.5 0 0 0-1.7-1L15 3.3h-4l-.4 2.6a7.5 7.5 0 0 0-1.7 1l-2.5-1-2 3.5L6.600 11a7.600 7.600 0 0 0 0 2l-2.200 1.600 2 3.500 2.500-1a7.500 7.500 0 0 0 1.700 1l.400 2.600h4l.400-2.600a7.500 7.500 0 0 0 1.700-1l2.500 1 2-3.500zM13 15.500a3.500 3.500 0 1 1 0-7 3.500 3.500 0 0 1 0 7z"/></svg>';
    return b;
  };

  function load() {
    quiet();
    screen = 'load'; side = ''; cur = null;
    const alone = el('div', { className: 'alone layer' }, cat('normal'));
    layer.replaceChildren(brand(null), alone);
    wait('load', 1300, () => { section = ALL; drawBrowse(); focus(layer.querySelector('.card') || layer.querySelector('.alone button') || layer.querySelector('.rail .here'), true); });
  }

  function drawBrowse(from) {
    const scroll = layer.querySelector('.grid') ? layer.querySelector('.grid').scrollTop : 0;
    const railScroll = layer.querySelector('.rail') ? layer.querySelector('.rail').scrollTop : 0;
    screen = 'browse';
    if (!active().length) {
      const open = key('chip', { textContent: 'Channel lists', onclick: openLists });
      layer.replaceChildren(brand(cogKey()), el('div', { className: 'alone layer' }, cat('normal'), 'All your channel lists are off.', open));
      cur = null;
      return focus(open, true);
    }
    const pool = filtered(), groups = [...new Set(active().map(c => c.group))].map(g => [g, pool.filter(c => c.group === g).length]).filter(g => g[1]).sort((a, b) => b[1] - a[1]);
    if (![FIND, FAV, REC, ALL].includes(section) && !groups.some(g => g[0] === section)) section = ALL;
    const rail = el('div', { className: 'rail' }, ...[[FIND, ''], [FAV, ''], [REC, ''], [ALL, pool.length], ...groups].map(([name, count]) => {
      const b = key(name === section ? 'here' : '', { onclick: () => { section = name; if (name !== FIND) words = ''; drawBrowse('rail'); if (name === FIND) { const box = layer.querySelector('.head input'); stage.focus({ preventScroll: true }); focus(box); } } }, name, el('small', { textContent: count }));
      b.dataset.section = name;
      return b;
    }));
    const head = el('div', { className: 'head' });
    if (section === FIND) head.append(el('input', { placeholder: 'Channel name', value: words, tabIndex: -1, oninput: e => { words = e.target.value; fill(); } }));
    else head.append(el('h3', { textContent: section }));
    const total = el('span', { className: 'total' });
    head.append(total);
    if (quality || land) head.append(key('chip', { textContent: 'Clear', onclick: () => { quality = 0; land = ''; drawBrowse(); focus(layer.querySelector('.quality')); } }));
    head.append(key('chip quality' + (quality ? ' set' : ''), { textContent: QUALITY[quality][0], onclick: () => { quality = (quality + 1) % QUALITY.length; drawBrowse(); focus(layer.querySelector('.quality')); } }),
      key('chip land' + (land ? ' set' : ''), { textContent: land || 'All countries', onclick: openLands }));
    const grid = el('div', { className: 'grid' });
    const fill = () => {
      const found = shown();
      total.textContent = found.length ? found.length + (found.length === 1 ? ' channel' : ' channels') : '';
      if (found.length) return grid.replaceChildren(el('div', { className: 'cards' }, ...found.map(card)));
      const why = section === FAV && !favorites.size ? 'No favorites yet.\nHold OK on a channel to add it here.' : section === REC && !recent.length ? 'Channels you watch will show here.'
        : section === FIND && !words.trim() ? 'Type a channel name.' : 'No channel matches.';
      grid.replaceChildren(el('div', { className: 'alone layer' }, cat('normal'), why));
    };
    fill();
    layer.replaceChildren(brand(cogKey()), rail, head, grid);
    rail.scrollTop = railScroll;
    if (from === 'keep') grid.scrollTop = scroll;
    if (from === 'rail') focus(rail.querySelector('.here'), true);
  }

  function card(c) {
    const logo = el('b', { textContent: c.name });
    logo.style.background = c.colour;
    const b = key('card', { onclick: () => play(c) }, el('div', { className: 'logo' }, logo), el('div', { className: 't' }, c.name, favorites.has(c) ? el('i', { textContent: '★' }) : null),
      el('div', { className: 'd', textContent: [c.lines === 2160 ? '4K' : c.lines + 'p', c.land].filter(Boolean).join(' · ') }), el('div', { className: 'n', textContent: c.show ? 'Now: ' + c.show : '' }));
    b.channel = c;
    b.setAttribute('aria-label', c.name + (c.land ? ', ' + c.land : '') + (favorites.has(c) ? ', favorite' : ''));
    return b;
  }

  function openLands() {
    side = 'lands'; landWords = '';
    const rows = el('div', { className: 'rows' });
    const fill = () => {
      const counts = {};
      for (const c of active()) if (c.land && c.lines >= QUALITY[quality][1]) counts[c.land] = (counts[c.land] || 0) + 1;
      const pick = name => () => { land = name; side = ''; drawBrowse(); focus(layer.querySelector('.card') || layer.querySelector('.land')); };
      rows.replaceChildren(...[['', 'All countries'], ...Object.keys(counts).sort().map(n => [n, n])].filter(n => n[1].toLowerCase().includes(landWords.trim().toLowerCase()))
        .map(([value, name]) => key(value === land ? 'here' : '', { onclick: pick(value) }, name, el('small', { textContent: counts[value] || '' }))));
    };
    fill();
    const box = el('input', { placeholder: 'Type a country', tabIndex: -1, oninput: e => { landWords = e.target.value; fill(); } });
    layer.append(el('div', { className: 'side' }, el('h3', { textContent: 'Country' }), box, rows));
    focus(box);
  }

  function openLists() {
    quiet();
    screen = 'lists'; side = '';
    const cat1 = cat('normal'), speech = el('div', { className: 'speech' });
    const rows = el('div', { className: 'rows' });
    const fill = i => {
      const on = lists.filter(l => l.on).length;
      rows.replaceChildren(...[key('', { onclick: () => { const all = on < lists.length; lists.forEach(l => { l.on = all; }); fill(0); } }, 'All lists', el('small', { textContent: on === lists.length ? 'On' : on ? on + ' of ' + lists.length + ' on' : 'Off' })),
        ...lists.map((l, n) => {
          const b = key(l.on ? 'here' : '', { onclick: () => { l.on = !l.on; fill(n + 1); } }, l.name, el('small', { textContent: l.on ? channels.filter(c => c.list === n).length + ' channels · On' : 'Off' }));
          b.dataset.list = n;
          return b;
        }), key('', { textContent: 'Add a list', onclick: () => say('In the app, you type the address of your channel list here.') })]);
      focus(rows.children[i], true);
    };
    layer.replaceChildren(el('div', { className: 'layer set' }, el('h2', { textContent: 'Channel lists' }), rows, el('div', { className: 'says' }, cat1, el('div', { className: 'point' }), speech)));
    fill(1);
    speak(cat1, speech, 'Press OK to turn a list on or off. Try Family videos!\n\nI only play the lists you add. Please use ones you have the right to watch where you live.\n\nPress Back to see the channels.');
  }

  function speak(face, box, text) {
    const mine = ++talk, hidden = el('span');
    const said = document.createTextNode('');
    box.replaceChildren(said, hidden);
    let n = calm ? text.length : 0;
    const open = at + 'tappy-talk.png', shut = face.src;
    new Image().src = open;
    const next = () => {
      if (mine !== talk || !box.isConnected) return;
      said.data = text.slice(0, n); hidden.textContent = text.slice(n);
      const stop = /[.!?]/.test(text[n - 1] || '') && /\s/.test(text[n] || '');
      face.src = n >= text.length || stop || (n >> 2) % 2 ? shut : open;
      if (n++ < text.length) setTimeout(next, stop ? 260 : 24);
    };
    next();
  }

  // ---- Watching

  let order = [];
  const shownWhilePlaying = () => order.length ? order : active();
  function play(c) {
    if (screen !== 'watch') order = shown();
    quiet();
    playing = c; side = '';
    const i = recent.indexOf(c);
    if (i >= 0) recent.splice(i, 1);
    recent.unshift(c);
    drawWatch(true);
  }
  function drawWatch(fresh) {
    screen = 'watch';
    const c = playing;
    if (!fresh && layer.querySelector('video')) { layer.querySelector('.side')?.remove(); cur = null; return bar(); }
    cur = null;
    const face = cat('normal'), note = el('span'), cover = el('div', { className: 'alone layer' }, face, note), detail = el('span');
    const film = el('video', { muted: true, loop: true, playsInline: true, preload: 'auto' });
    film.setAttribute('muted', '');
    layer.replaceChildren(el('div', { className: 'layer watch' }, film, cover, el('div', { className: 'bar' }, el('div', {}, el('strong'), detail), el('div', { className: 'keys' }, '▲▼ Change channel', el('br'), '◀ Channel list', el('br'), 'Hold OK Favorite'))));
    bar();
    if (c.locked) {
      wait('film', 1100, () => { face.src = at + 'tappy-shocked.png'; note.textContent = `This channel looks locked to ${c.land}.\nPlease use a ${c.land} VPN or try another channel.\nPress OK to try again, or ▼ for the next channel.`; live.textContent = note.textContent; });
      return;
    }
    let ready = 2;
    const count = () => { ready = Math.min(30, ready + 4); film.ready = ready; line(); if (ready < 30) wait('buffer', 1000, count); };
    film.onplaying = () => { cover.hidden = true; film.onplaying = null; count(); };
    film.onerror = () => { face.src = at + 'tappy-shocked.png'; note.textContent = 'This channel is not answering.\nPress ▼ for the next channel.'; };
    film.src = at + 'clip-' + c.clip + '.mp4';
    film.play().catch(() => {});
  }
  function line() {
    const box = layer.querySelector('.bar'), c = playing, film = layer.querySelector('video');
    if (!box) return;
    box.querySelector('strong').textContent = c.name + (favorites.has(c) ? '  ★' : '');
    box.querySelector('strong + span').textContent = [c.show && 'Now: ' + c.show, c.lines === 2160 ? '4K' : c.lines + 'p', film.ready && film.ready + ' s buffered'].filter(Boolean).join('   ·   ');
  }
  function bar(toggle) {
    const box = layer.querySelector('.bar');
    line();
    const off = toggle && !box.classList.contains('off');
    box.classList.toggle('off', !!off);
    wait('bar', 5000, () => box.classList.add('off'));
  }
  function openChannels() {
    side = 'channels';
    const rows = el('div', { className: 'rows' }, ...shownWhilePlaying().map(c => key(c === playing ? 'here' : '', { onclick: () => play(c) }, c.name, el('small', { textContent: c.lines === 2160 ? '4K' : c.lines + 'p' }))));
    layer.append(el('div', { className: 'side' }, el('h3', { textContent: 'Channels' }), rows));
    focus(rows.querySelector('.here') || rows.firstChild);
  }

  // ---- Keys, mouse, touch and the remote under the screen

  let hold = 0, long = false;
  const press = () => { if (hold) return; long = false; hold = setTimeout(() => { long = true; held(); }, 550); };
  const release = act => { if (!hold) return; clearTimeout(hold); hold = 0; if (act && !long) ok(); };
  const ARROWS = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] };
  stage.addEventListener('keydown', e => {
    if (e.ctrlKey || e.metaKey || e.altKey) return;
    const typing = e.target.tagName === 'INPUT', arrow = ARROWS[e.key];
    if (arrow) {
      if (typing && arrow[0] && e.target.value) return;
      e.preventDefault(); move(...arrow);
    } else if (e.key === 'Enter') {
      e.preventDefault();
      if (typing) { const first = scope().querySelector(side ? '.rows button' : '.card'); if (first) side && landWords ? first.click() : focus(first); } else press();
    } else if (e.key === ' ' && !typing) { e.preventDefault(); press(); }
    else if (e.key === 'Escape' || e.key === 'Backspace' && !typing) { e.preventDefault(); goBack(); }
  });
  stage.addEventListener('keyup', e => { if (e.key === 'Enter' || e.key === ' ') release(true); });
  stage.addEventListener('blur', () => release(false));
  stage.addEventListener('pointerdown', e => {
    const b = e.target.closest('button, input');
    long = false;
    if (b) { if (cur) cur.classList.remove('on'); cur = b; b.classList.add('on'); }
    clearTimeout(hold);
    hold = setTimeout(() => { hold = 0; long = true; held(); }, 550);
  });
  // the screen keeps the keyboard, because a clicked button is often redrawn
  stage.addEventListener('mousedown', e => { if (e.target.tagName !== 'INPUT') { e.preventDefault(); stage.focus({ preventScroll: true }); } });
  const lift = () => { clearTimeout(hold); hold = 0; };
  for (const type of ['pointerup', 'pointercancel', 'pointerleave']) stage.addEventListener(type, lift);
  stage.addEventListener('contextmenu', e => { if (e.target.closest('.card')) e.preventDefault(); });
  stage.addEventListener('click', e => {
    if (long) { long = false; e.stopPropagation(); e.preventDefault(); return; }
    if (screen === 'watch' && !side && e.detail) playing.locked ? play(playing) : bar(true);
  }, true);
  stage.addEventListener('wheel', e => {
    const box = e.target.closest('.grid, .rail, .rows');
    if (!box || !stage.contains(document.activeElement)) return;
    const before = box.scrollTop;
    box.scrollTop += e.deltaY;
    if (box.scrollTop !== before) e.preventDefault();
  }, { passive: false });
  let drag = null;
  stage.addEventListener('touchstart', e => { const box = e.target.closest('.grid, .rail, .rows'); drag = box && { box, y: e.touches[0].clientY, top: box.scrollTop }; }, { passive: true });
  stage.addEventListener('touchmove', e => {
    if (!drag) return;
    lift();
    const before = drag.box.scrollTop;
    drag.box.scrollTop = drag.top + (drag.y - e.touches[0].clientY) * (stage.offsetWidth / stage.getBoundingClientRect().width);
    if (drag.box.scrollTop !== before && e.cancelable) e.preventDefault();
  }, { passive: false });

  const remote = document.getElementById('remote');
  remote.hidden = false;
  for (const b of remote.querySelectorAll('button')) {
    const does = b.dataset.key;
    b.addEventListener('mousedown', e => e.preventDefault());
    b.addEventListener('pointerdown', () => { if (does === 'ok') press(); });
    if (does === 'ok') {
      b.addEventListener('pointerup', () => release(true));
      b.addEventListener('pointerleave', () => release(false));
      b.addEventListener('contextmenu', e => e.preventDefault());
      b.addEventListener('click', e => { if (!e.detail) ok(); });      // from a keyboard
    } else b.addEventListener('click', () => does === 'back' ? goBack() : move(...ARROWS[does]));
  }
  load();
})();
