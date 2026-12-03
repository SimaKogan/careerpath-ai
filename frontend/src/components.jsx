import { ProfIcon } from './profIcons.jsx';
import { navigate, useSaved } from './hooks.js';
import { useI18n } from './i18n.jsx';

// ---------- icons ----------
const paths = {
  warn: 'M12 3.5 2.8 19.5h18.4zM12 10v4.5M12 17.2h.01',
  heart: 'M12 21s-7-4.6-9.3-9.1C1 8.6 2.9 5 6.3 5c2 0 3.2 1.1 3.7 2 .5-.9 1.7-2 3.7-2 3.4 0 5.3 3.6 3.6 6.9C19 16.4 12 21 12 21z',
  moon: 'M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z',
  sun: 'M12 4V2m0 20v-2m8-8h2M2 12h2m13.7-5.7 1.4-1.4M4.9 19.1l1.4-1.4m0-11.4L4.9 4.9m14.2 14.2-1.4-1.4M12 17a5 5 0 1 0 0-10 5 5 0 0 0 0 10z',
  send: 'M3 11.5 21 3l-8.5 18-2.2-7.3L3 11.5z',
  arrow: 'M5 12h14m-6-6 6 6-6 6',
  back: 'M19 12H5m6-6-6 6 6 6',
  spark: 'M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8L12 3z',
};

export function Icon({ name }) {
  const filled = name === 'heart-on';
  const d = paths[filled ? 'heart' : name];
  return (
    <svg viewBox="0 0 24 24" fill={filled || name === 'spark' || name === 'send' ? 'currentColor' : 'none'} stroke="currentColor"
      strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={d} />
    </svg>
  );
}

// ---------- small display pieces ----------
export const catClass = (c) => `cat-${c}`;

export function Meter({ label, value, max = 100, suffix = '%', risk = false, bare = false }) {
  const pct = Math.max(0, Math.min(100, (value / max) * 100));
  // for risk meters, colour runs from green (safe) to red (high automation risk)
  const fill = risk ? `hsl(${Math.round(130 - pct * 1.1)} 60% 42%)` : undefined;
  return (
    <div>
      {!bare && <div className="meter-row"><span>{label}</span><b>{value}{suffix}</b></div>}
      <div className="bar" role="meter" aria-valuenow={value} aria-valuemin={0} aria-valuemax={max} aria-label={label}>
        <span style={{ width: pct + '%', '--fill': fill }} />
      </div>
    </div>
  );
}

export function Dots({ value, max = 5, label }) {
  const { t } = useI18n();
  return (
    <span className="dots" role="img" aria-label={t('dots.of', { label, value, max })}>
      {Array.from({ length: max }, (_, i) => <i key={i} className={i < value ? 'on' : ''} />)}
    </span>
  );
}

export function Spinner() {
  const { t } = useI18n();
  return <div className="center"><span className="spinner" role="status" aria-label={t('a11y.loading')} /></div>;
}
export const ErrorBox = ({ message }) => <div className="error" role="alert"><Icon name="warn" /> {message}</div>;

export function SaveButton({ id }) {
  const { t } = useI18n();
  const { ids, toggle } = useSaved();
  const on = ids.has(id);
  return (
    <button className={`save-btn ${on ? 'on' : ''}`} aria-pressed={on}
      aria-label={on ? t('save.remove') : t('save.add')}
      onClick={(e) => { e.preventDefault(); e.stopPropagation(); toggle(id); }}>
      <Icon name={on ? 'heart-on' : 'heart'} />
    </button>
  );
}

export function ProfessionCard({ p }) {
  const { t } = useI18n();
  return (
    <a className={`card fade-in ${catClass(p.category)}`} href={`#/profession/${p.id}`}>
      <SaveButton id={p.id} />
      <div className="top">
        <ProfIcon id={p.icon} />
        <div>
          <span className="badge">{p.categoryLabel}</span>
          <h3>{p.title}</h3>
        </div>
      </div>
      <p className="sum">{p.summary}</p>
      <div className="metrics">
        <div className="m" style={{ gridColumn: '1 / -1' }}>
          <Meter label={t('card.risk')} value={p.automationRisk} risk />
        </div>
        <div className="m"><label>{t('card.demand')}</label><Dots value={p.demand} label={t('card.demand')} /></div>
        <div className="m"><label>{t('card.income')}</label><Dots value={p.salary} label={t('card.income')} /></div>
      </div>
    </a>
  );
}

// ---------- radar chart (SVG, no libraries) ----------
export function Radar({ axes, series, size = 320 }) {
  const { t } = useI18n();
  const cx = size / 2, cy = size / 2, r = size / 2 - 44;
  const n = axes.length;
  const pt = (i, v) => {
    const a = -Math.PI / 2 + (i * 2 * Math.PI) / n;
    return [cx + Math.cos(a) * r * (v / 100), cy + Math.sin(a) * r * (v / 100)];
  };
  const poly = (vals) => vals.map((v, i) => pt(i, v).join(',')).join(' ');
  return (
    <svg className="radar" viewBox={`-120 0 ${size + 240} ${size}`} width="100%" role="img"
      aria-label={t('radar.aria') + ': ' + axes.map((a, i) => `${a}: ${series[0].values[i]}`).join(', ')}>
      {[25, 50, 75, 100].map((lv) => (
        <polygon key={lv} className="ring-line" points={axes.map((_, i) => pt(i, lv).join(',')).join(' ')} />
      ))}
      {axes.map((a, i) => {
        const [x, y] = pt(i, 100);
        const [lx, ly] = pt(i, 122);
        return (
          <g key={a}>
            <line className="axis" x1={cx} y1={cy} x2={x} y2={y} />
            <text x={lx} y={ly} textAnchor={lx < cx - 4 ? 'end' : lx > cx + 4 ? 'start' : 'middle'} dominantBaseline="middle">{a}</text>
          </g>
        );
      })}
      {series.map((s) => (
        <g key={s.name}>
          <polygon points={poly(s.values)} fill={s.color} fillOpacity="0.16" stroke={s.color} strokeWidth="2" strokeLinejoin="round" />
          {s.values.map((v, i) => { const [x, y] = pt(i, v); return <circle key={i} cx={x} cy={y} r="3.5" fill={s.color} />; })}
        </g>
      ))}
    </svg>
  );
}

export const go = (to) => (e) => { e.preventDefault(); navigate(to); };

export const cap = (s) => (s ? s[0].toUpperCase() + s.slice(1) : s);

/** Labelled save/unsave button for the profession page. */
export function SaveToggle({ id }) {
  const { t } = useI18n();
  const { ids, toggle } = useSaved();
  const on = ids.has(id);
  return (
    <button className="btn" aria-pressed={on} onClick={() => toggle(id)}>
      <Icon name={on ? 'heart-on' : 'heart'} /> {on ? t('save.on') : t('save.off')}
    </button>
  );
}
