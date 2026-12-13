package ir.hfathi.setwise.backend;

/** Independent JVM process entrypoint; all runtime values come from the environment. */
public final class BackendEntrypoint {
    private BackendEntrypoint() {
    }

    public static void main(String[] args) {
        // Keep the nonzero JVM exit on startup failure without printing an exception chain.
        Thread.currentThread().setUncaughtExceptionHandler(
                (thread, failure) -> RequestLoggingKt.logStartupFailure(failure));
        MainKt.startServer(ServerConfiguration.Companion.fromEnvironment(System.getenv()));
    }
}
