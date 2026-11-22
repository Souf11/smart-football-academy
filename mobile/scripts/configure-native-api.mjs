import { readFile, writeFile } from 'node:fs/promises';

const address = process.env.SFA_NATIVE_API_BASE;
if (!address) {
  throw new Error('Set SFA_NATIVE_API_BASE to the HTTPS gateway URL ending in /api/v1.');
}

const api = new URL(address);
if (api.protocol !== 'https:' || !/\/api\/v1\/?$/.test(api.pathname) || api.username || api.password || api.search || api.hash) {
  throw new Error('SFA_NATIVE_API_BASE must be an HTTPS URL ending in /api/v1.');
}

const file = new URL('../www/index.html', import.meta.url);
const html = await readFile(file, 'utf8');
const marker = '<meta name="sfa-api-base" content="/api/v1"';
if (!html.includes(marker)) throw new Error('The mobile API base marker was not found in the built index.');
await writeFile(file, html.replace(marker, `<meta name="sfa-api-base" content="${api.href.replace(/\/$/, '')}"`));
