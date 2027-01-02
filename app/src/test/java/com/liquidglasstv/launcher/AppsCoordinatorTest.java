package com.liquidglasstv.launcher;

import com.liquidglasstv.launcher.ui.AppGridModel;
import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.Assert.*;

public class AppsCoordinatorTest {
    private static AppInfo app(String key, String title, long version) {
        AppInfo app = new AppInfo();
        app.key = key;
        app.label = title;
        app.tvApp = true;
        app.firstInstallTime = 100;
        app.lastUpdateTime = 100 + version;
        app.versionCode = version;
        return app;
    }

    private static final class ManualExecutor extends AbstractExecutorService {
        final Queue<Runnable> work = new ArrayDeque<>();
        boolean stopped;
        @Override public void shutdown() { stopped = true; }
        @Override public List<Runnable> shutdownNow() {
            stopped = true;
            List<Runnable> pending = new ArrayList<>(work);
            work.clear();
            return pending;
        }
        @Override public boolean isShutdown() { return stopped; }
        @Override public boolean isTerminated() { return stopped && work.isEmpty(); }
        @Override public boolean awaitTermination(long time, TimeUnit unit) { return isTerminated(); }
        @Override public void execute(Runnable r) { work.add(r); }
    }

    private static final class Fixture {
        final Queue<Runnable> main = new ArrayDeque<>();
        final ManualExecutor executor = new ManualExecutor();
        final AppsCoordinator coordinator = new AppsCoordinator(main::add, executor);
        List<AppInfo> installed = Collections.emptyList(), visible = Collections.emptyList();
        final List<List<AppInfo>> publications = new ArrayList<>();
        int invalidations, renders, callbacks;
        final Supplier<List<AppInfo>> query = () -> new ArrayList<>(installed);

        void request() {
            coordinator.loadAppsAsync(() -> callbacks++, query, () -> false,
                    () -> invalidations++, (apps, force) -> {
                        publications.add(apps);
                        if (force || !AppCatalogSnapshot.samePresentation(visible, apps)) {
                            visible = apps;
                            renders++;
                        }
                    });
        }

        void finish() {
            while (!executor.work.isEmpty() || !main.isEmpty()) {
                if (!executor.work.isEmpty()) executor.work.remove().run();
                if (!main.isEmpty()) main.remove().run();
            }
        }
    }

    @Test public void resumeQueryFindsInstallAndRemovalWithoutAnyPackageBroadcast() {
        Fixture f = new Fixture();
        AppInfo existing = app("base/Activity", "Base", 1);
        AppInfo added = app("new/Activity", "New", 1);
        f.installed = Collections.singletonList(existing);
        f.request(); f.finish();
        assertEquals(1, f.visible.size());
        f.installed = Arrays.asList(existing, added);
        f.request(); f.finish(); // Lifecycle refresh; deliberately no markPackagesChanged.
        assertEquals(Arrays.asList(existing, added), f.visible);
        f.installed = Collections.singletonList(existing);
        f.request(); f.finish();
        assertEquals(Collections.singletonList(existing), f.visible);
        assertEquals(1, f.invalidations); // No global icon eviction on every HOME.
        assertEquals(3, f.renders);
    }

    @Test public void unchangedHomeDoesNotRebuildButSameComponentUpdateDoes() {
        Fixture f = new Fixture();
        f.installed = Collections.singletonList(app("base/Activity", "Base", 1));
        f.request(); f.finish();
        f.installed = Collections.singletonList(app("base/Activity", "Base", 1));
        f.request(); f.finish();
        assertEquals(1, f.renders);
        f.installed = Collections.singletonList(app("base/Activity", "Base", 2));
        f.request(); f.finish();
        assertEquals(2, f.renders);
        assertEquals(2L, f.visible.get(0).versionCode);
    }

    @Test public void packageChangeDuringQueryDiscardsStaleCatalogAndKeepsInvalidation() {
        Fixture f = new Fixture();
        AppInfo existing = app("base/Activity", "Base", 1);
        AppInfo added = app("new/Activity", "New", 1);
        f.installed = Collections.singletonList(existing);
        f.request(); f.finish();
        f.request();
        f.executor.work.remove().run(); // old query result waiting for main thread
        f.installed = Arrays.asList(existing, added);
        f.coordinator.markPackagesChanged();
        f.request(); // notification and Home can overlap
        f.main.remove().run();
        assertEquals(1, f.publications.size()); // stale result NOT published
        f.finish();
        assertEquals(Arrays.asList(existing, added), f.visible);
        assertEquals(2, f.invalidations);
        assertEquals(2, f.publications.size());
        assertEquals(3, f.callbacks);
    }

    @Test public void closeRejectsResultAlreadyPostedToMain() {
        Fixture f = new Fixture();
        f.request();
        f.executor.work.remove().run();
        f.coordinator.close();
        f.main.remove().run();
        assertTrue(f.publications.isEmpty());
        assertEquals(0, f.callbacks);
    }

    @Test public void catalogComparisonAccountsForFocusAndUpdatedMetadata() {
        AppInfo focused = app("base/Activity", "Base", 1);
        AppInfo same = app("base/Activity", "Base", 1);
        assertTrue(AppCatalogSnapshot.samePresentation(Collections.singletonList(focused), Collections.singletonList(same)));
        same.bannerResource = 10;
        assertFalse(AppCatalogSnapshot.samePresentation(Collections.singletonList(focused), Collections.singletonList(same)));
        same.bannerResource = 0;
        same.label = "New name";
        assertFalse(AppCatalogSnapshot.samePresentation(Collections.singletonList(focused), Collections.singletonList(same)));
        AppInfo added = app("other/Activity", "Other", 1);
        assertEquals(1, AppGridModel.selection(Arrays.asList(added, same), focused.key, 0));
        assertEquals(0, AppGridModel.selection(Collections.singletonList(added), focused.key, 1));
    }
}
