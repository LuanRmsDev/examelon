// QA only: a fake Supabase Auth on :54321 (any email signs in; tokens signed with a key made at start) and a static CDN on :54322.
import http from 'node:http'; import crypto from 'node:crypto'; import fs from 'node:fs'; import path from 'node:path';
const { publicKey, privateKey } = crypto.generateKeyPairSync('rsa', { modulusLength: 2048 });
const jwk = { ...publicKey.export({ format: 'jwk' }), kid: 'qa1', alg: 'RS256', use: 'sig' };
const b64 = o => Buffer.from(typeof o === 'string' ? o : JSON.stringify(o)).toString('base64url');
const ISS = 'http://localhost:54321/auth/v1';
const uuid = s => { const h = crypto.createHash('sha1').update(s).digest('hex'); return `${h.slice(0,8)}-${h.slice(8,12)}-4${h.slice(13,16)}-a${h.slice(17,20)}-${h.slice(20,32)}`; };
function session(email) {
  const sub = uuid('u:' + email), sid = uuid('s:' + email + Date.now()), now = Math.floor(Date.now() / 1000);
  const head = b64({ alg: 'RS256', typ: 'JWT', kid: 'qa1' });
  const body = b64({ iss: ISS, aud: 'authenticated', sub, email, session_id: sid, role: 'authenticated', is_anonymous: false, iat: now, exp: now + 86400 });
  const sig = crypto.sign('RSA-SHA256', Buffer.from(head + '.' + body), privateKey).toString('base64url');
  const user = { id: sub, aud: 'authenticated', role: 'authenticated', email, email_confirmed_at: '2026-01-01T00:00:00Z', app_metadata: { provider: 'email' }, user_metadata: {}, created_at: '2026-01-01T00:00:00Z', updated_at: '2026-01-01T00:00:00Z' };
  return { access_token: `${head}.${body}.${sig}`, token_type: 'bearer', expires_in: 86400, expires_at: now + 86400, refresh_token: 'r-' + email, user };
}
let last = null;
http.createServer((req, res) => {
  res.setHeader('Access-Control-Allow-Origin', '*'); res.setHeader('Access-Control-Allow-Headers', '*'); res.setHeader('Access-Control-Allow-Methods', '*');
  if (req.method === 'OPTIONS') { res.writeHead(204); return res.end(); }
  let data = ''; req.on('data', c => data += c); req.on('end', () => {
    const url = new URL(req.url, 'http://x'); const send = (o, c = 200) => { res.writeHead(c, { 'content-type': 'application/json' }); res.end(JSON.stringify(o)); };
    console.log(req.method, url.pathname);
    if (url.pathname.endsWith('/jwks.json')) return send({ keys: [jwk] });
    if (url.pathname.endsWith('/token')) { let j = {}; try { j = JSON.parse(data || '{}'); } catch {} const email = j.email || (last && last.user.email) || 'qa@example.test'; last = session(email); return send(last); }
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
