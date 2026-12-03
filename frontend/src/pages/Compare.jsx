import { useEffect, useState } from 'react';
import { Dots, ErrorBox, Meter, Radar, Spinner, catClass } from '../components.jsx';
import { navigate, useAsync, useTitle } from '../hooks.js';
import { useI18n } from '../i18n.jsx';
import { api } from '../api.js';
import { ProfIcon } from '../profIcons.jsx';

const COLORS = ['var(--accent)', 'var(--stable)', 'var(--new)'];

export default function Compare({ query }) {
  const { t, dict } = useI18n();
  useTitle(t('compare.title'));
  const all = useAsync(() => api.professions({ sort: 'title' }), []);
  const ids = (query.ids || '').split(',').filter(Boolean).slice(0, 3);
  const [picks, setPicks] = useState(ids.length ? ids : ['', '']);
  useEffect(() => { setPicks((p) => { const n = ids.length ? [...ids] : p; while (n.length < 2) n.push(''); return n; }); }, [query.ids]); // eslint-disable-line

  const chosen = picks.filter(Boolean);
  const cmp = useAsync(() => (chosen.length >= 2 ? api.compare(chosen) : Promise.resolve(null)), [chosen.join(',')]);

  const setPick = (i, v) => {
    const n = [...picks]; n[i] = v;
    setPicks(n);
    const sel = n.filter(Boolean);
    navigate(sel.length ? `/compare?ids=${sel.join(',')}` : '/compare');
  };

  const items = cmp.data?.items;
  const options = all.data?.items ?? [];

  return (
    <div className="container page fade-in">
      <header className="page-head">
        <span className="eyebrow">{t('compare.eyebrow')}</span>
        <h1>{t('compare.h1')}</h1>
        <p>{t('compare.sub')}</p>
      </header>

      <div className="cmp-pick">
        {[0, 1, 2].map((i) => (
          <select key={i} className="field" value={picks[i] || ''} onChange={(e) => setPick(i, e.target.value)} aria-label={t('compare.pick', { n: i + 1 })}>
            <option value="">{i < 2 ? t('compare.pick.ph', { n: i + 1 }) : t('compare.pick.opt')}</option>
            {options.map((o) => <option key={o.id} value={o.id} disabled={picks.includes(o.id) && picks[i] !== o.id}>{o.title}</option>)}
          </select>
        ))}
      </div>

      {cmp.error && <ErrorBox message={cmp.error} />}
      {cmp.loading && chosen.length >= 2 && <Spinner />}
      {chosen.length < 2 && <p className="empty">{t('compare.min')}</p>}

      {items && (
        <div className="fade-in" style={{ display: 'grid', gap: 24 }}>
          <div className="table-wrap">
            <table className="cmp">
              <thead><tr><th /> {items.map((p) => <th key={p.id}><a href={`#/profession/${p.id}`} style={{ textDecoration: 'none' }}><span className={`cmp-name ${catClass(p.category)}`}><ProfIcon id={p.icon} size="inline" />{p.title}</span></a></th>)}</tr></thead>
              <tbody>
                <tr><th>{t('row.category')}</th>{items.map((p) => <td key={p.id}>{t(`cat.${p.category}`)}</td>)}</tr>
                <tr><th>{t('row.trend')}</th>{items.map((p) => <td key={p.id}>{p.growth}</td>)}</tr>
                <tr><th>{t('row.risk')}</th>{items.map((p) => <td key={p.id}><Meter label="" value={p.automationRisk} risk /></td>)}</tr>
                <tr><th>{t('row.demand')}</th>{items.map((p) => <td key={p.id}><Dots value={p.demand} label={t('row.demand')} /></td>)}</tr>
                <tr><th>{t('row.income')}</th>{items.map((p) => <td key={p.id}><Dots value={p.salary} label={t('row.income')} /></td>)}</tr>
                <tr><th>{t('row.education')}</th>{items.map((p) => <td key={p.id}>{p.education}</td>)}</tr>
                <tr><th>{t('row.skills')}</th>{items.map((p) => <td key={p.id}>{p.skills.join(' · ')}</td>)}</tr>
                <tr><th>{t('row.outlook')}</th>{items.map((p) => <td key={p.id}>{p.sections.outlook}</td>)}</tr>
              </tbody>
            </table>
          </div>

          <div className="section-card" style={{ maxWidth: 520, margin: '0 auto', width: '100%' }}>
            <h3>{t('compare.radar')}</h3>
            <Radar axes={dict.axes} series={items.map((p, i) => ({ name: p.title, color: COLORS[i], values: p.riasec.map((v) => v * 20) }))} />
            <div className="legend">{items.map((p, i) => <span key={p.id}><i style={{ background: COLORS[i] }} />{p.title}</span>)}</div>
          </div>
        </div>
      )}
    </div>
  );
}
