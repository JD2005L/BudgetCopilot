// Notes and repeats someone's taps on the bank's pages (bank/BankPage.kt), only while they have that turned on. It stays out of the bank's
// sign-in address and out of any page with a password box: see mayTouch in bank/Repeat.kt and the first lines here. It sends nothing
// anywhere. What it notes waits here until the app asks for it, with # for every number.
(() => {
  const host = location.hostname;
  if (/(^|[.-])(auth|passport|login|signin|sso)([.-]|$)/i.test(host)) return 'sign-in page';
  const shown = e => !!(e && e.getClientRects().length && getComputedStyle(e).visibility !== 'hidden');
  const inside = root => { let l = [...root.querySelectorAll('*')]; for (const e of [...l]) if (e.shadowRoot) l = l.concat(inside(e.shadowRoot)); return l; };
  if (inside(document).some(e => e.matches('input[type=password]') && shown(e))) return 'password field on the page';
  if (window.__repeat) return 'ready';

  const TAP = 'a,button,summary,label,input[type=button],input[type=submit],input[type=radio],input[type=checkbox],[role=button],[role=link],[role=menuitem],[role=menuitemradio],[role=option],[role=tab],[role=radio],[role=checkbox],[role=gridcell],[role=combobox],[onclick],[tabindex="0"]';
  // Numbers never leave the page: an account number, a balance or a phone number is one #, whatever its length, so a new balance still matches.
  const plain = t => (t || '').replace(/\s+/g, ' ').trim().replace(/\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.? (?=\d)/gi, '').replace(/[-−(]?\$? ?\d[\d,.]*\)?/g, ' #').replace(/#( ?#)+/g, '#').replace(/\s+/g, ' ').trim().slice(0, 90);
  const words = e => plain(e.getAttribute('aria-label') || e.innerText || e.value || e.title || (e.querySelector && e.querySelector('[aria-label],[title],img[alt]') || { getAttribute: () => '' }).getAttribute('aria-label') || '');
  const mark = e => ['data-testid', 'data-test', 'id', 'name'].map(k => e.getAttribute(k)).find(v => v && v.length < 60 && !/\d{3}/.test(v)) || '';
  const css = e => { const p = []; while (e && e.nodeType === 1 && p.length < 6) { const t = e.tagName, s = e.parentElement ? [...e.parentElement.children].filter(x => x.tagName === t) : [e]; p.unshift(t.toLowerCase() + (s.length > 1 ? ':nth-of-type(' + (s.indexOf(e) + 1) + ')' : '')); e = e.parentElement; } return p.join('>'); };
  const same = (s, e) => e.tagName === s.tag && words(e) === s.words && mark(e) === s.mark;
  const MONTHS = 'january february march april may june july august september october november december'.split(' ');
  // The way a date is written in a box or on a calendar's day, so that another date can be written the same way.
  const layout = v => {
    let m;
    if (/^\d{4}-\d{2}-\d{2}$/.test(v)) return 'Y-M-D';
    if (/^\d{4}\/\d{2}\/\d{2}$/.test(v)) return 'Y/M/D';
    if ((m = /^(\d{1,2})([\/-])(\d{1,2})[\/-]\d{4}$/.exec(v))) return +m[1] > 12 ? 'D' + m[2] + 'M' + m[2] + 'Y' : 'M' + m[2] + 'D' + m[2] + 'Y';
    return '';
  };
  const dayOf = e => { const t = e.getAttribute('aria-label') || ''; const m = MONTHS.findIndex(x => new RegExp('\\b' + x.slice(0, 3), 'i').test(t)), d = /\b(\d{1,2})(st|nd|rd|th)?\b(?!\s*:)/.exec(t), y = /\b(20\d\d)\b/.exec(t); return m >= 0 && d && y ? y[1] + '-' + String(m + 1).padStart(2, '0') + '-' + d[1].padStart(2, '0') : ''; };

  const KEY = '__repeat_notes';
  const note = o => { try { const l = JSON.parse(sessionStorage.getItem(KEY) || '[]'); l.push(o); sessionStorage.setItem(KEY, JSON.stringify(l)); } catch (_) {} };
  let on = false, files = [];
  const RISK = /\b(transfer|send|pay|e-?transfer|trade|buy|sell|redeem|invest|make a payment|move money|apply (now|for))\b/i;
  const label = e => plain(e.getAttribute('aria-label') || (e.labels && e.labels[0] && e.labels[0].innerText) || e.placeholder);
  const dates = () => inside(document).filter(x => x.tagName === 'INPUT' && shown(x) && !/^(radio|checkbox|button|submit|password)$/.test(x.type) && layout(x.value));
  // The last day asked for is today. The first one is the start date.
  const last = e => /\b(to|end|until|through)\b/i.test(label(e) + ' ' + mark(e).replace(/([a-z])([A-Z])|[-_]/g, '$1 $2')) || dates().indexOf(e) > 0;
  const dated = e => ({ how: 'date', tag: 'INPUT', dated: layout(e.value), last: last(e), mark: mark(e), css: css(e), words: label(e) });
  let noted = new WeakSet();

  document.addEventListener('click', ev => {
    if (!on || !ev.isTrusted) return;
    const e = ev.composedPath().find(x => x.matches && x.matches(TAP)) || ev.target;
    if (!e || !e.tagName || e.tagName === 'SELECT' || e.tagName === 'OPTION' || e.tagName === 'HTML' || e.tagName === 'BODY') return;
    if (e.tagName === 'INPUT' && !/^(button|submit|radio|checkbox)$/.test(e.type)) return;
    if (e.tagName === 'LABEL' && e.control && !/^(radio|checkbox)$/.test(e.control.type)) return;
    const s = { how: 'tap', tag: e.tagName, words: words(e), mark: mark(e), css: css(e) };
    if (RISK.test(s.words)) return note({ how: 'left out', words: s.words });
    const day = dayOf(e);
    if (day) { s.how = 'day'; s.words = ''; }
    else if (/^\d{1,2}$/.test((e.innerText || '').trim()) && e.closest('[role=grid],table,[class*=calendar i],[class*=picker i]')) { s.how = 'day'; s.words = ''; s.bare = true; }
    s.nth = Math.max(0, inside(document).filter(x => same(s, x) && shown(x)).indexOf(e));
    // A start date that was left as the bank filled it in is still one to fill in next time.
    if (s.how === 'tap') for (const d of dates()) if (!noted.has(d) && !last(d)) { noted.add(d); note(dated(d)); }
    note(s);
  }, true);
  document.addEventListener('change', ev => {
    if (!on || !ev.isTrusted) return;
    const e = ev.composedPath()[0];
    if (e.tagName === 'SELECT') return note({ how: 'choose', tag: 'SELECT', mark: mark(e), css: css(e), words: plain(e.selectedOptions[0] && e.selectedOptions[0].text), nth: e.selectedIndex });
    if (e.tagName !== 'INPUT' || /^(radio|checkbox|button|submit|password)$/.test(e.type)) return;
    // Anything else that was typed is not kept, not even its length.
    if (layout(e.value)) { noted.add(e); return note(dated(e)); }
    note({ how: 'left out', words: 'something typed' });
  }, true);

  const keep = b => { try { b.arrayBuffer().then(x => { if (x.byteLength > 5e6) return; let s = ''; const u = new Uint8Array(x); for (let i = 0; i < u.length; i += 8192) s += String.fromCharCode(...u.subarray(i, i + 8192)); files.push(btoa(s)); }); } catch (_) {} };
  const make = URL.createObjectURL;
  URL.createObjectURL = function (b) { if (on && b instanceof Blob && !/^(image|font|video|audio|text\/javascript|application\/javascript)/.test(b.type)) keep(b); return make.apply(URL, arguments); };

  const find = (s, patient) => {
    const all = inside(document).filter(x => x.tagName === s.tag && shown(x) && !x.disabled && x.getAttribute('aria-disabled') !== 'true');
    const exact = all.filter(x => (s.how === 'tap' ? same(s, x) : s.mark && mark(x) === s.mark));
    // The second one of two that look the same may still be on its way.
    if (exact.length) return exact[s.nth || 0] || (patient ? null : exact[exact.length - 1]);
    if (s.mark) { const m = all.filter(x => mark(x) === s.mark); if (m.length === 1) return m[0]; }
    // An account says more or less after its number on another day.
    const head = w => w.split('#')[0].trim();
    if (s.how === 'tap' && s.words.includes('#') && head(s.words).length > 3) { const h = all.filter(x => head(words(x)) === head(s.words) && x.matches(TAP)); if (h.length === 1) return h[0]; }
    // Without the same words on it, its place on the page alone isn't enough, except for a box that has none.
    if (s.how !== 'tap' || !s.words) { const c = document.querySelector(s.css); if (c && shown(c) && (s.how !== 'tap' || !words(c))) return c; }
    return null;
  };
  const press = e => { const r = e.getBoundingClientRect(), o = { bubbles: true, cancelable: true, composed: true, clientX: r.x + r.width / 2, clientY: r.y + r.height / 2, button: 0 };
    for (const t of ['pointerdown', 'mousedown', 'pointerup', 'mouseup']) e.dispatchEvent(new (t[0] === 'p' ? PointerEvent : MouseEvent)(t, { ...o, pointerId: 1, isPrimary: true, pointerType: 'touch' }));
    e.click(); };
  const put = (e, v) => { const p = e.tagName === 'SELECT' ? HTMLSelectElement : HTMLInputElement; Object.getOwnPropertyDescriptor(p.prototype, 'value').set.call(e, v); for (const t of ['input', 'change']) e.dispatchEvent(new Event(t, { bubbles: true })); e.dispatchEvent(new FocusEvent('focusout', { bubbles: true })); };

  window.__repeat = {
    on: v => { on = v; if (v) return 'on'; return 'off'; },
    clear: done => { sessionStorage.removeItem(KEY); files = []; noted = new WeakSet(done ? dates() : []); },
    take: () => { const l = JSON.parse(sessionStorage.getItem(KEY) || '[]'), f = files; if (l.length) sessionStorage.removeItem(KEY); files = []; return JSON.stringify({ steps: l, files: f }); },
    // One step, once. The app asks again until it is there or time is up.
    play: (s, date, patient) => {
      if (RISK.test(s.words || '')) return 'refused';
      let e;
      if (s.how === 'day') {
        if (s.bare) return 'a calendar that does not say its dates';
        e = inside(document).find(x => shown(x) && x.matches(TAP + ',td,[aria-label]') && dayOf(x) === date);
      } else e = find(s, patient);
      if (!e) return 'not yet';
      // The button may say something else by now.
      if (s.how === 'tap' && RISK.test(words(e))) return 'refused';
      e.scrollIntoView({ block: 'center' });
      const was = e.style.outline; e.style.outline = '4px solid #2B3FD9'; setTimeout(() => { e.style.outline = was; }, 900);
      if (s.how === 'date') { const [y, m, d] = date.split('-'); put(e, s.dated.replace('Y', y).replace('M', m).replace('D', d)); return 'done'; }
      if (s.how === 'choose') { const l = [...e.options], o = [l[s.nth], ...l].find(x => x && plain(x.text) === s.words); if (!o) return 'not yet'; put(e, o.value); return 'done'; }
      setTimeout(() => press(e), 350);
      return 'done';
    },
    // What could be tapped instead, for working out what changed. The app hides every word it doesn't know before it is shown.
    see: () => JSON.stringify([...new Set(inside(document).filter(x => x.matches(TAP) && shown(x)).map(x => x.tagName.toLowerCase() + ' ' + words(x)))].slice(0, 40)),
  };
  return 'ready';
})()
