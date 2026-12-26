import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';

const PORT = Number(process.env.PORT || 3000);
const ROOT = process.cwd();
const ANDROID_ROOT = path.resolve(ROOT, 'JarvisAndroid');
const INDEX_FILE = path.resolve(ROOT, 'public', 'index.html');

function countKotlinFiles(dir) {
  if (!fs.existsSync(dir)) return 0;
  let total = 0;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) total += countKotlinFiles(full);
    else if (entry.name.endsWith('.kt')) total += 1;
  }
  return total;
}

function readAndroidVersion() {
  const gradlePath = path.join(ANDROID_ROOT, 'app', 'build.gradle.kts');
  if (!fs.existsSync(gradlePath)) return '0.2.0';
  const match = fs.readFileSync(gradlePath, 'utf8').match(/versionName\s*=\s*"([^"]+)"/);
  return match ? match[1] : '0.2.0';
}

const server = http.createServer((req, res) => {
  const urlPath = (req.url || '/').split('?')[0];

  if (urlPath === '/api/health') {
    res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(
      JSON.stringify({
        ok: true,
        mode: 'android-preview',
        kotlinFiles: countKotlinFiles(ANDROID_ROOT),
        version: readAndroidVersion(),
        routes: ['assistant', 'conversations', 'capabilities', 'publish', 'calendar', 'memory'],
      }),
    );
    return;
  }

  if (fs.existsSync(INDEX_FILE)) {
    res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
    res.end(fs.readFileSync(INDEX_FILE));
    return;
  }

  res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
  res.end('Not found');
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Jarvis interactive preview listening on port ${PORT}`);
});
