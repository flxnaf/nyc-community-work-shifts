const { spawn } = require('node:child_process');
const { resolve } = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');

const appOrigin = 'http://127.0.0.1:8787';
let startup;

function databaseEnvironment() {
  const url = new URL(process.env.DATABASE_URL || process.env.POSTGRES_URL);
  const properties = new URLSearchParams();
  properties.set('sslmode', url.searchParams.get('sslmode') === 'disable' ? 'disable' : 'verify-full');
  properties.set('sslfactory', 'org.postgresql.ssl.DefaultJavaSSLFactory');
  if (url.searchParams.get('channel_binding') === 'require') {
    properties.set('channelBinding', 'require');
  }
  return {
    SPRING_DATASOURCE_URL: `jdbc:postgresql://${url.host}${url.pathname}?${properties}`,
    SPRING_DATASOURCE_USERNAME: decodeURIComponent(url.username),
    SPRING_DATASOURCE_PASSWORD: decodeURIComponent(url.password)
  };
}

async function awaitApplication() {
  const runtime = resolve(process.cwd(), 'vercel-runtime');
  const java = spawn(resolve(runtime, 'jre/bin/java'), [
    '-Xms48m', '-Xmx384m', '-jar', resolve(runtime, 'app.jar'),
    '--server.port=8787', '--spring.profiles.active=hosted-demo'
  ], {
    env: { ...process.env, ...databaseEnvironment() },
    stdio: ['ignore', 'inherit', 'inherit']
  });

  const exited = new Promise((_, reject) => {
    java.once('error', reject);
    java.once('exit', () => {
      startup = undefined;
      reject(new Error('Demo process exited'));
    });
  });
  const ready = (async () => {
    const cutoff = Date.now() + 23_000;
    while (Date.now() < cutoff) {
      const page = await fetch(`${appOrigin}/profiles`, {
        signal: AbortSignal.timeout(1500)
      }).then(result => result.ok ? result.text() : '').catch(() => '');
      if (page.includes('Avery Chen')) return;
      await delay(225);
    }
    java.kill();
    throw new Error('Demo did not start');
  })();

  return Promise.race([ready, exited]);
}

module.exports = async (request, response) => {
  if (!['GET', 'HEAD', 'POST'].includes(request.method)) {
    response.setHeader('Allow', 'GET, HEAD, POST');
    return response.status(405).end();
  }
  const { __demoPath: path = '', ...query } = request.query;
  const target = new URL(appOrigin);
  target.pathname = `/${Array.isArray(path) ? path.join('/') : path}`;
  for (const [name, values] of Object.entries(query)) {
    for (const value of [values].flat()) target.searchParams.append(name, value);
  }

  const headers = new Headers({ 'X-Forwarded-Proto': 'https' });
  for (const name of ['cookie', 'content-type', 'accept']) {
    if (request.headers[name]) headers.set(name, request.headers[name]);
  }
  const body = request.method === 'POST' ? request.body : undefined;
  const form = body && typeof body === 'object' && !Buffer.isBuffer(body)
    ? new URLSearchParams(body).toString()
    : body;

  response.setHeader('Cache-Control', 'private, no-store');
  response.setHeader('X-Robots-Tag', 'noindex, nofollow');
  if (target.pathname === '/robots.txt') {
    response.setHeader('Content-Type', 'text/plain; charset=utf-8');
    return response.status(200).send('User-agent: *\nDisallow: /\n');
  }

  let upstream;
  try {
    startup ??= awaitApplication().catch(error => {
      startup = undefined;
      throw error;
    });
    await startup;
    upstream = await fetch(target, {
      method: request.method, headers, body: form, redirect: 'manual',
      signal: AbortSignal.timeout(5_000)
    });
  } catch (error) {
    console.error('Hosted demo request failed', error.name);
    response.setHeader('Retry-After', '5');
    return response.status(503).send('The demo is starting or temporarily unavailable. Try again in a few seconds.');
  }

  const location = upstream.headers.get('location');
  if (location) {
    const redirect = new URL(location, target);
    response.setHeader('Location', `${redirect.pathname}${redirect.search}${redirect.hash}`);
  }
  const contentType = upstream.headers.get('content-type');
  if (contentType) response.setHeader('Content-Type', contentType);
  const cookies = upstream.headers.getSetCookie();
  if (cookies.length) response.setHeader('Set-Cookie', cookies);
  return response.status(upstream.status).end(Buffer.from(await upstream.arrayBuffer()));
};
