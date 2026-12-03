// Profession icons: one consistent line-icon set (24x24, 1.7 stroke, round joins) that inherits the
// category colour. A soft tinted shape (class-free, attribute-based) gives each icon a second tone.
const T = ' fill="currentColor" fill-opacity=".18" stroke="none"';

const ICONS = {
  // ----- declining -----
  cashier: `<rect x="7" y="5" width="10" height="7"${T}/><rect x="4" y="12" width="16" height="8" rx="2"/><path d="M7 12V5h10v7M9.5 8.5h5M8 16h2M13 16h3"/>`,
  'data-entry': `<rect x="2.5" y="6.5" width="19" height="11" rx="2.5"/><path d="M6.5 10.5h.01M10 10.5h.01M14 10.5h.01M17.5 10.5h.01M7.5 14h9"/>`,
  'call-center': `<path d="M4 14v-2a8 8 0 0 1 16 0v2"/><rect x="3" y="13.5" width="4" height="6" rx="1.6"${T}/><rect x="17" y="13.5" width="4" height="6" rx="1.6"${T}/><rect x="3" y="13.5" width="4" height="6" rx="1.6"/><rect x="17" y="13.5" width="4" height="6" rx="1.6"/><path d="M19 19.5c0 1.6-1.6 2.5-4 2.5h-2"/>`,
  'travel-agent': `<rect x="4" y="8" width="16" height="12" rx="2.5"${T}/><rect x="4" y="8" width="16" height="12" rx="2.5"/><path d="M9 8V6.5A1.5 1.5 0 0 1 10.5 5h3A1.5 1.5 0 0 1 15 6.5V8M4 13.5h16M10 13.5v2h4v-2"/>`,
  typesetter: `<rect x="5" y="3" width="14" height="18" rx="2.5"${T}/><rect x="5" y="3" width="14" height="18" rx="2.5"/><path d="M8.8 17l3.2-9 3.2 9M9.9 14h4.2"/>`,
  'manual-tester': `<rect x="8" y="8" width="8" height="12" rx="4"${T}/><rect x="8" y="8" width="8" height="12" rx="4"/><path d="M9.5 8a2.5 2.5 0 0 1 5 0M12 11v9M8 12.5H4.5M8 17H4.5M16 12.5h3.5M16 17h3.5M9.5 5.5 8 4M14.5 5.5 16 4"/>`,
  'sysadmin-onprem': `<rect x="3" y="4" width="18" height="6.5" rx="1.8"${T}/><rect x="3" y="4" width="18" height="6.5" rx="1.8"/><rect x="3" y="13.5" width="18" height="6.5" rx="1.8"/><path d="M7 7.2h.01M7 16.7h.01M11 7.2h6M11 16.7h6"/>`,
  'dba-classic': `<ellipse cx="12" cy="6" rx="8" ry="3"${T}/><ellipse cx="12" cy="6" rx="8" ry="3"/><path d="M4 6v12c0 1.7 3.6 3 8 3s8-1.3 8-3V6M4 12c0 1.7 3.6 3 8 3s8-1.3 8-3"/>`,

  // ----- stable -----
  doctor: `<path d="M6 3v6a4 4 0 0 0 8 0V3M5 3h2M13 3h2M10 13v2.5a4.5 4.5 0 0 0 9 0V14"/><circle cx="19" cy="12" r="2"${T}/><circle cx="19" cy="12" r="2"/>`,
  nurse: `<circle cx="12" cy="12" r="9"${T}/><circle cx="12" cy="12" r="9"/><path d="M12 7.5v9M7.5 12h9"/>`,
  teacher: `<path d="M2.5 9.5 12 5l9.5 4.5L12 14z"${T}/><path d="M2.5 9.5 12 5l9.5 4.5L12 14z"/><path d="M6.5 11.8V16c0 1.4 2.5 3 5.5 3s5.5-1.6 5.5-3v-4.2M21.5 9.5V15"/>`,
  electrician: `<path d="M13 2.5 5 13.5h6l-1 8 8-11h-6z"${T}/><path d="M13 2.5 5 13.5h6l-1 8 8-11h-6z"/>`,
  'civil-engineer': `<path d="M3 19h18M5 19V8.5M19 19V8.5M5 8.5q7 8 14 0M9 12.3V19M12 13V19M15 12.3V19"/>`,
  pharmacist: `<g transform="rotate(-45 12 12)"><rect x="3" y="8" width="9" height="8" rx="4"${T}/><rect x="3" y="8" width="18" height="8" rx="4"/><path d="M12 8v8"/></g>`,
  psychologist: `<path d="M4 5.5h16v11H11.5l-4.5 4v-4H4z"${T}/><path d="M4 5.5h16v11H11.5l-4.5 4v-4H4z"/><path d="M12 14l-2.6-2.5a1.6 1.6 0 0 1 2.3-2.3l.3.3.3-.3a1.6 1.6 0 0 1 2.3 2.3z"/>`,
  'backend-dev': `<rect x="3" y="4" width="18" height="16" rx="2.5"${T}/><rect x="3" y="4" width="18" height="16" rx="2.5"/><path d="m7.5 10 3 2-3 2M12.5 15h4.5"/>`,
  'mobile-dev': `<rect x="7" y="2.5" width="10" height="19" rx="2.8"${T}/><rect x="7" y="2.5" width="10" height="19" rx="2.8"/><path d="M10.8 18.2h2.4"/>`,
  'qa-automation': `<path d="m4 7 1.8 1.8L9 5.5M4 15.5l1.8 1.8L9 14M12.5 7.5H20M12.5 16H20"/>`,
  'quant-analyst': `<path d="M17.5 5H7l5.5 7L7 19h10.5"/><path d="M17.5 5v2M17.5 19v-2"/>`,
  actuary: `<circle cx="12" cy="12" r="9"/><path d="M12 3v9h9" /><path d="M12 12V3a9 9 0 0 1 9 9z"${T}/>`,
  cryptographer: `<circle cx="8" cy="15.5" r="4"${T}/><circle cx="8" cy="15.5" r="4"/><path d="m11 12.5 9.5-9.5M16 7.5l2.5 2.5M13.5 10l2 2"/>`,
  'embedded-engineer': `<rect x="4" y="4" width="16" height="16" rx="2.5"${T}/><rect x="4" y="4" width="16" height="16" rx="2.5"/><circle cx="8.5" cy="8.5" r="1.2"/><circle cx="15.5" cy="15.5" r="1.2"/><path d="M9.7 8.5H13v7h1.3M8.5 12.5v3"/>`,
  'operations-research': `<circle cx="6" cy="6.5" r="2.2"${T}/><circle cx="18" cy="8" r="2.2"/><circle cx="8" cy="18" r="2.2"/><circle cx="18" cy="18" r="2.2"${T}/><circle cx="6" cy="6.5" r="2.2"/><circle cx="18" cy="18" r="2.2"/><path d="M8.2 6.8l7.6.9M6.6 8.7l1 7.2M10.2 18h5.6M18 10.2v5.6"/>`,
  'math-cs-teacher': `<rect x="3" y="4" width="18" height="12.5" rx="2.2"${T}/><rect x="3" y="4" width="18" height="12.5" rx="2.2"/><path d="M8 9h8M10.2 9v5M13.8 9c0 3 .3 4.5 1.6 4.5M8 20.5h8M12 16.5v4"/>`,

  // ----- emerging -----
  'ai-engineer': `<rect x="6" y="6" width="12" height="12" rx="2.4"${T}/><rect x="6" y="6" width="12" height="12" rx="2.4"/><path d="M9 3v3M15 3v3M9 18v3M15 18v3M3 9h3M3 15h3M18 9h3M18 15h3"/><path d="m12 9.4.9 1.9 1.9.9-1.9.9-.9 1.9-.9-1.9-1.9-.9 1.9-.9z" fill="currentColor"/>`,
  'fullstack-dev': `<path d="m8 7-5 5 5 5M16 7l5 5-5 5M14 4.5l-4 15"/>`,
  'data-analyst': `<path d="M4 4v16h16"/><rect x="7" y="12" width="3" height="5" rx=".8"${T}/><rect x="11.5" y="8" width="3" height="9" rx=".8"${T}/><rect x="16" y="5" width="3" height="12" rx=".8"${T}/><rect x="7" y="12" width="3" height="5" rx=".8"/><rect x="11.5" y="8" width="3" height="9" rx=".8"/><rect x="16" y="5" width="3" height="12" rx=".8"/>`,
  'cloud-devops': `<path d="M17.5 19H7a4 4 0 0 1-.6-7.96A6 6 0 0 1 17.8 10a4.5 4.5 0 0 1-.3 9z"${T}/><path d="M17.5 19H7a4 4 0 0 1-.6-7.96A6 6 0 0 1 17.8 10a4.5 4.5 0 0 1-.3 9z"/>`,
  cybersecurity: `<path d="M12 3 20 6v6c0 5-3.4 8-8 9-4.6-1-8-4-8-9V6z"${T}/><path d="M12 3 20 6v6c0 5-3.4 8-8 9-4.6-1-8-4-8-9V6z"/><path d="m8.5 12 2.5 2.5 4.5-5"/>`,
  'ux-designer': `<path d="M4 20l1-4.5L16.5 4a2 2 0 0 1 2.8 0l.7.7a2 2 0 0 1 0 2.8L8.5 19z"${T}/><path d="M4 20l1-4.5L16.5 4a2 2 0 0 1 2.8 0l.7.7a2 2 0 0 1 0 2.8L8.5 19z"/><path d="M14 6.5l3.5 3.5"/>`,
  'green-energy': `<circle cx="12" cy="12" r="4"${T}/><circle cx="12" cy="12" r="4"/><path d="M12 2.5v2.2M12 19.3v2.2M2.5 12h2.2M19.3 12h2.2M5.3 5.3l1.6 1.6M17.1 17.1l1.6 1.6M5.3 18.7l1.6-1.6M17.1 6.9l1.6-1.6"/>`,
  'drone-operator': `<circle cx="12" cy="12" r="2.6"${T}/><circle cx="12" cy="12" r="2.6"/><path d="M10.2 10.2 6.8 6.8M13.8 10.2l3.4-3.4M10.2 13.8l-3.4 3.4M13.8 13.8l3.4 3.4"/><circle cx="5.2" cy="5.2" r="2.2"/><circle cx="18.8" cy="5.2" r="2.2"/><circle cx="5.2" cy="18.8" r="2.2"/><circle cx="18.8" cy="18.8" r="2.2"/>`,
  'robotics-tech': `<path d="M5 21h7M8.5 21v-7l6-6"/><circle cx="8.5" cy="14" r="1.8"${T}/><circle cx="14.5" cy="8" r="1.8"${T}/><circle cx="8.5" cy="14" r="1.8"/><circle cx="14.5" cy="8" r="1.8"/><path d="M16 7l3.5-2.5M16 9l3 2.5"/>`,
  'ai-product-manager': `<circle cx="12" cy="12" r="9"/><path d="m15.8 8.2-2 5.6-5.6 2 2-5.6z"${T}/><path d="m15.8 8.2-2 5.6-5.6 2 2-5.6z"/>`,
  'data-scientist': `<path d="M4 4v16h16"/><circle cx="8.5" cy="14.5" r="1.1" fill="currentColor"/><circle cx="11.5" cy="11" r="1.1" fill="currentColor"/><circle cx="14.5" cy="13.5" r="1.1" fill="currentColor"/><circle cx="17.5" cy="8.5" r="1.1" fill="currentColor"/><path d="M6.5 16.5 19 7"/>`,
  'ml-engineer': `<path d="M5.5 7 12 5M5.5 7 12 12M5.5 7 12 19M5.5 17 12 5M5.5 17 12 12M5.5 17 12 19M12 5l6.5 7M12 12h6.5M12 19l6.5-7" opacity=".55"/><circle cx="5.5" cy="7" r="2"${T}/><circle cx="5.5" cy="17" r="2"${T}/><circle cx="18.5" cy="12" r="2"${T}/><circle cx="5.5" cy="7" r="2"/><circle cx="5.5" cy="17" r="2"/><circle cx="12" cy="5" r="2"/><circle cx="12" cy="12" r="2"/><circle cx="12" cy="19" r="2"/><circle cx="18.5" cy="12" r="2"/>`,
  'data-engineer': `<rect x="8" y="7.5" width="8" height="9" rx="2"${T}/><rect x="8" y="7.5" width="8" height="9" rx="2"/><path d="M2.5 12H8M16 12h5.5M18.5 9l3 3-3 3M12 10.5v3"/>`,
  'mlops-engineer': `<circle cx="12" cy="12" r="2.4"${T}/><circle cx="12" cy="12" r="2.4"/><path d="M20 11a8 8 0 0 0-14-4M4 4v4h4M4 13a8 8 0 0 0 14 4M20 20v-4h-4"/>`,
  'ai-researcher': `<path d="M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z"${T}/><path d="M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z"/>`,
  'computer-vision': `<path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z"${T}/><path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z"/><circle cx="12" cy="12" r="3"/>`,
  bioinformatician: `<path d="M8 3c0 4 8 5 8 9s-8 5-8 9M16 3c0 4-8 5-8 9s8 5 8 9M8.6 7.5h6.8M8.2 12h7.6M8.6 16.5h6.8"/>`,
  'quantum-software': `<ellipse cx="12" cy="12" rx="9" ry="3.6"/><ellipse cx="12" cy="12" rx="9" ry="3.6" transform="rotate(60 12 12)"/><ellipse cx="12" cy="12" rx="9" ry="3.6" transform="rotate(120 12 12)"/><circle cx="12" cy="12" r="1.7" fill="currentColor"/>`,

  _default: `<rect x="3.5" y="7.5" width="17" height="12" rx="2.5"${T}/><rect x="3.5" y="7.5" width="17" height="12" rx="2.5"/><path d="M9 7.5V6a1.5 1.5 0 0 1 1.5-1.5h3A1.5 1.5 0 0 1 15 6v1.5M3.5 13h17"/>`,
};

/** size: 'sm' | 'md' | 'lg' | 'inline' */
export function ProfIcon({ id, size = 'md' }) {
  return (
    <span className={`picon ${size}`} aria-hidden="true">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round"
        dangerouslySetInnerHTML={{ __html: ICONS[id] || ICONS._default }} />
    </span>
  );
}

export const ICON_IDS = Object.keys(ICONS).filter((k) => k !== '_default');
