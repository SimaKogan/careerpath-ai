import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { api } from './api.js';
import { useI18n } from './i18n.jsx';

// ---------- hash router ----------
function parseHash() {
  const h = location.hash.replace(/^#/, '') || '/';
  const [path, qs] = h.split('?');
  return { path: path || '/', query: Object.fromEntries(new URLSearchParams(qs || '')) };
}

export function useRoute() {
  const [route, setRoute] = useState(parseHash);
  useEffect(() => {
    const onChange = () => {
      setRoute(parseHash());
      window.scrollTo(0, 0);
    };
    addEventListener('hashchange', onChange);
    return () => removeEventListener('hashchange', onChange);
  }, []);
  return route;
}

export const navigate = (to) => { location.hash = to; };

// ---------- async data ----------
export function useAsync(fn, deps) {
  const [state, setState] = useState({ loading: true, data: null, error: null });
  const run = useRef(0);
  useEffect(() => {
    const id = ++run.current;
    setState((s) => ({ ...s, loading: true, error: null }));
    fn().then(
      (data) => id === run.current && setState({ loading: false, data, error: null }),
      (error) => id === run.current && setState({ loading: false, data: null, error: error.message }),
    );
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  return state;
}

export function useDebounced(value, ms = 250) {
  const [v, setV] = useState(value);
  useEffect(() => {
    const t = setTimeout(() => setV(value), ms);
    return () => clearTimeout(t);
  }, [value, ms]);
  return v;
}

export function useTitle(title) {
  const { dict } = useI18n();
  useEffect(() => {
    document.title = title ? `${title} · CareerPath AI` : dict['site.title'];
  }, [title, dict]);
}

// ---------- saved professions (shared state) ----------
const SavedContext = createContext({ ids: new Set(), toggle: () => {} });
export const SavedProvider = SavedContext.Provider;
export const useSaved = () => useContext(SavedContext);

export function useSavedState() {
  const [ids, setIds] = useState(new Set());
  useEffect(() => {
    api.saved().then((r) => setIds(new Set(r.items.map((p) => p.id)))).catch(() => {});
  }, []);
  const toggle = useCallback(async (id) => {
    const had = ids.has(id);
    setIds((prev) => { const n = new Set(prev); had ? n.delete(id) : n.add(id); return n; }); // optimistic
    try {
      await (had ? api.unsave(id) : api.save(id));
    } catch {
      setIds((prev) => { const n = new Set(prev); had ? n.add(id) : n.delete(id); return n; }); // rollback
    }
  }, [ids]);
  return { ids, toggle };
}
