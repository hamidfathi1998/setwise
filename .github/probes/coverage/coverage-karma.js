// Opt-in proof. Only emitted first-party Kotlin/JS modules are instrumented here;
// third-party/generated bundle branches cannot establish original Kotlin coverage.
module.exports = function (config) {
    const fs = require('node:fs');
    const path = require('node:path');
    const repo = process.env.SETWISE_COVERAGE_REPO;
    const output = process.env.SETWISE_COVERAGE_OUTPUT;
    if (!repo || !output || !path.isAbsolute(output)) throw new Error('Configure external coverage evidence directory');
    fs.mkdirSync(output, { recursive: true });
    const Reporter = function () {
        this.onBrowserComplete = function (_browser, result) {
            fs.writeFileSync(path.join(output, 'js-coverage-raw.json'), JSON.stringify(result.coverage || {}, null, 2));
        };
    };
    Reporter.$inject = [];
    config.plugins.push({ 'reporter:setwise-coverage': ['type', Reporter] });
    config.reporters.push('setwise-coverage');
    config.files.unshift({ pattern: path.join(repo, '.github/probes/coverage/coverage-client.js'), included: true, served: true, watched: false });
    config.client = config.client || {};
    config.client.mocha = config.client.mocha || {};
    config.client.mocha.grep = process.env.SETWISE_COVERAGE_PROOF_PHASE === 'negative'
        ? 'CoverageFixtureTest.*coversMostOutcomes' : 'CoverageFixtureTest|RenderFixtureTest';
    config.webpack.module = config.webpack.module || {};
    const rules = config.webpack.module.rules = config.webpack.module.rules || [];
    rules.unshift({ test: filename => /^SetWise-shared(?:-test)?\.js$/.test(path.basename(filename)), enforce: 'post',
        use: [{ loader: path.join(repo, '.github/probes/coverage/istanbul-loader.cjs'), options: { repo, output } }] });
};
