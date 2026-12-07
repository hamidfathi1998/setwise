// Append actual Istanbul counters to Karma's normal test result; assertions remain unchanged.
(function () {
    const complete = window.__karma__.complete;
    window.__karma__.complete = function (result) {
        result = result || {};
        result.coverage = window.__coverage__ || {};
        return complete.call(window.__karma__, result);
    };
}());
