import { useState } from 'react';
import { ErrorBox, ProfessionCard, Spinner } from '../components.jsx';
import { navigate, useAsync, useDebounced, useTitle } from '../hooks.js';
import { useI18n } from '../i18n.jsx';
import { api } from '../api.js';

const TABS = ['all', 'old', 'stable', 'new'];

export default function Catalog({ query }) {
  const { t } = useI18n();
  useTitle(t('catalog.title'));
  const category = TABS.includes(query.cat) ? query.cat : 'all';
  const [q, setQ] = useState('');
  const [sort, setSort] = useState('');
  const dq = useDebounced(q.trim(), 250);

  const { loading, data, error } = useAsync(() => api.professions({ category, q: dq, sort }), [category, dq, sort]);
  const items = data?.items ?? [];

  return (
    <div className="container page fade-in">
      <header className="page-head">
        <span className="eyebrow">{t('catalog.eyebrow')}</span>
        <h1>{t('catalog.h1')}</h1>
        <p>{t('catalog.sub')}</p>
      </header>

      <div className="toolbar">
        <div className="chips" role="tablist" aria-label={t('catalog.tabs')}>
          {TABS.map((k) => (
            <button key={k} role="tab" aria-selected={category === k} data-cat={k} className={`chip ${category === k ? 'on' : ''}`}
              onClick={() => navigate(k === 'all' ? '/catalog' : `/catalog?cat=${k}`)}>{t(`cat.${k}`)}</button>
          ))}
        </div>
        <input className="field search" type="search" placeholder={t('catalog.search.ph')} value={q}
          onChange={(e) => setQ(e.target.value)} aria-label={t('catalog.search.aria')} />
        <select className="field" value={sort} onChange={(e) => setSort(e.target.value)} aria-label={t('catalog.sort.aria')}>
          <option value="">{t('sort.relevance')}</option>
          <option value="demand">{t('sort.demand')}</option>
          <option value="salary">{t('sort.salary')}</option>
          <option value="risk">{t('sort.risk')}</option>
          <option value="title">{t('sort.title')}</option>
        </select>
      </div>

      {error && <ErrorBox message={error} />}
      {loading && !data && <Spinner />}
      {data && (
        items.length === 0
          ? <p className="empty">{t('catalog.empty')}</p>
          : <div className="grid">{items.map((p) => <ProfessionCard key={p.id} p={p} />)}</div>
      )}
    </div>
  );
}
