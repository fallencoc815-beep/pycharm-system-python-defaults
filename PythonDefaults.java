package local.singlefile;

import com.intellij.ide.AppLifecycleListener;
import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.projectRoots.ProjectJdkTable;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.projectRoots.SdkType;
import com.intellij.openapi.projectRoots.impl.SdkConfigurationUtil;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class PythonDefaults implements AppLifecycleListener {
    static final Logger LOG = Logger.getInstance(PythonDefaults.class);
    // A fresh process inherits the current Windows PATH. Never cache an SDK across restarts.
    private static final CompletableFuture<SystemPython> DETECTED =
        CompletableFuture.supplyAsync(SystemPython::detect);

    @Override public void appFrameCreated(List<String> args) { /* start resolution during boot */ }
    @Override public void appStarted() {
        whenReady(() -> current());
    }

    static void whenReady(Runnable action) {
        DETECTED.whenComplete((py, error) -> {
            if (error != null) {
                LOG.warn("Could not detect Python", error);
                return;
            }
            if (!SystemPython.supported()) return;
            var app = ApplicationManager.getApplication();
            if (app != null && !app.isDisposed()) app.invokeLater(() -> {
                if (!app.isDisposed()) action.run();
            });
        });
    }

    private static Sdk register(String home) throws ReflectiveOperationException {
        SdkType type = SdkType.findByName("Python SDK");
        if (type == null) return null;
        try {
            return SdkConfigurationUtil.createAndAddSDK(home, type);
        } catch (NoSuchMethodError removed) {
            // Later platforms also expose the project-aware overload.
            return (Sdk) SdkConfigurationUtil.class.getMethod("createAndAddSDK",
                com.intellij.openapi.project.Project.class, Path.class, SdkType.class)
                .invoke(null, ProjectManager.getInstance().getDefaultProject(), Path.of(home), type);
        }
    }

    private static void preferences(SystemPython py) {
        try {
            var props = PropertiesComponent.getInstance();
            props.setValue("python.new.interpreter.fav.mode", "CUSTOM");
            props.setValue("python.new.interpreter.fav.method", "SELECT_EXISTING");
            props.setValue("python.new.interpreter.fav.manager", "PYTHON");
        } catch (LinkageError unavailable) {
            LOG.info("Wizard preferences unavailable. Using the project template.");
        }
        // This service belongs to the Python plugin. It is optional and may move.
        try {
            Class<?> type = Class.forName("com.jetbrains.python.sdk.PySdkSettings");
            Object service = type.getMethod("getInstance").invoke(null);
            type.getMethod("setPreferredVirtualEnvBaseSdk", String.class)
                .invoke(service, py.home().replace('/', '\\'));
            type.getMethod("setUseNewEnvironmentForNewProject", boolean.class).invoke(service, false);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            LOG.info("Optional Python settings unavailable. Using the project template.");
        }
    }

    static Sdk current() {
        try {
            if (!SystemPython.supported() || !DETECTED.isDone()) return null;
            SystemPython py = DETECTED.getNow(null);
            if (py == null) {
                LOG.warn("No usable system Python found. Keeping PyCharm defaults.");
                return null;
            }
            var app = ApplicationManager.getApplication();
            app.assertIsDispatchThread();
            Sdk found = null;
            for (Sdk s : ProjectJdkTable.getInstance().getAllJdks()) {
                if ("Python SDK".equals(s.getSdkType().getName()) && SystemPython.same(py.home(), s.getHomePath())) {
                    found = s;
                    break;
                }
            }
            if (found == null) found = register(py.home());
            if (found == null || !SystemPython.same(found.getHomePath(), py.home())) {
                LOG.warn("Cannot register system Python " + py.home());
                return null;
            }
            Sdk sdk = found;
            // Keep the SDK name stable so prior project references remain valid.
            try {
                if (!py.version().equals(sdk.getVersionString())) {
                    app.runWriteAction((Runnable) () -> {
                        var m = sdk.getSdkModificator();
                        m.setVersionString(py.version());
                        m.commitChanges();
                    });
                }
            } catch (LinkageError unavailable) {
                LOG.info("Leaving SDK version refresh to the IDE.");
            }
            try {
                var template = ProjectRootManager.getInstance(ProjectManager.getInstance().getDefaultProject());
                if (template.getProjectSdk() != sdk)
                    app.runWriteAction((Runnable) () -> template.setProjectSdk(sdk));
                LOG.info("System Python resolved: " + py.home() + " (" + py.version() + "), template=" + sdk.getName());
            } catch (LinkageError unavailable) {
                LOG.warn("Project template API unavailable. Keeping existing template.");
            }
            preferences(py);
            return sdk;
        } catch (ProcessCanceledException e) {
            throw e;
        } catch (Exception | LinkageError e) {
            LOG.warn("Could not sync system Python. Keeping the IDE selection.", e);
        }
        return null;
    }
}
