package com.liquidglasstv.launcher.web;

/** Single irreversible boundary: every check and durable backup must succeed before a PM call. */
final class AdbMutationGuard {
    interface Step { void run() throws Exception; }
    static void execute(Step authorization, Step durableBackup, Step revalidate,
                        Step command, Step observe, Step completed) throws Exception {
        authorization.run();
        durableBackup.run();
        authorization.run();
        revalidate.run();
        authorization.run();
        command.run();
        observe.run();
        completed.run();
    }
    private AdbMutationGuard(){}
}
