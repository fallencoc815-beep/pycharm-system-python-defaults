# System Python Defaults

在 Windows 上双击独立的 `.py` 脚本，或用 PyCharm 创建纯 Python 项目时，默认使用系统 Python。已有项目继续使用各自的解释器。

This Windows plugin selects the system Python for standalone scripts and new PyCharm projects. It leaves existing project interpreters in place.

**[下载插件 / Download](https://github.com/fallencoc815-beep/pycharm-system-python-defaults/releases/latest)** · [从源码构建](#从源码构建)

## 安装

1. 从 Releases 下载 `system-python-defaults-3.1.0.jar`。请保留 JAR 格式。
2. 在 PyCharm 打开 **设置 → 插件 → 齿轮菜单 → 从磁盘安装插件**，选择这个 JAR 并重启。
3. 打开 **文件 → 新建项目 → 纯 Python**，等解释器列表加载完成。默认应显示 **自定义环境 → 选择现有 → Python**。

如果要通过双击打开脚本，请先在 Windows 中把 `.py` 文件关联到 PyCharm。插件不会更改文件关联。

## 解释器选择规则

- 每次启动 IDE 时，按进程继承的 `PATH` 顺序查找本地绝对路径下的 `python.exe`，跳过 WindowsApps 别名、可识别的 venv 和 Conda 环境。没有可用候选时，尝试系统或用户目录里的传统 `py.exe` 启动器。
- 插件在后台运行候选程序以读取 Python 3 的路径和版本。请确保 `PATH` 中的程序来自可信来源。插件不执行待打开的脚本，也不会安装 Python 或项目依赖。
- 插件会注册找到的解释器，并更新新项目模板和向导的默认偏好。需要隔离依赖时，可以在向导中手动选择项目 venv。
- 升级 Python 后，请先确认新解释器在 `PATH` 中排在前面，再完全退出并重启 PyCharm。插件不会自动选择版本号最大的 Python。
- 如果检测失败，插件让 PyCharm 处理解释器选择。禁用或卸载插件会停止后续同步，已保存的 IDE 默认设置仍会保留。

可在新项目中运行以下代码核对实际环境。

```python
import sys

print(sys.executable)
print(sys.version.split()[0])
print(sys.prefix != sys.base_prefix)
```

## 兼容范围

面向 Windows 和 PyCharm 2025.1 起的版本。已在 PyCharm Community 2025.1.2 上验证插件加载、单文件解释器和新项目模板。另用 IntelliJ IDEA 2026.2.3 的共享平台库完成编译和模拟控件检查。后者没有覆盖完整的 PyCharm 向导。

没有设置 IDE 版本上限。向导或平台接口变动时，插件会尝试已知的替代接口。未来版本能否沿用插件，取决于 IDE 是否迁移插件以及相关接口是否兼容。插件没有后台更新服务。

## 从源码构建

使用 Windows 上的 PowerShell 7、带有 `jbr` 目录的本地 PyCharm 安装和 JDK 21 或更高版本。编译器须支持目标 IDE 的类文件版本。以下示例中的路径请替换为本机安装目录。

```powershell
.\build.ps1 -IdeHome 'C:\Tools\PyCharm' -JdkHome 'C:\Tools\jdk-21'
```

脚本只使用本地平台库。它将 `plugin.xml` 打包至 `META-INF`，运行 `CompatibilityCheck.java`，通过后将安装包写入 `dist` 并输出 SHA-256。

## English quick start

Download the JAR from [Releases](https://github.com/fallencoc815-beep/pycharm-system-python-defaults/releases/latest). In PyCharm, go to **Settings → Plugins → ⚙ → Install Plugin from Disk**, select the JAR and restart the IDE.

The plugin probes local Python 3 executables on the IDE's Windows `PATH` in order, skipping detected virtual environments and WindowsApps aliases. It falls back to the classic Python launcher. Only use trusted directories on your `PATH`. Restart PyCharm after changing the system Python. The plugin updates new-project preferences and leaves existing projects alone. Future PyCharm releases may change the wizard or plugin API.
