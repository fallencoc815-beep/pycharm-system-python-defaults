package local.singlefile;

import java.lang.reflect.Method;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/** Exercise the installed JAR with only the platform present (no Python plugin). */
public final class CompatibilityCheck {
    public record Row(String path) {
        public String getInterpreterPath() { return path; }
    }
    public static final class PythonInterpreterSelector extends JComboBox<Row> {
        private final boolean shown;
        PythonInterpreterSelector(boolean shown) {
            super(new Row[]{new Row("C:/previous/python.exe"), new Row("D:/current/python.exe")});
            this.shown = shown;
        }
        @Override public boolean isShowing() { return shown; }
    }

    public static void main(String[] args) throws Exception {
        Class.forName("local.singlefile.SingleFilePython", false, CompatibilityCheck.class.getClassLoader());
        Class.forName("local.singlefile.PythonDefaults", false, CompatibilityCheck.class.getClassLoader());
        Method choose = NewPythonProject.class.getDeclaredMethod("choose", java.awt.Container.class, String.class);
        choose.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> {
            try {
                var panel = new JPanel();
                var hidden = new PythonInterpreterSelector(false);
                var visible = new PythonInterpreterSelector(true);
                var disabled = new PythonInterpreterSelector(true);
                disabled.setEnabled(false);
                panel.add(hidden);
                panel.add(disabled);
                panel.add(visible);
                if ((boolean)choose.invoke(null, panel, "D:/absent/python.exe") || visible.getSelectedIndex() != 0)
                    throw new AssertionError("Changed a selection without a path match");
                if (!(boolean)choose.invoke(null, panel, "d:\\current\\python.exe") ||
                    visible.getSelectedIndex() != 1 || hidden.getSelectedIndex() != 0 ||
                    disabled.getSelectedIndex() != 0)
                    throw new AssertionError("Wizard fallback failed");
                if (!SystemPython.same("C:\\TOOLS\\Python.exe", "c:/tools/python.exe") ||
                    SystemPython.same("C:/python.exe", "C:/venv/python.exe"))
                    throw new AssertionError("Windows path comparison failed");
                System.out.println("PASS: path comparison, alternate API, missing SDK, hidden and disabled selectors");
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
    }
}
