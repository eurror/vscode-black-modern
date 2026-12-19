import org.jetbrains.intellij.platform.gradle.extensions.intellijPlatform

rootProject.name = "vscode-black-modern"

plugins {
    id("org.jetbrains.intellij.platform.settings") version "2.20.1"
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
        intellijPlatform {
            defaultRepositories()
        }
    }
}
