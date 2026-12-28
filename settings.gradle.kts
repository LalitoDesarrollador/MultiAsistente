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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        val homeSdkProperties = java.util.Properties()
        val homeSdkFile = file("google-home-sdk.properties")
        if (homeSdkFile.isFile) homeSdkFile.inputStream().use(homeSdkProperties::load)
        val homeSdkRepository = providers.gradleProperty("googleHomeSdkRepository").orNull
            ?: homeSdkProperties.getProperty("repository")
        if (!homeSdkRepository.isNullOrBlank()) {
            exclusiveContent {
                forRepository { maven { url = uri(homeSdkRepository) } }
                filter {
                    includeModule("com.google.android.gms", "play-services-home")
                    includeModule("com.google.android.gms", "play-services-home-types")
                }
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "Gemini Assistant"
include(":core")
include(":mobile")
include(":wear")
