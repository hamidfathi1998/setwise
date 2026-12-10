package ir.hfathi.setwise.backend;

import java.util.Collections;

/** Independent JVM process entrypoint; all runtime values come from the environment. */
public final class BackendEntrypoint {
    private BackendEntrypoint() {
    }

    public static void main(String[] args) {
        MainKt.createServer(
                ServerConfiguration.Companion.fromEnvironment(System.getenv()),
                Collections.emptyList()
        ).start(false);
    }
}
