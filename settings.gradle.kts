pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // AdMob mediation (2026-11-26): two partner SDKs are not on
        // Maven Central — Pangle's PAG SDK lives only in ByteDance's
        // repo and Mintegral's SDK only in Mintegral's repo. The
        // adapters themselves come from google() as usual.
        maven { url = uri("https://artifact.bytedance.com/repository/pangle") }
        maven { url = uri("https://dl-maven-android.mintegral.com/repository/mbridge_android_sdk_oversea") }
    }
}
rootProject.name = "RussiaRadio"
include(":app")
