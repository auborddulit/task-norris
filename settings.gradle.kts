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
    }
}

rootProject.name = "TaskNorris"
include(":app")

// Kit graphisme commun (sous-module Git kit-graphisme-app/, voir BRANCHER-LE-KIT.md).
include(":kit-base")
project(":kit-base").projectDir = file("kit-graphisme-app/kit-base")
include(":kit-compose")
project(":kit-compose").projectDir = file("kit-graphisme-app/kit-compose")
include(":kit-code")
project(":kit-code").projectDir = file("kit-graphisme-app/kit-code")
include(":kit-nextcloud")
project(":kit-nextcloud").projectDir = file("kit-graphisme-app/kit-nextcloud")

// Couche CalDAV reprise de floret-core (voir third_party/floret-core/ORIGINE.md).
// Les noms `:dav` et `:caldav` sont ceux du projet d'origine : ses fichiers de
// compilation sont repris tels quels.
include(":dav")
project(":dav").projectDir = file("third_party/floret-core/dav")
include(":caldav")
project(":caldav").projectDir = file("third_party/floret-core/caldav")
