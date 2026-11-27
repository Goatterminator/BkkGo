pluginManagement {
    repositories {
        google()
        // Google által üzemeltetett Maven Central tükör (gyorsabb, kevésbé korlátozott)
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google által üzemeltetett Maven Central tükör (gyorsabb, kevésbé korlátozott)
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "BkkMenetrend"
include(":app", ":gtfs-core")
