import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const out = path.join(root, 'www');
const publicData = path.join(root, 'public', 'data');

fs.rmSync(out, { recursive: true, force: true });
fs.mkdirSync(out, { recursive: true });

for (const name of ['index.html', 'manifest.webmanifest', 'sw.js', 'icon.svg']) {
  fs.copyFileSync(path.join(root, name), path.join(out, name));
}

if (!fs.existsSync(path.join(publicData, 'manifest.json'))) {
  throw new Error('Hadith dataset is missing: public/data/manifest.json. Run scripts/build_dataset.py before npm run build.');
}

fs.cpSync(publicData, path.join(out, 'data'), { recursive: true });

const manifest = JSON.parse(fs.readFileSync(path.join(out, 'data', 'manifest.json'), 'utf8'));
if (!Number.isInteger(manifest.total_hadiths) || manifest.total_hadiths < 46000) {
  throw new Error(`Incomplete hadith dataset: expected at least 46,000 records, got ${manifest.total_hadiths}`);
}
console.log(`Web app prepared with ${manifest.total_hadiths} bundled hadiths across ${manifest.collections.length} collections.`);
