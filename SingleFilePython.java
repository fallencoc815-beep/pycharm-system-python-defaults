package local.singlefile;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.util.Ref;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.platform.DirectoryProjectConfigurator;
import com.intellij.platform.PlatformProjectOpenProcessor;
import java.util.Locale;
import java.nio.file.Path;

public final class SingleFilePython implements DirectoryProjectConfigurator {
    private static final Logger LOG = Logger.getInstance(SingleFilePython.class);

    private static boolean temporary(Project project, VirtualFile base) {
        try {
            return PlatformProjectOpenProcessor.Companion.isTempProject(project);
        } catch (LinkageError unavailable) {
            // Restrict the fallback to the IDE's one-file temp layout. Never use a
            // folder name alone as permission to change a project interpreter.
            String location = project.getBasePath();
            if (location == null || !project.getName().toLowerCase(Locale.ROOT).endsWith(".py")) return false;
            Path dir = Path.of(location).toAbsolutePath().normalize();
            Path temp = Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();
            return temp.equals(dir.getParent()) && base.getName().equals(dir.getFileName().toString())
                && base.getName().matches(java.util.regex.Pattern.quote(project.getName()) + "[0-9]+");
        }
    }

    @Override
    public void configureProject(Project project, VirtualFile base, Ref<Module> ref, boolean createdByWizard) {
        try {
            configureScript(project, base, ref, createdByWizard);
        } catch (LinkageError unavailable) {
            LOG.warn("Standalone configuration unavailable on this platform. Using IDE defaults.", unavailable);
        }
    }

    private void configureScript(Project project, VirtualFile base, Ref<Module> ref, boolean createdByWizard) {
        Module module = ref.get();
        if (module == null || createdByWizard || !temporary(project, base)) return;
        // PyCharm initially uses a temporary directory named after the script.
        if (!project.getName().toLowerCase(Locale.ROOT).endsWith(".py") &&
            !base.getName().matches("(?i).*\\.py[0-9]+")) return;
        if (!SystemPython.supported()) return;
        Sdk sdk = PythonDefaults.current();
        if (sdk == null) {
            PythonDefaults.whenReady(() -> {
                if (project.isDisposed() || module.isDisposed()) return;
                Sdk resolved = PythonDefaults.current();
                if (resolved != null) applyDefault(project, module, resolved);
            });
            return;
        }
        applyDefault(project, module, sdk);
    }

    private void applyDefault(Project project, Module module, Sdk sdk) {
        ApplicationManager.getApplication().runWriteAction((Runnable) () -> {
            ProjectRootManager roots = ProjectRootManager.getInstance(project);
            if (roots.getProjectSdkName() != null || !ModuleRootManager.getInstance(module).isSdkInherited()) return;
            roots.setProjectSdk(sdk);
            LOG.info("Standalone Python default set to " + sdk.getHomePath() +
                     ", module inherits it: " + sdk.equals(ModuleRootManager.getInstance(module).getSdk()));
        });
    }
}
