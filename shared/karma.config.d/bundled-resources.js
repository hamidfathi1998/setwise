// Serve the compiled resource tree at the same relative URL used by the Web app.
// The Kotlin test bundle lives in kotlin/, whereas Karma's page is served at /.
const resourcePath = require('node:path');
config.files.push({
    pattern: resourcePath.join(config.basePath, 'kotlin/composeResources/**/*'),
    included: false,
    served: true,
    watched: false,
});
config.proxies['/composeResources/'] = '/base/kotlin/composeResources/';
config.failOnEmptyTestSuite = true;
