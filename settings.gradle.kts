pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "MovieTv"
include(
    ":app",
    ":core:domain",
    ":core:data",
    ":core:native-bridge",
    ":core:media-core",
    ":core:api-contract",
    ":core:zone-manager",
    ":core:focus-manager",
    ":core:back-manager",
    ":core:decoder-manager",
    ":core:cache"
)
