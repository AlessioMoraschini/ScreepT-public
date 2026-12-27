# ScreepT-public

Common libraries, plugins and build parents of **[ScreepT](https://github.com/AlessioMoraschini/ScreepT_Repository)**, a free, portable desktop toolbox (text editor, crypter, huge-log viewer, Image Studio, quick notes, plugins) written in Java 8.

This repository does not run on its own: the application and its main modules are in [ScreepT_Repository](https://github.com/AlessioMoraschini/ScreepT_Repository), which also holds the full developer guide (requirements, build, conventions, contributing). Download the application from [am-design-development.com](https://www.am-design-development.com/ScreepT/Release/ScreepT_Download.html).

## Workspace

The two repositories must sit side by side in the same folder (no spaces in the path); the build writes to `ScreepT_Build` next to them:

```
Root_DIR
├── ScreepT_Repository   <- application: ScreepT, GuiTextEditorCommons, NetworkCommons, ScreepT_Crypter, ScreepT_Launcher
├── ScreepT-public       <- this repo
└── ScreepT_Build        <- created by the build (not a git repo)
```

```
git clone https://github.com/AlessioMoraschini/ScreepT_Repository.git
git clone https://github.com/AlessioMoraschini/ScreepT-public.git
```

## Modules

| Module | Purpose |
|--------|---------|
| `CommonParentGlobal` | Parent pom: dependency versions, plugins, and the application version (`screept.version`) |
| `ScreepT_Parent` | Build reactor of the whole application (both repositories) |
| `PluginsParent` | Build reactor of the external plugins |
| `VariousCommonsLight` | Base utilities without GUI dependencies: files, strings, conversions, FTP, language packs (`i18n/<lang>.properties`, English is the master) |
| `GuiCommons` | Swing components: ScreepT Dark look and feel (FlatLaf), options panels, Image Studio, terminal, native file dialogs, password tools |
| `Initializer_Configs` | Reading and writing of the `.ini` configuration |
| `OsCommons` | Operating system and JVM helpers (system info, Java lookup, Windows and Linux specifics) |
| `GeneralResources` | Shared resource files packaged with the application |
| `HardwareCommons` | Hardware and disk information |
| `UpdaterModule` | In-app updater: manifests, hashes, download and install of updates and plugins |
| `ExternalPluginInterface` | Interface the external plugins implement |
| `CodeComparator`, `MarkdownViewer`, `Hacks_Project` | External plugins, installed from the app |
| `MultimediaConversion` | PDF viewing and editing (ICEpdf), text from images, interface of the speech engine |
| `SpeechPlugin` | Reading aloud and dictation, all on the PC (sherpa-onnx, Piper voices, Whisper, eSpeak NG) |
| `UltimateCalculator` | Calculator (based on Minhas Kamal's Ultimate Calculator, see its README) |
| `AM_Rkanoid` | Puppynoid, the built-in game |
| `ValidationFwk` | Input validation |
| `TestUtils` | Shared test helpers |

## Build and tests

JDK **8** and Maven **3.8.x** (3.9 does not work with the antrun plugin). From `ScreepT_Parent`:

```bat
set MAVEN_OPTS=-Dfile.encoding=UTF-8
mvn clean install -Dskip=true -Dproject.build.sourceEncoding=UTF-8
```

This builds both repositories and runs the whole test suite (about 2,900 JUnit 4 tests, about 8 minutes; some open real windows, so they need a desktop session). Add `-DskipTests` for a quick build, `-P defaultAndEmbeddedPlugins` to also build the embedded plugins. Test tiers for quick and scheduled runs: [TESTING.md](TESTING.md). Details and conventions: [developer guide](https://github.com/AlessioMoraschini/ScreepT_Repository#for-developers).

## License

[Apache License 2.0](LICENSE), attributions in [`NOTICE`](NOTICE). Third-party libraries and the modules derived from other projects keep their own licenses. The name "ScreepT" and its logo are not covered by the license.

## Author

Alessio Moraschini, AM-Design-Development: [am-design-development.com](https://www.am-design-development.com)
