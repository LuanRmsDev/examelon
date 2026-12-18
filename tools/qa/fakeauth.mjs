// QA only: a fake Supabase Auth on :54321 (any email signs in; tokens signed with a key made at start) and a static CDN on :54322.
// Every user has a verified authenticator (factor qa-totp-factor): any 6-digit code passes, so the admin dashboard can be signed in to.
import http from 'node:http'; import crypto from 'node:crypto'; import fs from 'node:fs'; import path from 'node:path';
const { publicKey, privateKey } = crypto.generateKeyPairSync('rsa', { modulusLength: 2048 });
const jwk = { ...publicKey.export({ format: 'jwk' }), kid: 'qa1', alg: 'RS256', use: 'sig' };
const b64 = o => Buffer.from(typeof o === 'string' ? o : JSON.stringify(o)).toString('base64url');
const ISS = 'http://localhost:54321/auth/v1';
const uuid = s => { const h = crypto.createHash('sha1').update(s).digest('hex'); return `${h.slice(0,8)}-${h.slice(8,12)}-4${h.slice(13,16)}-a${h.slice(17,20)}-${h.slice(20,32)}`; };
function session(email, mfa = false) {
  const sub = uuid('u:' + email), sid = uuid('s:' + email + Date.now()), now = Math.floor(Date.now() / 1000);
  const head = b64({ alg: 'RS256', typ: 'JWT', kid: 'qa1' });
  const body = b64({ iss: ISS, aud: 'authenticated', sub, email, session_id: sid, role: 'authenticated', is_anonymous: false, iat: now, exp: now + 86400,
    aal: mfa ? 'aal2' : 'aal1', amr: mfa ? [{ method: 'password', timestamp: now }, { method: 'totp', timestamp: now }] : [{ method: 'password', timestamp: now }] });
  const sig = crypto.sign('RSA-SHA256', Buffer.from(head + '.' + body), privateKey).toString('base64url');
  const user = { id: sub, aud: 'authenticated', role: 'authenticated', email, email_confirmed_at: '2026-01-01T00:00:00Z', app_metadata: { provider: 'email' }, user_metadata: {},
    factors: [{ id: FACTOR, factor_type: 'totp', status: 'verified', friendly_name: 'QA' }], created_at: '2026-01-01T00:00:00Z', updated_at: '2026-01-01T00:00:00Z' };
  return { access_token: `${head}.${body}.${sig}`, token_type: 'bearer', expires_in: 86400, expires_at: now + 86400, refresh_token: 'r-' + email, user };
}
const FACTOR = 'qa-totp-factor';
let last = null;
http.createServer((req, res) => {
  res.setHeader('Access-Control-Allow-Origin', '*'); res.setHeader('Access-Control-Allow-Headers', '*'); res.setHeader('Access-Control-Allow-Methods', '*');
  if (req.method === 'OPTIONS') { res.writeHead(204); return res.end(); }
  let data = ''; req.on('data', c => data += c); req.on('end', () => {
    const url = new URL(req.url, 'http://x'); const send = (o, c = 200) => { res.writeHead(c, { 'content-type': 'application/json' }); res.end(JSON.stringify(o)); };
    console.log(req.method, url.pathname);
    if (url.pathname.endsWith('/jwks.json')) return send({ keys: [jwk] });
    if (url.pathname.endsWith('/token')) { let j = {}; try { j = JSON.parse(data || '{}'); } catch {} const email = j.email || (last && last.user.email) || 'qa@example.test'; last = session(email); return send(last); }
    if (url.pathname.endsWith('/factors/' + FACTOR + '/challenge')) return send({ id: 'qa-challenge-' + Date.now(), type: 'totp', expires_at: Math.floor(Date.now() / 1000) + 300 });
    if (url.pathname.endsWith('/factors/' + FACTOR + '/verify')) {
      let j = {}; try { j = JSON.parse(data || '{}'); } catch {}
      if (!/^\d{6}$/.test(j.code || '') || !last) return send({ msg: 'Invalid TOTP code' }, 422);
      last = session(last.user.email, true); return send(last);
    }
    if (url.pathname.endsWith('/user')) return send((last || session('qa@example.test')).user);
    if (url.pathname.endsWith('/logout')) { res.writeHead(204); return res.end(); }
    if (url.pathname.endsWith('/settings')) return send({ external: {}, disable_signup: false, mailer_autoconfirm: true });
    send({}, 404);
  });
}).listen(54321, '127.0.0.1', () => console.log('fake auth on 54321'));
// Static files (the CDN): serves QA_CDN_DIR, so audio and pictures load as they do from R2.
const root = process.argv[2] || '.';
const types = { '.m4a': 'audio/mp4', '.mp3': 'audio/mpeg', '.jpg': 'image/jpeg', '.png': 'image/png', '.webp': 'image/webp' };
http.createServer((req, res) => {
  res.setHeader('Access-Control-Allow-Origin', '*');
  const file = path.join(root, decodeURIComponent(new URL(req.url, 'http://x').pathname));
  if (!file.startsWith(path.resolve(root)) || !fs.existsSync(file) || fs.statSync(file).isDirectory()) { res.writeHead(404); return res.end(); }
  const body = fs.readFileSync(file);
  res.writeHead(200, { 'content-type': types[path.extname(file)] || 'application/octet-stream', 'content-length': body.length, 'accept-ranges': 'bytes' }); res.end(body);
}).listen(54322, '127.0.0.1', () => console.log('cdn on 54322'));
// A fake S3 (R2) on :54323 over the same folder as the CDN, for the admin dashboard: point the server at it with
// R2_ENDPOINT=http://localhost:54323. Path-style only; the bucket name is ignored. Uploads appear on the CDN at once.
const xml = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
function unchunk(buf) { // aws-chunked bodies: "<hex size>;chunk-signature=...\r\n<bytes>\r\n" ... "0;...\r\n" + trailers
  const out = []; let i = 0;
  while (i < buf.length) {
    const eol = buf.indexOf('\r\n', i); if (eol < 0) break;
    const size = parseInt(buf.slice(i, eol).toString().split(';')[0], 16); if (!size) break;
    out.push(buf.slice(eol + 2, eol + 2 + size)); i = eol + 2 + size + 2;
  }
  return Buffer.concat(out);
}
function walk(dir, base = '') {
  if (!fs.existsSync(dir)) return [];
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap((e) => e.isDirectory() ? walk(path.join(dir, e.name), base + e.name + '/') : [base + e.name]);
}
http.createServer((req, res) => {
  const chunks = []; req.on('data', (c) => chunks.push(c)); req.on('end', () => {
    const url = new URL(req.url, 'http://x');
    const [, , ...rest] = decodeURIComponent(url.pathname).split('/'); const key = rest.join('/');
    const file = path.join(path.resolve(root), key);
    if (key && !file.startsWith(path.resolve(root) + path.sep)) { res.writeHead(400); return res.end(); }
    console.log('s3', req.method, key || url.search);
    if (!key && req.method === 'HEAD') { res.writeHead(200); return res.end(); }
    if (!key && req.method === 'GET') {
      const prefix = url.searchParams.get('prefix') || '';
      const items = walk(path.resolve(root)).filter((k) => k.startsWith(prefix)).sort().map((k) => {
        const st = fs.statSync(path.join(path.resolve(root), k));
        return `<Contents><Key>${xml(k)}</Key><LastModified>${st.mtime.toISOString()}</LastModified><ETag>"x"</ETag><Size>${st.size}</Size><StorageClass>STANDARD</StorageClass></Contents>`;
      });
      res.writeHead(200, { 'content-type': 'application/xml' });
      return res.end(`<?xml version="1.0" encoding="UTF-8"?><ListBucketResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/"><Name>qa</Name><Prefix>${xml(prefix)}</Prefix><KeyCount>${items.length}</KeyCount><MaxKeys>1000</MaxKeys><IsTruncated>false</IsTruncated>${items.join('')}</ListBucketResult>`);
    }
    if (req.method === 'PUT') {
      let body = Buffer.concat(chunks);
      if (/aws-chunked/.test(req.headers['content-encoding'] || '') || /^STREAMING/.test(req.headers['x-amz-content-sha256'] || '')) body = unchunk(body);
      fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, body);
      res.writeHead(200, { ETag: '"x"' }); return res.end();
    }
    const exists = fs.existsSync(file) && !fs.statSync(file).isDirectory();
    if (req.method === 'DELETE') { if (exists) fs.unlinkSync(file); res.writeHead(204); return res.end(); }
    if (!exists) { res.writeHead(404, { 'content-type': 'application/xml' }); return res.end(req.method === 'HEAD' ? undefined : '<Error><Code>NoSuchKey</Code></Error>'); }
    const st = fs.statSync(file);
    res.writeHead(200, { 'content-length': st.size, 'last-modified': st.mtime.toUTCString(), ETag: '"x"' });
    return res.end(req.method === 'HEAD' ? undefined : fs.readFileSync(file));
  });
}).listen(54323, '127.0.0.1', () => console.log('s3 on 54323'));
