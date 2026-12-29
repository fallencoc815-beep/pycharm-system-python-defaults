package local.singlefile;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.ex.AnActionListener;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.observable.properties.ObservableMutableProperty;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.projectRoots.Sdk;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.Timer;

public final class NewPythonProject implements AnActionListener {
    @Override public void beforeActionPerformed(AnAction action, AnActionEvent event) {
        if (!SystemPython.supported()) return;
        if (!action.getClass().getName().endsWith(".PyCharmNewProjectAction")
                && !"NewDirectoryProject".equals(event.getActionManager().getId(action))) return;
        var sdk = PythonDefaults.current();
        if (sdk == null) return;
        String path = sdk.getHomePath();
        if (path == null || path.isBlank()) return;
        // The wizard loads its own list asynchronously and can prefer an older registered SDK.
        // Set the initial choice once, only inside this wizard. Later user selections win.
        long limit = System.nanoTime() + 15_000_000_000L;
        Timer wait = new Timer(150, null);
        boolean[] seen = {false};
        wait.addActionListener(e -> {
            if (System.nanoTime() >= limit) { wait.stop(); return; }
            try {
                for (Window w : Window.getWindows()) {
                    if (!(w instanceof JDialog d) || !d.isShowing()) continue;
                    var dialog = DialogWrapper.findInstance(d.getRootPane());
                    if (!isWizard(dialog)) continue;
                    seen[0] = true;
                    if (choose(d.getRootPane(), path)) wait.stop();
                    return;
                }
                if (seen[0]) wait.stop();
            } catch (ProcessCanceledException cancel) {
                wait.stop();
                throw cancel;
            } catch (RuntimeException | LinkageError unavailable) {
                wait.stop();
                PythonDefaults.LOG.info("Wizard UI changed. Using the template and saved preferences.", unavailable);
            }
        });
        wait.start();
    }

    private static boolean isWizard(Object dialog) {
        if (dialog == null) return false;
        for (Class<?> type = dialog.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getSimpleName().endsWith("NewProjectDialog")) return true;
        }
        return false;
    }

    private static Object read(Object instance, String method) {
        if (instance == null) return null;
        try {
            return instance.getClass().getMethod(method).invoke(instance);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static String home(Object row) {
        if (row instanceof Sdk sdk) return sdk.getHomePath();
        Object path = read(row, "getHomePath");
        if (path == null) path = read(read(row, "getSdk"), "getHomePath");
        if (path == null) path = read(row, "getInterpreterPath");
        return path == null ? null : path.toString();
    }

    @SuppressWarnings("unchecked")
    private static boolean choose(Container parent, String path) {
        for (Component component : parent.getComponents()) {
            if (!component.isShowing()) continue;
            if (component instanceof JComboBox<?> box) {
                String name = box.getClass().getSimpleName();
                if (!name.contains("PythonInterpreter") && !name.contains("PySdk") &&
                    !name.contains("PythonSdk")) continue;
                // Respect a manual selection. Don't touch a different wizard field.
                if (box.isPopupVisible() || box.hasFocus()) return true;
                if (!box.isEnabled() || Boolean.TRUE.equals(read(box, "isBusy"))) continue;
                var state = read(read(box, "getController"), "getState");
                var selected = read(state, "getSelectedInterpreter");
                if (selected instanceof ObservableMutableProperty<?> prop &&
                    (prop.get() == null || box.getSelectedItem() != prop.get())) continue;
                for (int i = 0; i < box.getItemCount(); i++) {
                    Object item = box.getItemAt(i);
                    if (!SystemPython.same(path, home(item))) continue;
                    if (box.getSelectedItem() != item) box.setSelectedItem(item);
                    if (selected instanceof ObservableMutableProperty<?> prop && prop.get() != item)
                        ((ObservableMutableProperty<Object>) prop).set(item);
                    if (SystemPython.same(path, home(box.getSelectedItem())))
                        PythonDefaults.LOG.info("New project interpreter: " + path);
                    return true;
                }
            } else if (component instanceof Container child && choose(child, path)) return true;
        }
        return false;
    }
}
