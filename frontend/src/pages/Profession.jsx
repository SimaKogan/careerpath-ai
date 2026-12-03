import { useEffect, useState } from 'react';
import { Dots, ErrorBox, Icon, Meter, ProfessionCard, SaveToggle, Spinner, catClass } from '../components.jsx';
import { useAsync, useDebounced, useTitle } from '../hooks.js';
import { useI18n } from '../i18n.jsx';
import { api } from '../api.js';
import { ProfIcon } from '../profIcons.jsx';

const SECTIONS = ['overview', 'day', 'outlook', 'entry', 'risks'];

function Roadmap({ p }) {
  const { t, tr } = useI18n();
  const [known, setKnown] = useState([]);
  const [hours, setHours] = useState(10);
  const dHours = useDebounced(hours, 200);
  const key = known.join('|');
  const { data, error } = useAsync(() => api.roadmap(p.id, known, dHours), [p.id, key, dHours]);

  useEffect(() => { setKnown([]); }, [p.id]);
  const toggle = (s) => setKnown((k) => (k.includes(s) ? k.filter((x) => x !== s) : [...k, s]));

  return (
    <div className="roadmap">
      <h3 style={{ fontSize: '1.25rem' }}>{t('roadmap.title')}</h3>
      <p className="note" style={{ marginTop: 6 }}>{t('roadmap.hint')}</p>

      <div className="skill-chips" style={{ marginTop: 14 }}>
        {p.skills.map((s) => (
          <button key={s} className={`skill ${known.includes(s) ? 'on' : ''}`} aria-pressed={known.includes(s)} onClick={() => toggle(s)}>{s}</button>
        ))}
      </div>

      <div style={{ marginTop: 18 }}>
        <label className="meter-row" htmlFor="hours"><span>{t('roadmap.hours')}</span><b>{hours}</b></label>
        <input id="hours" className="slider" type="range" min="1" max="40" value={hours} onChange={(e) => setHours(+e.target.value)} />
      </div>

      {error && <ErrorBox message={error} />}
      {data && (
        <>
          <div className="head">
            <div className="ring" style={{ '--p': data.readiness }}><span>{data.readiness}%</span></div>
            <div>
              <b>{t('roadmap.readiness')}</b>
              <div style={{ color: 'var(--muted)', fontSize: '0.92rem' }}>
                {data.remainingWeeks === 0
                  ? t('roadmap.done')
                  : tr('roadmap.remaining', { weeks: <b style={{ color: 'var(--ink)' }}>{t('weeks', { n: data.remainingWeeks })}</b>, hours: data.hoursPerWeek })}
              </div>
            </div>
          </div>
          <ol className="timeline">
            {data.steps.map((s) => (
              <li key={s.title} className={s.status}>
                <b>{s.title}</b>
                <small>{s.detail} · {t('roadmap.stepMeta', { weeks: t('weeks', { n: s.weeks }) })}</small>
              </li>
            ))}
          </ol>
        </>
      )}
    </div>
  );
}

export default function Profession({ id }) {
  const { t } = useI18n();
  const { loading, data, error } = useAsync(() => api.profession(id), [id]);
  const p = data?.profession;
  useTitle(p?.title);

  if (error) return <div className="container page"><ErrorBox message={error} /><p style={{ marginTop: 16 }}><a href="#/catalog">{t('prof.backTo')}</a></p></div>;
  if (loading || !p) return <Spinner />;

  return (
    <div className={`container page fade-in ${catClass(p.category)}`}>
      <a className="back" href="#/catalog"><Icon name="back" /> {t('prof.back')}</a>
      <div className="p-head">
        <div>
          <span className="badge">{data.categoryLabel}</span>
          <div className="p-title"><ProfIcon id={p.icon} size="lg" /><h1>{p.title}</h1></div>
          <p className="sum">{p.summary}</p>
          <div className="p-actions">
            <a className="btn accent" href={`#/advisor?q=${encodeURIComponent(t('prof.askPrompt', { title: p.title }))}`}><Icon name="spark" /> {t('prof.askAi')}</a>
            <a className="btn" href={`#/compare?ids=${p.id}`}>{t('prof.compare')}</a>
            <SaveToggle id={p.id} />
          </div>
        </div>
      </div>

      <div className="stat-row">
        <div className="stat"><label>{t('card.risk')}</label><div className="v">{p.automationRisk}%</div><Meter label={t('card.risk')} value={p.automationRisk} risk bare /></div>
        <div className="stat"><label>{t('card.demand')}</label><div className="v">{p.demand}/5</div><Dots value={p.demand} label={t('card.demand')} /></div>
        <div className="stat"><label>{t('card.income')}</label><div className="v">{p.salary}/5</div><Dots value={p.salary} label={t('card.income')} /></div>
        <div className="stat"><label>{t('prof.trend')}</label><div className="v" style={{ fontSize: '1.2rem' }}>{p.growth}</div><span style={{ color: 'var(--muted)', fontSize: '0.85rem' }}>{p.education}</span></div>
      </div>

      <div className="two-col">
        <div>
          {SECTIONS.map((k) => p.sections[k] && (
            <section key={k} className="section-card">
              <h3>{t(`sec.${k}`)}</h3>
              <p>{p.sections[k]}</p>
            </section>
          ))}
          <Roadmap p={p} />
        </div>
        <aside>
          <h4 className="side-title">{t('prof.skills')}</h4>
          <div className="skill-chips" style={{ marginBottom: 28 }}>
            {p.skills.map((s) => <span key={s} className="skill on" style={{ cursor: 'default' }}>{s}</span>)}
          </div>
          <h4 className="side-title">{t('prof.related')}</h4>
          <div style={{ display: 'grid', gap: 14 }}>
            {data.related.map((r) => <ProfessionCard key={r.id} p={r} />)}
          </div>
        </aside>
      </div>
    </div>
  );
}
