const preview = !window.Native;
const N = window.Native || {
  load: () => localStorage.getItem('edgeview') || '',
  save: text => localStorage.setItem('edgeview', text),
  version: () => '1.0.0',
  close() {}, reload() {}, height() {}, clearData() {}, copyLogs() {}
};

const ICONS = {
  add: 'M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6z',
  edit: 'M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z',
  refresh: 'M17.65 6.35A7.96 7.96 0 0 0 12 4a8 8 0 1 0 7.73 10h-2.08A6 6 0 1 1 12 6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z',
  back: 'M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20z',
  info: 'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z',
  up: 'M7.41 15.41 12 10.83l4.59 4.58L18 14l-6-6-6 6z',
  down: 'M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6z',
  remove: 'M6 19a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z',
  settings: 'M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41h-3.84a.48.48 0 0 0-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22L2.74 8.87a.48.48 0 0 0 .12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32a.48.48 0 0 0-.12-.61l-2.01-1.58zM12 15.6a3.6 3.6 0 1 1 0-7.2 3.6 3.6 0 0 1 0 7.2z'
};

const TEXT = {
  en: { add: 'Add site', editSite: 'Edit site', newSite: 'New site', reload: 'Reload', emptyTitle: 'No site yet', emptyText: 'Add an address to open it in full screen.', name: 'Name', address: 'Address', badAddress: 'This address is not valid', save: 'Save', up: 'Move up', down: 'Move down', remove: 'Delete', sure: 'Tap again', settings: 'Settings', about: 'About', language: 'Language', theme: 'Menu theme', light: 'Light', system: 'System', dark: 'Dark', awake: 'Keep screen on', cutout: 'Use the camera area', external: 'Other sites in browser', externalSub: 'Links to another site open outside the app', hint: 'Swipe hint', rotation: 'Rotation', auto: 'Auto', portrait: 'Portrait', landscape: 'Landscape', text: 'Text size', zone: 'Swipe area', small: 'Small', medium: 'Medium', large: 'Large', clear: 'Clear site data', clearSure: 'Tap again, this signs you out', version: 'Version', logs: 'Copy logs', back: 'Back' },
  fr: { add: 'Ajouter', editSite: 'Modifier le site', newSite: 'Nouveau site', reload: 'Recharger', emptyTitle: 'Aucun site', emptyText: "Ajoute une adresse pour l'ouvrir en plein écran.", name: 'Nom', address: 'Adresse', badAddress: "Cette adresse n'est pas valide", save: 'Enregistrer', up: 'Monter', down: 'Descendre', remove: 'Supprimer', sure: 'Confirmer', settings: 'Paramètres', about: 'À propos', language: 'Langue', theme: 'Thème du menu', light: 'Clair', system: 'Système', dark: 'Sombre', awake: "Garder l'écran allumé", cutout: 'Utiliser la zone caméra', external: 'Autres sites au navigateur', externalSub: "Les liens vers un autre site s'ouvrent hors de l'app", hint: 'Repère de glissement', rotation: 'Rotation', auto: 'Auto', portrait: 'Portrait', landscape: 'Paysage', text: 'Taille du texte', zone: 'Zone de glissement', small: 'Petite', medium: 'Moyenne', large: 'Grande', clear: 'Effacer les données des sites', clearSure: 'Touche encore, tu seras déconnecté', version: 'Version', logs: 'Copier les journaux', back: 'Retour' }
};

const DEFAULTS = { lang: 'en', theme: 'system', awake: true, cutout: true, external: true, hint: true, rotation: 'auto', text: 100, zone: 'medium' };
const state = read();
let current = 'home';
let editing = null;

function read() {
  let saved = {};
  try { saved = JSON.parse(N.load() || '{}'); } catch { saved = {}; }
  return { sites: saved.sites || [], active: saved.active || '', settings: { ...DEFAULTS, ...saved.settings } };
}

function store() { N.save(JSON.stringify(state)); }

function t(key) { return TEXT[state.settings.lang][key]; }

function el(tag, props = {}, ...kids) {
  const node = Object.assign(document.createElement(tag), props);
  node.append(...kids.filter(kid => kid != null));
  return node;
}

function icon(name) {
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  svg.setAttribute('viewBox', '0 0 24 24');
  const path = document.createElementNS('http://www.w3.org/2000/svg', 'path');
  path.setAttribute('d', ICONS[name]);
  svg.append(path);
  return svg;
}

function iconButton(name, label, onclick, extra = '') {
  return el('button', { className: 'icon ' + extra, ariaLabel: label, onclick }, icon(name));
}

function button(label, onclick, { kind = '', symbol, disabled = false } = {}) {
  return el('button', { className: 'btn ' + kind, onclick, disabled }, symbol ? icon(symbol) : null, el('span', { textContent: label }));
}

