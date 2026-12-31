import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Fabrication commune du kit graphisme : version X.Y.N, signature, journal « Quoi de neuf », contrôle des
// traductions, Java 17, prête pour F-Droid (BRANCHER-LE-KIT.md, § 4).
apply(from = rootProject.file("kit-graphisme-app/gradle/commun/app.gradle"))

android {
    namespace = "io.github.auborddulit.tasknorris"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.github.auborddulit.tasknorris"
        minSdk = 29
        targetSdk = 37
        versionName = "0.4" // X.Y : le numéro de fabrication s'ajoute tout seul
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    androidResources {
        generateLocaleConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        abortOnError = true
        checkDependencies = true
        // Les mises à jour de dépendances sont suivies par Dependabot.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
    }
}

dependencies {
    implementation(project(":kit-compose"))
    // Connexion à Nextcloud par le navigateur (kit graphisme, guide § 10).
    implementation(project(":kit-code"))
    implementation(project(":kit-nextcloud"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.reorderable)
    // Synchro intégrée : couche CalDAV reprise de floret-core (third_party/),
    // et WorkManager pour synchroniser en arrière-plan dès que le réseau revient.
    implementation(project(":caldav"))
    implementation(libs.androidx.work.runtime)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.androidx.work.testing)
    // Faux serveur CalDAV local pour les tests de synchro : rien ne sort sur Internet.
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.truth)
    // Affiche les écrans dans les tests, pour attraper un plantage à l'affichage.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
}

// Garde-fou : la liste complète des permissions que l'APK a le droit de demander.
// La compilation échoue si le manifeste fusionné en contient une autre, par
// exemple parce qu'une dépendance en ajoute une. Pour en permettre une nouvelle,
// il faut l'écrire ici, avec sa raison.
val allowedPermissions = listOf(
    // Synchro : parler au serveur CalDAV que l'utilisateur configure.
    "android.permission.INTERNET",
    // WorkManager (synchro en arrière-plan) : attendre le réseau, finir une synchro
    // écran éteint, reprendre le planning après un redémarrage du téléphone.
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.WAKE_LOCK",
    "android.permission.RECEIVE_BOOT_COMPLETED",
    // AndroidX : permission interne à l'appli, sans effet hors d'elle.
    "\${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
)

abstract class CheckAllowedPermissionsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:Input
    abstract val allowed: SetProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val text = mergedManifest.get().asFile.readText()
        val declared = Regex("""<uses-permission(?:-sdk-23)?\b[^>]*?android:name="([^"]+)"""")
            .findAll(text)
            .map { it.groupValues[1] }
            .toSortedSet()
        val unexpected = declared - allowed.get()
        if (unexpected.isNotEmpty()) {
            throw GradleException(
                "Permission non prévue dans le manifeste fusionné : ${unexpected.joinToString()}. " +
                    "Les permissions permises sont listées dans app/build.gradle.kts (allowedPermissions).",
            )
        }
        report.get().asFile.writeText(declared.joinToString("\n", postfix = "\n"))
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val checkTask = tasks.register<CheckAllowedPermissionsTask>("check${name}Permissions") {
            mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            allowed.set(
                variant.applicationId.map { id -> allowedPermissions.map { it.replace("\${applicationId}", id) }.toSet() },
            )
            report.set(layout.buildDirectory.file("reports/permissions/${variant.name}.txt"))
        }
        tasks.matching { it.name == "assemble$name" }.configureEach { dependsOn(checkTask) }
    }
}
