// Thin fetch wrapper around the Java backend. Every request carries an anonymous client id
// (generated once and kept in localStorage) so saved professions and quiz history persist.

function clientId() {
  try {
    let id = localStorage.getItem('cp_client_id');
    if (!id) {
      id = (crypto.randomUUID ? crypto.randomUUID() : String(Math.random()).slice(2) + Date.now()).replace(/-/g, '');
      localStorage.setItem('cp_client_id', id);
    }
    return id;
  } catch {
    return 'anon' + Date.now().toString(36);
  }
}

let currentLang = 'en';
let strings = { network: 'Cannot reach the server', server: 'Server error ({status})' };

/** Called by the i18n provider so API errors and content come back in the user's language. */
export function setApiLang(lang, s) { currentLang = lang; strings = s; }

async function request(method, path, body) {
  let res;
  try {
    res = await fetch('/api' + path, {
      method,
      headers: { 'Content-Type': 'application/json', 'X-Client-Id': clientId(), 'X-Lang': currentLang },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new Error(strings.network);
  }
  const data = await res.json().catch(() => ({}));
  // only the rate-limit message is localized by the server; other errors get a generic localized text
  if (!res.ok) throw new Error(res.status === 429 && data.error ? data.error : strings.server.replace('{status}', res.status));
  return data;
}

export const api = {
  health: () => request('GET', '/health'),
  stats: () => request('GET', '/stats'),
  professions: ({ category = 'all', q = '', sort = '' } = {}) => {
    const p = new URLSearchParams();
    if (category && category !== 'all') p.set('category', category);
    if (q) p.set('q', q);
    if (sort) p.set('sort', sort);
    return request('GET', '/professions' + (p.size ? `?${p}` : ''));
  },
  profession: (id) => request('GET', `/professions/${encodeURIComponent(id)}`),
  advisor: (question, history) => request('POST', '/advisor', { question, history }),
  quizQuestions: () => request('GET', '/quiz/questions'),
  quizScore: (answers, excludeDeclining = true) =>
    request('POST', '/quiz/score', { answers, excludeDeclining, save: true }),
  quizHistory: () => request('GET', '/quiz/history'),
  compare: (ids) => request('POST', '/compare', { ids }),
  roadmap: (professionId, skills, hoursPerWeek) =>
    request('POST', '/roadmap', { professionId, skills, hoursPerWeek }),
  saved: () => request('GET', '/saved'),
  save: (id) => request('PUT', `/saved/${encodeURIComponent(id)}`, {}),
  unsave: (id) => request('DELETE', `/saved/${encodeURIComponent(id)}`),
};
