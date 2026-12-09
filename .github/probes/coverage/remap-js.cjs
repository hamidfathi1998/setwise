const fs = require('node:fs');
const path = require('node:path');
const { createCoverageMap } = require('istanbul-lib-coverage');
const { createSourceMapStore } = require('istanbul-lib-source-maps');

(async () => {
    const output = path.resolve(process.argv[2]);
    const report = path.join(output, 'original-source-analysis.json');
    if (fs.existsSync(report)) throw new Error('Use a fresh analysis result; preserve earlier evidence');
    const raw = JSON.parse(fs.readFileSync(path.join(output, 'js-coverage-raw.json'), 'utf8'));
    const store = createSourceMapStore();
    const mapped = await store.transformCoverage(createCoverageMap(raw));
    fs.writeFileSync(path.join(output, 'js-coverage-remapped.json'), JSON.stringify(mapped.toJSON(), null, 2));
    const contract = JSON.parse(fs.readFileSync(path.join(__dirname, 'fixture-contract.json'), 'utf8'));
    const result = { tool: 'Istanbul 6.0.3 / source-maps 5.0.6', scope: 'Original Kotlin fixture mapping candidate',
        rawFiles: Object.keys(raw), remappedFiles: mapped.files(), status: 'BLOCKED' };
    const matches = mapped.files().filter(name => name.endsWith('/CoverageFixture.kt'));
    if (matches.length !== 1) result.reason = 'The original Kotlin fixture did not map to exactly one coverage record';
    else {
        const file = mapped.fileCoverageFor(matches[0]);
        const data = file.toJSON();
        const lines = file.getLineCoverage();
        const outcomes = Object.values(data.b).flat();
        result.fixture = { file: matches[0], lineHits: lines, branchHits: data.b, branchMap: data.branchMap,
            candidateSummary: file.toSummary().toJSON(), expectedOriginalLines: contract.executableLines,
            expectedOriginalOutcomes: contract.branchOutcomes,
            sourceMapping: { statementEntries: Object.keys(data.statementMap).length,
                mappedLineEntries: Object.keys(lines).length, mappedBranchOutcomes: outcomes.length } };
        const sameLines = JSON.stringify(Object.keys(lines).map(Number).sort((a, b) => a - b)) === JSON.stringify(contract.executableLines);
        if (!result.fixture.sourceMapping.statementEntries || !sameLines || outcomes.length !== contract.branchOutcomes) {
            result.reason = 'Generated coverage does not provide a complete original Kotlin line/branch mapping: '
                + `${result.fixture.sourceMapping.statementEntries} statement entries, `
                + `${result.fixture.sourceMapping.mappedLineEntries} line entries and `
                + `${result.fixture.sourceMapping.mappedBranchOutcomes}/${contract.branchOutcomes} branch outcomes`;
        } else {
            result.status = Object.values(lines).every(count => count > 0) && outcomes.every(count => count > 0) ? 'PASS_FIXTURE_ONLY' : 'FAIL_FIXTURE';
            result.reason = 'Candidate fixture result only; complete product mapping, renderer/adapters and additional controls remain required';
        }
    }
    fs.writeFileSync(report, JSON.stringify(result, null, 2));
    console.log(JSON.stringify(result, null, 2));
    process.exitCode = result.status === 'PASS_FIXTURE_ONLY' ? 0 : 1;
})().catch(error => { console.error(error); process.exitCode = 1; });
