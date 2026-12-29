// Tetherburn's Gradle modules:
//   :core     the game itself in plain Kotlin: driving, rivals, courses, renderer, sound, saves.
//             No Android code, so it builds and tests on any computer.
//   :app      the Android app: game view, touch controls, sound output, updater.
//   :pc       the Linux version: window, keyboard and controller, sound output, updater.
//   :desktop  a preview tool that draws scenes to PNG files on a computer (docs/Desktop-preview.md).
// :app and :pc also build the code in shared/ (screens, race loop, networking), each against its
// own Compose.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "Tetherburn"
include(":core", ":desktop", ":app", ":pc")
