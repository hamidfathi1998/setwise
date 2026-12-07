const fs = require('node:fs');
const path = require('node:path');

module.exports = function (content, inputMap) {
    const { repo, output } = this.getOptions();
    const { createInstrumenter } = require(path.join(repo, '.github/probes/coverage/node_modules/istanbul-lib-instrument'));
    const filename = this.resourcePath;
    const sourceMapPath = filename + '.map';
    // Webpack may pass an intermediate map whose generated-space mappings are
    // intentionally empty. Kotlin's map beside the emitted module is the
    // source-of-truth map that still contains the original Kotlin locations.
    const map = fs.existsSync(sourceMapPath)
        ? JSON.parse(fs.readFileSync(sourceMapPath, 'utf8'))
        : inputMap;
    if (!map) throw new Error('Missing original Kotlin JS source map: ' + filename);
    const captured = path.join(output, 'js-instrumented-inputs');
    fs.mkdirSync(captured, { recursive: true });
    fs.writeFileSync(path.join(captured, path.basename(filename)), content);
    fs.writeFileSync(path.join(captured, path.basename(filename) + '.map'), JSON.stringify(map));
    const instrumenter = createInstrumenter({ esModules: true, produceSourceMap: true });
    const instrumented = instrumenter.instrumentSync(content, filename, map);
    this.callback(null, instrumented, instrumenter.lastSourceMap());
};
