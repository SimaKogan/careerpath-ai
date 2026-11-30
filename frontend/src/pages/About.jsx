import { Icon } from '../components.jsx';
import { useTitle } from '../hooks.js';
import { useI18n } from '../i18n.jsx';
import { REPO_URL } from '../App.jsx';

/** User-facing "About": why the project exists and how it helps. Technical details live in the GitHub README. */
export default function About() {
  const { t, dict } = useI18n();
  useTitle(t('about.title'));

  return (
    <div className="container page fade-in about">
      <header className="page-head">
        <span className="eyebrow">{t('about.eyebrow')}</span>
        <h1>{t('about.h1')}</h1>
        <p className="lead">{t('about.lead')}</p>
      </header>

      <section className="about-block">
        <h2>{t('about.why.h')}</h2>
        <p>{t('about.why.p1')}</p>
        <p>{t('about.why.p2')}</p>
      </section>

      <section className="about-block">
        <h2>{t('about.for.h')}</h2>
        <div className="about-cols">
          {dict['about.for'].map((x) => (
            <div key={x.t} className="section-card"><h3>{x.t}</h3><p>{x.p}</p></div>
          ))}
        </div>
      </section>

      <section className="about-block">
        <h2>{t('about.help.h')}</h2>
        <div className="about-help">
          {dict['about.help'].map((x, i) => (
            <a key={x.t} href={x.to} className="help-card">
              <b className="num">0{i + 1}</b>
              <h3>{x.t}</h3>
              <p>{x.p}</p>
              <span className="more">{x.cta} <Icon name="arrow" /></span>
            </a>
          ))}
        </div>
      </section>

      <section className="about-block">
        <h2>{t('about.how.h')}</h2>
        <ol className="about-steps">
          {dict['about.how'].map((s) => <li key={s}>{s}</li>)}
        </ol>
      </section>

      <section className="about-block">
        <h2>{t('about.limits.h')}</h2>
        <ul className="about-list">
          {dict['about.limits'].map((s) => <li key={s}>{s}</li>)}
        </ul>
      </section>

      <section className="about-block">
        <h2>{t('about.privacy.h')}</h2>
        <p>{t('about.privacy.p')}</p>
        <p>{t('about.langs.p')}</p>
      </section>

      <section className="about-cta">
        <a className="btn accent" href="#/quiz"><Icon name="spark" /> {t('about.start')}</a>
        <a className="btn" href="#/catalog">{t('home.cta.catalog')}</a>
      </section>

      <p className="note dev-note">
        <b>{t('about.dev.h')}.</b> {t('about.dev.p')}{' '}
        <a href={REPO_URL} target="_blank" rel="noopener noreferrer">{t('about.dev.cta')} ↗</a>
      </p>
    </div>
  );
}