function brand(tag) { return el(tag, {}, el('b', { textContent: 'Edge' }), 'view'); }

function confirmButton(label, sure, action, symbol) {
  let armed = false;
  const node = button(label, () => {
    if (armed) return action();
    armed = true;
    node.lastChild.textContent = sure;
    setTimeout(() => { armed = false; node.lastChild.textContent = label; }, 3500);
  }, { kind: 'bad', symbol });
  return node;
}

function cleanUrl(text) {
  let value = text.trim();
  if (!value || /\s/.test(value)) return null;
  if (!/^[a-z][a-z0-9+.-]*:\/\//i.test(value)) {
    const host = value.split(/[/?#]/)[0];
    const name = host.replace(/:\d+$/, '');
    const local = /:\d+$/.test(host) || /^[\d.]+$/.test(name) || /^\[/.test(name) || !name.includes('.') || /\.(local|lan|home)$/i.test(name);
    value = (local ? 'http://' : 'https://') + value;
  }
  try {
    const url = new URL(value);
    return /^https?:$/.test(url.protocol) && url.hostname ? url.href : null;
  } catch { return null; }
}

function shortUrl(url) { return url.replace(/^https?:\/\//, '').replace(/\/$/, ''); }

function show(name) {
  current = name;
  render();
  document.getElementById('view').scrollTop = 0;
}

function homeView() {
  const nodes = state.sites.map(site => el('div', { className: 'site' + (site.id === state.active ? ' on' : '') },
    el('button', { className: 'pick', onclick: () => pick(site) },
      el('span', { className: 'letter', textContent: ([...site.name][0] || '?').toUpperCase() }),
      el('span', { className: 'text' }, el('b', { textContent: site.name }), el('small', { textContent: shortUrl(site.url) }))),
    iconButton('edit', t('editSite'), () => { editing = site; show('edit'); })));
  if (!nodes.length) {
    nodes.push(el('div', { className: 'empty' }, el('img', { src: 'nova.svg', alt: '' }), el('b', { textContent: t('emptyTitle') }), el('p', { textContent: t('emptyText') })));
  }
  const add = button(t('add'), () => { editing = null; show('edit'); }, { kind: 'main', symbol: 'add' });
  nodes.push(el('div', { className: 'row' }, state.sites.length ? button(t('reload'), () => N.reload(), { symbol: 'refresh' }) : null, add));
  return nodes;
}

function pick(site) {
  state.active = site.id;
  store();
  render();
  N.close();
}

function editView() {
  const site = editing;
  const at = state.sites.indexOf(site);
  const name = el('input', { value: site ? site.name : '', placeholder: 'YouTube', autocomplete: 'off', maxLength: 40 });
  const url = el('input', { value: site ? site.url : '', placeholder: 'youtube.com', autocomplete: 'off', inputMode: 'url', autocapitalize: 'off', spellcheck: false });
  const error = el('p', { className: 'error', hidden: true, textContent: t('badAddress') });
  const submit = () => {
    const href = cleanUrl(url.value);
    if (!href) {
      error.hidden = false;
      measure();
      url.focus();
      return;
    }
    const label = name.value.trim() || new URL(href).hostname;
    if (site) Object.assign(site, { name: label, url: href });
    else {
      const id = Date.now().toString(36) + Math.random().toString(36).slice(2, 6);
      state.sites.push({ id, name: label, url: href });
      state.active = id;
    }
    document.activeElement.blur();
    store();
    show('home');
    if (!site) N.close();
  };
  name.onkeydown = event => { if (event.key === 'Enter') url.focus(); };
  url.onkeydown = event => { if (event.key === 'Enter') submit(); };
  url.oninput = () => { error.hidden = true; };
  const move = step => {
    state.sites.splice(at, 1);
    state.sites.splice(at + step, 0, site);
    store();
    show('home');
  };
  return [
    el('label', { className: 'field' }, el('span', { textContent: t('name') }), name),
    el('label', { className: 'field' }, el('span', { textContent: t('address') }), url),
    error,
    site && state.sites.length > 1 ? el('div', { className: 'row' },
      button(t('up'), () => move(-1), { symbol: 'up', disabled: at === 0 }),
      button(t('down'), () => move(1), { symbol: 'down', disabled: at === state.sites.length - 1 })) : null,
    el('div', { className: 'row' },
      site ? confirmButton(t('remove'), t('sure'), () => {
        state.sites.splice(at, 1);
        if (state.active === site.id) state.active = state.sites.length ? state.sites[0].id : '';
        store();
        show('home');
      }, 'remove') : null,
      button(t('save'), submit, { kind: 'main' }))
  ].filter(Boolean);
}

function set(key, value) {
  state.settings[key] = value;
  store();
  const view = document.getElementById('view');
  const top = view.scrollTop;
  render();
  view.scrollTop = top;
}

function choice(label, key, options) {
  return el('div', { className: 'set' }, el('span', { textContent: label }),
    el('div', { className: 'seg' }, ...options.map(([value, text]) => el('button', { textContent: text, className: state.settings[key] === value ? 'on' : '', onclick: () => set(key, value) }))));
}

function flip(label, key, sub) {
  const on = state.settings[key];
  return el('div', { className: 'set flip' }, el('span', {}, label, sub ? el('small', { textContent: sub }) : null),
    el('button', { className: 'toggle' + (on ? ' on' : ''), role: 'switch', ariaChecked: String(on), ariaLabel: label, onclick: () => set(key, !on) }));
}

function settingsView() {
  const size = state.settings.text;
  return [
    el('div', { className: 'card' },
      choice(t('language'), 'lang', [['en', 'English'], ['fr', 'Français']]),
      choice(t('theme'), 'theme', [['light', t('light')], ['system', t('system')], ['dark', t('dark')]])),
    el('div', { className: 'card' },
      flip(t('awake'), 'awake'),
      flip(t('cutout'), 'cutout'),
      flip(t('external'), 'external', t('externalSub')),
      choice(t('rotation'), 'rotation', [['auto', t('auto')], ['portrait', t('portrait')], ['landscape', t('landscape')]]),
      el('div', { className: 'set' }, el('span', { textContent: t('text') }),
        el('div', { className: 'step' },
          el('button', { textContent: '-', onclick: () => set('text', Math.max(70, size - 10)) }),
          el('b', { textContent: size + ' %' }),
          el('button', { textContent: '+', onclick: () => set('text', Math.min(150, size + 10)) })))),
    el('div', { className: 'card' },
      choice(t('zone'), 'zone', [['small', t('small')], ['medium', t('medium')], ['large', t('large')]]),
      flip(t('hint'), 'hint')),
    el('div', { className: 'row' }, confirmButton(t('clear'), t('clearSure'), () => {
      N.clearData();
      show('home');
    }, 'remove'))
  ];
}

function aboutView() {
  return [
    el('div', { className: 'about' }, el('img', { src: 'icon.svg', alt: '' }), brand('h2'),
      el('p', { textContent: t('version') + ' ' + N.version() }),
      el('div', { className: 'sign' }, el('img', { src: 'nova.svg', alt: '' }), 'NovaFox')),
    el('div', { className: 'row' }, button(t('logs'), () => N.copyLogs()))
  ];
}

function render() {
  const dark = state.settings.theme === 'dark' || (state.settings.theme === 'system' && matchMedia('(prefers-color-scheme: dark)').matches);
  document.documentElement.classList.toggle('dark', dark);
  document.documentElement.lang = state.settings.lang;
  const head = document.getElementById('head');
  if (current === 'home') {
    head.replaceChildren(el('img', { src: 'icon.svg', alt: '' }), brand('h1'),
      iconButton('settings', t('settings'), () => show('settings')),
      iconButton('info', t('about'), () => show('about')));
  } else {
    const title = { edit: editing ? t('editSite') : t('newSite'), settings: t('settings'), about: t('about') }[current];
    head.replaceChildren(iconButton('back', t('back'), () => show('home'), 'lead'), el('h1', { textContent: title }));
  }
  const view = { home: homeView, edit: editView, settings: settingsView, about: aboutView }[current];
  document.getElementById('view').replaceChildren(...view());
  measure();
}

function measure() { N.height(document.getElementById('sheet').offsetHeight); }

window.setSafe = value => {
  document.documentElement.style.setProperty('--safe', value + 'px');
  measure();
};
window.home = () => show('home');
window.back = () => {
  if (current === 'home') return false;
  show('home');
  return true;
};

const sheet = document.getElementById('sheet');
document.documentElement.addEventListener('click', event => {
  if (event.target.isConnected && !sheet.contains(event.target)) N.close();
});
const grip = document.getElementById('grip');
let gripY = 0;
grip.addEventListener('touchstart', event => { gripY = event.touches[0].clientY; });
grip.addEventListener('touchmove', event => {
  if (gripY - event.touches[0].clientY > 24) {
    gripY = -1e6;
    N.close();
  }
});
grip.addEventListener('click', () => N.close());
new ResizeObserver(measure).observe(sheet);
document.fonts.ready.then(measure);
matchMedia('(prefers-color-scheme: dark)').addEventListener('change', render);
if (preview) document.documentElement.style.background = '#777';
render();
