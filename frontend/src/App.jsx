import { useEffect, useState } from 'react';
import { Icon } from './components.jsx';
import { SavedProvider, useAsync, useRoute, useSavedState } from './hooks.js';
import { LANGS, useI18n } from './i18n.jsx';
import { api } from './api.js';
import Home from './pages/Home.jsx';
import Catalog from './pages/Catalog.jsx';
import Profession from './pages/Profession.jsx';
import Advisor from './pages/Advisor.jsx';
import Quiz from './pages/Quiz.jsx';
import Compare from './pages/Compare.jsx';
import Saved from './pages/Saved.jsx';
import About from './pages/About.jsx';

export const REPO_URL = 'https://github.com/SimaKogan/careerpath-ai';

const NAV = [
  ['/catalog', 'nav.catalog'],
  ['/advisor', 'nav.advisor'],
  ['/quiz', 'nav.quiz'],
  ['/compare', 'nav.compare'],
  ['/saved', 'nav.saved'],
  ['/about', 'nav.about'],
];

function ThemeToggle() {
  const { t } = useI18n();
  const [theme, setTheme] = useState(document.documentElement.dataset.theme || 'light');
  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    try { localStorage.setItem('cp_theme', theme); } catch { /* ignore */ }
  }, [theme]);
  return (
    <button className="icon-btn" onClick={() => setTheme(theme === 'dark' ? 'light' : 'dark')}
      aria-label={theme === 'dark' ? t('theme.light') : t('theme.dark')}>
      <Icon name={theme === 'dark' ? 'sun' : 'moon'} />
    </button>
  );
}

function LangSwitch() {
  const { lang, setLang, t } = useI18n();
  return (
    <div className="lang" role="group" aria-label={t('a11y.lang')}>
      {LANGS.map((l) => (
        <button key={l.code} lang={l.code} className={lang === l.code ? 'on' : ''} aria-pressed={lang === l.code}
          title={l.name} onClick={() => setLang(l.code)}>{l.short}</button>
      ))}
    </div>
  );
}

/** Developer-only: shown with #/…?debug=1, never in the normal user interface. */
function ModePill() {
  const { data } = useAsync(() => api.health(), []);
  if (!data) return null;
  const live = data.llm.mode === 'vertex-ai';
  return (
    <span className={`mode-pill ${live ? 'live' : ''}`} title="Answer generation mode">
      <i />{live ? `Gemini · ${data.llm.model}` : 'RAG · no LLM'}
    </span>
  );
}

function Router({ route }) {
  const { t } = useI18n();
  const { path, query } = route;
  if (path === '/') return <Home />;
  if (path === '/catalog') return <Catalog query={query} />;
  if (path.startsWith('/profession/')) return <Profession id={decodeURIComponent(path.slice('/profession/'.length))} />;
  if (path === '/advisor') return <Advisor query={query} />;
  if (path === '/quiz') return <Quiz />;
  if (path === '/compare') return <Compare query={query} />;
  if (path === '/saved') return <Saved />;
  if (path === '/about') return <About />;
  return (
    <div className="container page"><h1>{t('notfound.title')}</h1><p className="note"><a href="#/">{t('notfound.home')}</a></p></div>
  );
}

export default function App() {
  const { lang, t } = useI18n();
  const route = useRoute();
  const saved = useSavedState();
  const debug = route.query.debug === '1';
  const [menu, setMenu] = useState(false);
  useEffect(() => { setMenu(false); }, [route.path, lang]);
  useEffect(() => {
    if (!menu) return undefined;
    const onKey = (e) => { if (e.key === 'Escape') setMenu(false); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [menu]);
  return (
    <SavedProvider value={saved}>
      <header className="topbar">
        <div className="container">
          <a className="brand" href="#/" aria-label={t('a11y.home')}>
            <svg viewBox="0 0 64 64" aria-hidden="true"><rect width="64" height="64" rx="14" fill="currentColor" /><path d="M14 44 L28 30 L36 38 L50 20" fill="none" stroke="var(--bg)" strokeWidth="5" strokeLinecap="round" strokeLinejoin="round" /><circle cx="50" cy="20" r="5" fill="var(--accent)" /></svg>
            <span dir="ltr">CareerPath<em>·AI</em></span>
          </a>
          <nav id="main-nav" className={`nav${menu ? ' open' : ''}`} aria-label={t('a11y.nav')}>
            {NAV.map(([to, key]) => (
              <a key={to} href={`#${to}`} className={route.path === to ? 'active' : ''}>
                {t(key)}{to === '/saved' && saved.ids.size > 0 ? ` (${saved.ids.size})` : ''}
              </a>
            ))}
          </nav>
          {debug && <ModePill />}
          <LangSwitch />
          <ThemeToggle />
          <button className="icon-btn burger" aria-expanded={menu} aria-controls="main-nav"
            aria-label={menu ? t('a11y.menuClose') : t('a11y.menuOpen')} onClick={() => setMenu(!menu)}>
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
              {menu ? <path d="M6 6l12 12M18 6L6 18" /> : <path d="M4 7h16M4 12h16M4 17h16" />}
            </svg>
          </button>
        </div>
      </header>
      {menu && <div className="nav-backdrop" onClick={() => setMenu(false)} aria-hidden="true" />}
      {/* re-mounting on language change refetches all content in the new language */}
      <main key={lang}><Router route={route} /></main>
      <footer className="footer">
        <div className="container">
          <span>CareerPath AI</span>
          <span>{t('footer.note')}</span>
          <a href={REPO_URL} target="_blank" rel="noopener noreferrer">{t('footer.source')}</a>
        </div>
      </footer>
    </SavedProvider>
  );
}
