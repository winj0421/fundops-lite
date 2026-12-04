// FundOps Lite 告警 Webhook 接收端（本地验证用）
// 用途：接收 Alertmanager 推送的告警/恢复通知，打印并写入 logs/alerts.log
// 局限：仅本地开发验证，不做持久化、不转发到真实通知渠道
// 安全：只记录 alert 字段（labels/annotations），不记录 JWT/密码

const http = require('http');
const fs = require('fs');
const path = require('path');

const PORT = 9091;
const LOG_FILE = path.join(__dirname, 'logs', 'alerts.log');

fs.mkdirSync(path.join(__dirname, 'logs'), { recursive: true });

const server = http.createServer((req, res) => {
  if (req.method === 'POST' && req.url === '/webhook') {
    let body = '';
    req.on('data', chunk => { body += chunk; });
    req.on('end', () => {
      try {
        const payload = JSON.parse(body);
        const status = payload.status;
        const alerts = Array.isArray(payload.alerts) ? payload.alerts : [];
        const summary = alerts.map(a =>
          `[${a.status.toUpperCase()}] ${a.labels.alertname} (severity=${a.labels.severity}, component=${a.labels.component})`
        ).join('; ');
        const line = `${new Date().toISOString()} status=${status} alerts=${alerts.length} :: ${summary}\n`;
        fs.appendFileSync(LOG_FILE, line, 'utf8');
        process.stdout.write(line);
      } catch (e) {
        process.stdout.write(`[parse-error] ${e.message}\n`);
      }
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ ok: true }));
    });
  } else {
    res.writeHead(404);
    res.end('not found');
  }
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Alert webhook receiver listening on http://localhost:${PORT}/webhook`);
});
