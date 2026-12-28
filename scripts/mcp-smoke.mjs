const gateway = 'http://localhost:18099';
const secret = process.env.CREDIT_BOT_SECRET || 'change-me-for-local-dev';
const userId = `demo-${Date.now()}`;

async function jsonResponse(response) {
  const raw = await response.text();
  if (!response.ok) throw new Error(`${response.status}: ${raw}`);
  const event = raw.split('\n').find(line => line.startsWith('data:'));
  return JSON.parse(event ? event.slice(5).trim() : raw);
}

const token = await jsonResponse(await fetch('http://localhost:8088/realms/ebank/protocol/openid-connect/token', {
  method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' },
  body: new URLSearchParams({ grant_type: 'password', client_id: 'ebank-angular', username: 'client1', password: 'client123' })
}));
const auth = { Authorization: `Bearer ${token.access_token}`, 'content-type': 'application/json' };
const mine = () => fetch(`${gateway}/credit-service/credits/mine`, { headers: auth }).then(jsonResponse);
const count = (await mine()).length;
const linkCode = await jsonResponse(await fetch(`${gateway}/credit-service/credits/telegram/link-code`, { method: 'POST', headers: auth }));
await jsonResponse(await fetch(`${gateway}/credit-service/credits/telegram/link`, {
  method: 'POST', headers: { 'content-type': 'application/json', 'X-Bot-Secret': secret },
  body: JSON.stringify({ code: linkCode.code, telegramId: userId })
}).then(async r => r.ok ? new Response('{}') : r));
if ((await mine()).length !== count) throw new Error('La liaison a créé une demande avant confirmation');

const url = `${gateway}/credit-service/mcp`;
let session = '';
async function mcp(method, params, id) {
  const headers = { 'content-type': 'application/json', accept: 'application/json, text/event-stream' };
  if (session) headers['Mcp-Session-Id'] = session;
  const response = await fetch(url, { method: 'POST', headers,
    body: JSON.stringify({ jsonrpc: '2.0', ...(id ? { id } : {}), method, ...(params ? { params } : {}) }) });
  if (!session) session = response.headers.get('mcp-session-id') || '';
  if (!id) { if (!response.ok) throw new Error(await response.text()); return; }
  const result = await jsonResponse(response);
  if (result.error) throw new Error(JSON.stringify(result.error));
  return result.result;
}

await mcp('initialize', { protocolVersion: '2025-03-26', capabilities: {}, clientInfo: { name: 'ebank-smoke', version: '1' } }, 1);
await mcp('notifications/initialized');
const listed = await mcp('tools/list', {}, 2);
const submit = listed.tools.find(tool => tool.name.endsWith('submitConfirmedCredit'));
const status = listed.tools.find(tool => tool.name.endsWith('listTelegramCredits'));
if (!submit || !status) throw new Error('Outils MCP manquants');
const deposited = await mcp('tools/call', { name: submit.name, arguments: { botSecret: secret, telegramId: userId, amount: 2200, months: 18 } }, 3);
if (deposited.isError) throw new Error(JSON.stringify(deposited));
const requests = await mine();
if (requests.length !== count + 1 || requests[0].channel !== 'TELEGRAM') throw new Error('Le dépôt Telegram via MCP est absent');
const tracked = await mcp('tools/call', { name: status.name, arguments: { botSecret: secret, telegramId: userId } }, 4);
if (tracked.isError || !JSON.stringify(tracked).includes(requests[0].reference)) throw new Error('Suivi Telegram via MCP incorrect');
console.log(`OK : liaison, absence de dépôt avant confirmation, dépôt MCP et suivi (${requests[0].reference})`);
