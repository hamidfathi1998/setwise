// Public synthetic fixture configuration only; never place credentials here.
config.client = config.client || {};
// The real HTTPS case performs six bounded requests; Mocha's 2s default expires first.
// Kotlin runTest still bounds each case to 60s and HttpTimeout bounds each request.
config.client.mocha = Object.assign({}, config.client.mocha, { timeout: 70000 });
config.client.setwiseHttp = {
  base: process.env.SETWISE_HTTP_PROBE_BASE || "",
  corsDenied: process.env.SETWISE_HTTP_PROBE_CORS_DENIED || "",
};
