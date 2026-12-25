import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';

const PORT = Number(process.env.PORT || 3000);
const ANDROID_ROOT = path.resolve(process.cwd(), 'JarvisAndroid');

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

function escapeHtml(value) {
  return String(value)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;');
}

const server = http.createServer((req, res) => {
  if (req.url === '/api/health') {
    res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(JSON.stringify({ ok: true, mode: 'android-only', kotlinFiles: countKotlinFiles(ANDROID_ROOT) }));
    return;
  }

  const kotlinCount = countKotlinFiles(ANDROID_ROOT);
  const html = `<!doctype html>
<html lang="fa" dir="rtl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Jarvis Android — Workspace Notice</title>
  <style>
    body { margin: 0; font-family: system-ui, -apple-system, sans-serif; background: #040812; color: #e6faff; display: grid; place-items: center; min-height: 100vh; padding: 24px; }
    main { max-width: 560px; width: 100%; border: 1px solid rgba(0,229,255,.35); background: #060e1b; padding: 28px; }
    h1 { margin: 0 0 10px; font-size: 20px; color: #7defff; }
    p { margin: 0 0 12px; line-height: 1.7; font-size: 14px; color: #b9dce8; }
    code { direction: ltr; display: inline-block; font-family: ui-monospace, monospace; background: #081529; color: #00e5ff; padding: 2px 6px; border: 1px solid rgba(0,229,255,.25); }
    .meta { margin-top: 18px; padding-top: 14px; border-top: 1px solid rgba(0,229,255,.18); font-size: 12px; color: #8fb7c7; direction: ltr; font-family: ui-monospace, monospace; }
  </style>
</head>
<body>
  <main>
    <h1>Jarvis — مخزن اختصاصی اندروید</h1>
    <p>نسخه وب طبق درخواست شما حذف شده است و این پروژه فقط شامل اپلیکیشن بومی اندروید در مسیر <code>JarvisAndroid/</code> با شناسه <code>com.jarvis.assistant</code> است.</p>
    <p>این صفحه فقط برای سلامت اجرای کانتینر (پورت 3000) نگه داشته شده و هیچ وابستگی وبی ندارد. برای بیلد و تست، پوشه <code>JarvisAndroid/</code> را در Android Studio باز کنید (JDK 17 + Android SDK 35).</p>
    <div class="meta">MODE: ANDROID_ONLY · KOTLIN_FILES: ${escapeHtml(kotlinCount)} · PACKAGE_DEPS: 0</div>
  </main>
</body>
</html>`;

  res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
  res.end(html);
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Jarvis Android workspace notice listening on port ${PORT}`);
});
