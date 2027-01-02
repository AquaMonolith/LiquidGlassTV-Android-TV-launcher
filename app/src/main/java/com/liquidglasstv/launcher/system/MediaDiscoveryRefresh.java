package com.liquidglasstv.launcher.system;

/** Coalesce notification updates without reading their content or polling in the background. */
final class MediaDiscoveryRefresh {
    enum Publication { NONE, CHANGED, SAME_TOKEN }

    interface Scheduler {
        void schedule(Runnable callback);
        void cancel(Runnable callback);
    }

    private final Scheduler scheduler;
    private final Runnable refresh;
    private Runnable pending;

    MediaDiscoveryRefresh(Scheduler scheduler, Runnable refresh) {
        this.scheduler = scheduler;
        this.refresh = refresh;
    }

    void notification(Publication update) {
        if (update == Publication.CHANGED) immediate();
        else if (update == Publication.SAME_TOKEN) request();
    }

    // The system can change the media-key target without changing its active-session list.
    // Null/foreign targets also matter: a previously selected target may have disappeared.
    void mediaKeyChanged(boolean selectedAppsExist) {
        if (selectedAppsExist) immediate();
    }

    private void request() {
        if (pending != null) return;
        Runnable callback = new Runnable() {
            @Override public void run() {
                if (pending != this) return;
                pending = null;
                refresh.run();
            }
        };
        pending = callback;
        scheduler.schedule(callback);
    }

    private void immediate() {
        cancel();
        refresh.run();
    }

    void cancel() {
        if (pending == null) return;
        scheduler.cancel(pending);
        pending = null;
    }
}
