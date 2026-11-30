import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { setApiLang } from './api.js';
import ru from './i18n/ru.js';
import en from './i18n/en.js';
import he from './i18n/he.js';

export const LANGS = [
  { code: 'he', short: 'עב', name: 'עברית', dir: 'rtl' },
  { code: 'en', short: 'EN', name: 'English', dir: 'ltr' },
  { code: 'ru', short: 'RU', name: 'Русский', dir: 'ltr' },
];
const DICTS = { ru, en, he };

function detect() {
  try {
    const saved = localStorage.getItem('cp_lang');
    if (DICTS[saved]) return saved;
  } catch { /* storage unavailable */ }
  for (const l of navigator.languages || [navigator.language || 'en']) {
    const c = String(l).slice(0, 2).toLowerCase();
    if (c === 'iw') return 'he';
    if (DICTS[c]) return c;
  }
  return 'en';
}

const I18nContext = createContext(null);

export function I18nProvider({ children }) {
  const [lang, setLangState] = useState(detect);
  const dict = DICTS[lang];
  const dir = LANGS.find((l) => l.code === lang).dir;

  // Applied synchronously on first render too, so the first API calls already carry the language.
  setApiLang(lang, { network: dict['err.network'], server: dict['err.server'] });

  useEffect(() => {
    document.documentElement.lang = lang;
    document.documentElement.dir = dir;
    document.title = dict['site.title'];
    document.querySelector('meta[name="description"]')?.setAttribute('content', dict['site.desc']);
    try { localStorage.setItem('cp_lang', lang); } catch { /* ignore */ }
  }, [lang, dir, dict]);

  const setLang = useCallback((l) => { if (DICTS[l]) setLangState(l); }, []);

  /** t('key', {name: value}) → string. Values in the dictionary may be functions of the vars. */
  const t = useCallback((key, vars) => {
    const v = dict[key] ?? en[key] ?? key;
    if (typeof v === 'function') return v(vars || {});
    if (typeof v !== 'string' || !vars) return v;
    return v.replace(/\{(\w+)\}/g, (_, k) => (vars[k] ?? `{${k}}`));
  }, [dict]);

  /** Like t(), but vars may be React nodes: returns an array of strings and nodes. */
  const tr = useCallback((key, vars) => {
    const v = dict[key] ?? en[key] ?? key;
    return String(v).split(/(\{\w+\})/g).map((part, i) => {
      const m = part.match(/^\{(\w+)\}$/);
      return m && vars && m[1] in vars ? <span key={i}>{vars[m[1]]}</span> : part;
    });
  }, [dict]);

  const value = useMemo(() => ({ lang, dir, setLang, t, tr, dict }), [lang, dir, setLang, t, tr, dict]);
  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

export const useI18n = () => useContext(I18nContext);
