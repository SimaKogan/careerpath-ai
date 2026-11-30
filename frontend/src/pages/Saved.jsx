import { ErrorBox, ProfessionCard, Spinner } from '../components.jsx';
import { useAsync, useSaved, useTitle } from '../hooks.js';
import { useI18n } from '../i18n.jsx';
import { api } from '../api.js';

export default function Saved() {
  const { t } = useI18n();
  useTitle(t('saved.title'));
  const { ids } = useSaved();
  // refetch whenever the set of saved ids changes so removals disappear immediately
  const { loading, data, error } = useAsync(() => api.saved(), [[...ids].sort().join(',')]);
  const items = data?.items ?? [];

  return (
    <div className="container page fade-in">
      <header className="page-head">
        <span className="eyebrow">{t('saved.eyebrow')}</span>
        <h1>{t('saved.h1')}</h1>
        <p>{t('saved.sub')}</p>
      </header>
      {error && <ErrorBox message={error} />}
      {loading && !data && <Spinner />}
      {data && (items.length === 0
        ? <p className="empty">{t('saved.empty')} <a href="#/catalog">{t('saved.open')}</a></p>
        : (
          <>
            <div className="grid">{items.map((p) => <ProfessionCard key={p.id} p={p} />)}</div>
            {items.length >= 2 && items.length <= 3 && (
              <p style={{ marginTop: 24 }}><a className="btn" href={`#/compare?ids=${items.map((p) => p.id).join(',')}`}>{t('saved.compare')}</a></p>
            )}
          </>
        ))}
    </div>
  );
}
