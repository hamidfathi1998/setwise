// Explicit opt-in; no coverage package or fixture affects ordinary browser tests.
if (process.env.SETWISE_COVERAGE_PROOF === 'true') {
    const path = require('node:path');
    require(path.join(process.env.SETWISE_COVERAGE_REPO, '.github/probes/coverage/coverage-karma.js'))(config);
}
