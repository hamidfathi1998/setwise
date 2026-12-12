package ir.hfathi.setwise.backend;

/** Independent JVM process entrypoint; all runtime values come from the environment. */
public final class BackendEntrypoint {
    private BackendEntrypoint() {
    }

    public static void main(String[] args) {
        MainKt.startServer(ServerConfiguration.Companion.fromEnvironment(System.getenv()));
    }
}
