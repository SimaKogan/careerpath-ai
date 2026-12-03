import { useEffect, useRef, useState } from 'react';
import { Icon } from '../components.jsx';
import { useTitle } from '../hooks.js';
import { useI18n } from '../i18n.jsx';
import { api } from '../api.js';

// one stored conversation per language, so switching language never mixes answers
const storageKey = (lang) => `cp_chat_${lang}`;

function loadChat(lang) {
  try { return JSON.parse(sessionStorage.getItem(storageKey(lang))) || []; } catch { return []; }
}

/** Renders model text: bullet lines become a list, [n] markers become clickable citations. */
function Answer({ text, onCite }) {
  const { t } = useI18n();
  const blocks = [];
  let list = null;
  for (const line of text.split('\n')) {
    if (line.startsWith('• ') || line.startsWith('- ') || line.startsWith('* ')) {
      if (!list) { list = []; blocks.push({ list }); }
      list.push(line.slice(2));
    } else if (line.trim()) {
      list = null;
      blocks.push({ p: line });
    }
  }
  const inline = (s) => s.split(/(\[\d+\])/g).map((part, i) => {
    const m = part.match(/^\[(\d+)\]$/);
    return m
      ? <button key={i} className="cite" onClick={() => onCite(+m[1])} aria-label={t('adv.source', { n: m[1] })}>{m[1]}</button>
      : part;
  });
  return (
    <>
      {blocks.map((b, i) => b.list
        ? <ul key={i}>{b.list.map((li, j) => <li key={j}>{inline(li)}</li>)}</ul>
        : <p key={i}>{inline(b.p)}</p>)}
    </>
  );
}

function Sources({ msg, highlight, debug }) {
  const { t } = useI18n();
  const max = Math.max(...msg.sources.map((s) => s.fused), 0.0001);
  return (
    <div className="sources" aria-label={t('adv.sources')}>
      {msg.sources.map((s) => (
        <div key={s.n} id={`src-${msg.id}-${s.n}`} className={`source ${highlight === s.n ? 'hl' : ''}`}>
          <div className="row">
            <span className="num">[{s.n}]</span>
            <a href={`#/profession/${s.professionId}`}>{s.title}</a>
            <span className="sec">· {s.sectionLabel}</span>
            <div className="rel bar" title={t('adv.relevance', { pct: Math.round((s.fused / max) * 100) })}><span style={{ width: `${(s.fused / max) * 100}%`, '--fill': 'var(--accent)' }} /></div>
          </div>
          <p>{s.snippet}</p>
          {debug && <div className="nums">bm25 {s.bm25} · n-gram {s.ngram} · fused {s.fused}</div>}
        </div>
      ))}
    </div>
  );
}

const MODE_LABEL = {
  'vertex-ai': 'Gemini · Vertex AI',
  extractive: 'Extractive (no LLM)',
  'extractive-fallback': 'Fallback (LLM unavailable)',
  guard: 'Out of scope',
};

export default function Advisor({ query }) {
  const { t, dict, lang } = useI18n();
  useTitle(t('adv.title'));
  const [messages, setMessages] = useState(() => loadChat(lang));
  const [input, setInput] = useState('');
  const [busy, setBusy] = useState(false);
  const [hl, setHl] = useState({});
  // technical details (mode, latency, scores) are for developers only: open #/advisor?debug=1
  const debug = query.debug === '1';
  const bottom = useRef(null);
  const autoAsked = useRef(false);

  useEffect(() => {
    try { sessionStorage.setItem(storageKey(lang), JSON.stringify(messages.slice(-30))); } catch { /* ignore */ }
    bottom.current?.scrollIntoView({ behavior: 'smooth', block: 'end' });
  }, [messages, busy, lang]);

  async function ask(question) {
    const q = question.trim();
    if (!q || busy) return;
    const history = messages.filter((m) => m.text).slice(-6).map((m) => ({ role: m.role === 'user' ? 'user' : 'assistant', text: m.text }));
    setMessages((m) => [...m, { id: Date.now(), role: 'user', text: q }]);
    setInput('');
    setBusy(true);
    try {
      const r = await api.advisor(q, history);
      setMessages((m) => [...m, { id: Date.now() + 1, role: 'bot', text: r.answer, sources: r.sources, mode: r.mode, model: r.model, latencyMs: r.latencyMs, warning: r.warning, retrieval: r.retrieval }]);
    } catch (e) {
      setMessages((m) => [...m, { id: Date.now() + 1, role: 'bot', text: '', error: e.message, sources: [] }]);
    } finally {
      setBusy(false);
    }
  }

  // /#/advisor?q=… (used by the "Ask AI" button on profession pages)
  useEffect(() => {
    if (query.q && !autoAsked.current) { autoAsked.current = true; ask(query.q); }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [query.q]);

  const cite = (msgId, n) => {
    setHl((h) => ({ ...h, [msgId]: n }));
    document.getElementById(`src-${msgId}-${n}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  };

  return (
    <div className="container page fade-in" style={{ maxWidth: 860 }}>
      <header className="page-head">
        <span className="eyebrow">{t('adv.eyebrow')}</span>
        <h1>{t('adv.h1')}</h1>
        <p>{t('adv.sub')}</p>
      </header>

      {messages.length === 0 && (
        <div className="suggest" aria-label={t('adv.suggest.aria')}>
          {dict['adv.suggest'].map((s) => <button key={s} className="chip" onClick={() => ask(s)}>{s}</button>)}
        </div>
      )}

      <div className="chat" aria-live="polite">
        {messages.map((m) => m.role === 'user'
          ? <div key={m.id} className="msg user">{m.text}</div>
          : (
            <div key={m.id} className="msg bot">
              <div className="bubble">
                {m.error
                  ? <p><Icon name="warn" /> {m.error}</p>
                  : <Answer text={m.text} onCite={(n) => cite(m.id, n)} />}
                {m.warning && <div className="warn">{m.warning}</div>}
                {!m.error && debug && (
                  <div className="meta">
                    <span>{MODE_LABEL[m.mode] || m.mode}{m.mode === 'vertex-ai' ? ` · ${m.model}` : ''}</span>
                    <span>{m.latencyMs} ms</span>
                    {m.retrieval && <span>coverage {Math.round(m.retrieval.coverage * 100)}%</span>}
                  </div>
                )}
                {debug && m.retrieval && (
                  <div className="inspector">
                    search query: “{m.retrieval.query}”<br />
                    terms: {m.retrieval.terms.join(', ') || '—'}
                  </div>
                )}
              </div>
              {m.sources?.length > 0 && <Sources msg={m} highlight={hl[m.id]} debug={debug} />}
            </div>
          ))}
        {busy && <div className="msg bot"><div className="bubble"><span className="typing" aria-label={t('adv.typing')}><i /><i /><i /></span></div></div>}
        <div ref={bottom} />
      </div>

      <form className="composer" onSubmit={(e) => { e.preventDefault(); ask(input); }}>
        <input value={input} onChange={(e) => setInput(e.target.value)} placeholder={t('adv.ph')}
          maxLength={500} aria-label={t('adv.q.aria')} />
        <button className="btn accent" disabled={busy || !input.trim()}><Icon name="send" /> {t('adv.send')}</button>
      </form>

      {messages.length > 0 && (
        <div style={{ marginTop: 14 }}>
          <button className="btn small" onClick={() => setMessages([])}>{t('adv.clear')}</button>
        </div>
      )}
    </div>
  );
}
