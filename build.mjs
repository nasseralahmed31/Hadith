import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const out = path.join(root, 'www');
const data = path.join(root, 'public', 'data');

fs.rmSync(out, { recursive: true, force: true });
fs.mkdirSync(out, { recursive: true });

for (const name of ['index.html', 'manifest.webmanifest', 'sw.js', 'icon.svg', 'features.js']) {
  fs.copyFileSync(path.join(root, name), path.join(out, name));
}

if (!fs.existsSync(path.join(data, 'manifest.json'))) {
  throw new Error('Hadith dataset is missing. Run scripts/build_dataset.py before npm run build.');
}

fs.cpSync(data, path.join(out, 'data'), { recursive: true });

const manifest = JSON.parse(fs.readFileSync(path.join(data, 'manifest.json'), 'utf8'));
console.log(`Packaged ${manifest.total_hadiths} hadiths across ${manifest.collections.length} collections in ./www/data`);
