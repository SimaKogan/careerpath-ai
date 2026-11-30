// Bundles the React app with esbuild into the Java server's static folder.
//   npm run build   → production bundle (minified)
//   npm run dev     → rebuilds on change; run the server with STATIC_DIR=src/main/resources/static
import * as esbuild from 'esbuild';
import { cpSync, mkdirSync } from 'node:fs';

const out = '../src/main/resources/static';
const watch = process.argv.includes('--watch');

mkdirSync(out, { recursive: true });
cpSync('index.html', `${out}/index.html`);
cpSync('src/favicon.svg', `${out}/favicon.svg`);
cpSync('src/theme.js', `${out}/theme.js`);
cpSync('src/social-preview.png', `${out}/social-preview.png`);

const ctx = await esbuild.context({
  entryPoints: { app: 'src/main.jsx' },
  bundle: true,
  minify: !watch,
  sourcemap: watch,
  outdir: out,
  jsx: 'automatic',
  target: ['es2020'],
  define: { 'process.env.NODE_ENV': watch ? '"development"' : '"production"' },
  logLevel: 'info',
});

if (watch) {
  await ctx.watch();
  console.log('Watching for changes…');
} else {
  await ctx.rebuild();
  await ctx.dispose();
}
