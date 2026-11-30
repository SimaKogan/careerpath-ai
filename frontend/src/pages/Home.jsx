import { Icon, Meter } from '../components.jsx';
import { useAsync, useTitle } from '../hooks.js';
import { useI18n } from '../i18n.jsx';
import { api } from '../api.js';

export default function Home() {
  const { t } = useI18n();
  useTitle('');
  const stats = useAsync(() => api.stats(), []);
  const cats = stats.data?.categories;

  return (
    <div className="container fade-in">
      <section className="hero">
        <span className="eyebrow">{t('home.eyebrow')}</span>
        <h1>{t('home.t1')}<em>{t('home.tEm')}</em>{t('home.t2')}</h1>
        <p className="lead">{t('home.lead')}</p>
        <div className="actions">
          <a className="btn accent" href="#/advisor"><Icon name="spark" /> {t('home.cta.advisor')}</a>
          <a className="btn" href="#/quiz">{t('home.cta.quiz')}</a>
          <a className="btn" href="#/catalog">{t('home.cta.catalog')}</a>
        </div>

        <div className="spectrum">
          {['old', 'stable', 'new'].map((c) => (
            <a key={c} href={`#/catalog?cat=${c}`} className={`spec cat-${c}`}>
              <div className="count">{cats ? cats[c].count : '·'}</div>
              <div className="name">{cats ? cats[c].label : '…'}</div>
              <div className="desc">{t(`cat.${c}.desc`)}</div>
              <div className="bar">
                {cats && <Meter label={t('home.avgRisk')} value={cats[c].avgRisk} risk />}
              </div>
            </a>
          ))}
        </div>
      </section>

      <section className="how" aria-label={t('home.how')}>
        {[1, 2, 3].map((n) => (
          <div className="step" key={n}>
            <b>0{n}</b>
            <h3>{t(`home.s${n}.t`)}</h3>
            <p>{t(`home.s${n}.p`)}</p>
          </div>
        ))}
      </section>
      <p className="note">{t('home.note')} <a href="#/about">{t('home.about')}</a></p>
    </div>
  );
}
