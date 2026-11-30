import { useEffect, useState } from 'react';
import { ErrorBox, Radar, Spinner, catClass } from '../components.jsx';
import { useAsync, useTitle } from '../hooks.js';
import { useI18n } from '../i18n.jsx';
import { api } from '../api.js';

function Results({ result, answers, onRestart, onToggleOld, includeOld }) {
  const { t } = useI18n();
  const axes = result.profile.map((p) => p.label);
  return (
    <div className="fade-in">
      <div className="result-grid">
        <div className="section-card" style={{ position: 'sticky', top: 80 }}>
          <h3>{t('quiz.yourProfile')}</h3>
          <Radar axes={axes} series={[{ name: t('quiz.you'), values: result.profile.map((p) => p.score), color: 'var(--accent)' }]} />
          <ul style={{ listStyle: 'none', padding: 0, margin: '8px 0 0', fontSize: '0.88rem', color: 'var(--muted)' }}>
            {[...result.profile].sort((a, b) => b.score - a.score).slice(0, 3).map((p) => (
              <li key={p.code}><b style={{ color: 'var(--ink)' }}>{p.label}</b> — {p.score}%</li>
            ))}
          </ul>
        </div>
        <div>
          <h2 style={{ fontSize: '1.6rem', marginBottom: 6 }}>{t('quiz.youMay')}</h2>
          <p className="note" style={{ marginTop: 0, marginBottom: 16 }}>{t('quiz.matchNote')}</p>
          {result.matches.map((m) => (
            <a key={m.id} href={`#/profession/${m.id}`} className={`match ${catClass(m.category)}`}>
              <span className="emoji" aria-hidden="true">{m.icon}</span>
              <span><b>{m.title}</b><small>{m.categoryLabel} · {m.why}</small></span>
              <span className="pct">{m.score}%</span>
            </a>
          ))}
          <label className="toggle" style={{ margin: '14px 0' }}>
            <input type="checkbox" checked={includeOld} onChange={(e) => onToggleOld(e.target.checked)} /> {t('quiz.includeOld')}
          </label>
          <div><button className="btn" onClick={onRestart}>{t('quiz.restart')}</button></div>
        </div>
      </div>
    </div>
  );
}

export default function Quiz() {
  const { t } = useI18n();
  useTitle(t('quiz.title'));
  const qs = useAsync(() => api.quizQuestions(), []);
  const history = useAsync(() => api.quizHistory().catch(() => ({ items: [] })), []);
  const [step, setStep] = useState(0);
  const [answers, setAnswers] = useState({});
  const [result, setResult] = useState(null);
  const [includeOld, setIncludeOld] = useState(false);
  const [error, setError] = useState(null);

  const questions = qs.data?.questions ?? [];
  const q = questions[step];

  async function finish(a, withOld = includeOld) {
    setError(null);
    try {
      setResult(await api.quizScore(a, !withOld));
    } catch (e) { setError(e.message); }
  }

  function answer(v) {
    if (!q) return;
    const next = { ...answers, [q.id]: v };
    setAnswers(next);
    if (step + 1 >= questions.length) finish(next);
    else setStep(step + 1);
  }

  useEffect(() => {
    const onKey = (e) => { if (!result && e.key >= '1' && e.key <= '5') answer(+e.key); };
    addEventListener('keydown', onKey);
    return () => removeEventListener('keydown', onKey);
  });

  const restart = () => { setAnswers({}); setStep(0); setResult(null); };

  return (
    <div className="container page">
      <header className="page-head">
        <span className="eyebrow">{t('quiz.eyebrow')}</span>
        <h1>{t('quiz.h1')}</h1>
        <p>{t('quiz.sub')}</p>
      </header>

      {qs.error && <ErrorBox message={qs.error} />}
      {error && <ErrorBox message={error} />}
      {qs.loading && <Spinner />}

      {!result && q && (
        <div className="quiz-card fade-in" key={q.id}>
          <div className="meter-row"><span>{t('quiz.q', { n: step + 1, total: questions.length })}</span><b>{Math.round((step / questions.length) * 100)}%</b></div>
          <div className="bar"><span style={{ width: `${(step / questions.length) * 100}%`, '--fill': 'var(--accent)' }} /></div>
          <p className="q">{q.text}</p>
          <div className="likert" role="group" aria-label={t('quiz.scale')}>
            {[1, 2, 3, 4, 5].map((n, i) => (
              <button key={i} className={answers[q.id] === i + 1 ? 'on' : ''} onClick={() => answer(i + 1)}>
                {n}<small>{t(`quiz.l${n}`)}</small>
              </button>
            ))}
          </div>
          <div className="quiz-foot">
            <button className="btn small" disabled={step === 0} onClick={() => setStep(step - 1)}>{t('quiz.back')}</button>
            <span>{t('quiz.noRight')}</span>
          </div>
        </div>
      )}

      {result && <Results result={result} answers={answers} onRestart={restart} includeOld={includeOld}
        onToggleOld={(v) => { setIncludeOld(v); finish(answers, v); }} />}

      {!result && history.data?.items?.length > 0 && (
        <p className="note">{t('quiz.prev', { n: history.data.items.length, title: history.data.items[0].matches?.[0]?.title ?? '' })}</p>
      )}
    </div>
  );
}
