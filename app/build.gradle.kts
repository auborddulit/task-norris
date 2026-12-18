import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Clé de debug fixe, fournie par la CI (secret DEBUG_KEYSTORE_BASE64), pour que
// chaque APK de debug s'installe par-dessus le précédent. Sans elle, Gradle
// utilise la clé de debug locale habituelle.
val ciDebugKeystore = providers.environmentVariable("TN_DEBUG_KEYSTORE").orNull
    ?.let { file(it) }
    ?.takeIf { it.isFile }

// Clé de release, fournie par le workflow de release (secrets RELEASE_KEYSTORE_BASE64
// et RELEASE_KEYSTORE_PASSWORD). Elle ne doit jamais changer : sans la même clé,
// une mise à jour ne s'installe pas par-dessus la version précédente. Sans elle,
// l'APK de release n'est pas signé.
val releaseKeystore = providers.environmentVariable("TN_RELEASE_KEYSTORE").orNull
    ?.let { file(it) }
    ?.takeIf { it.isFile }

// Version commune à toutes les apps (guide du kit, § 13) : X.Y décidé ici, N = numéro de fabrication.
val numeroFabrication = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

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
        versionCode = numeroFabrication
        versionName = "0.3.$numeroFabrication"
    }

    signingConfigs {
        if (ciDebugKeystore != null) {
            create("ciDebug") {
                storeFile = ciDebugKeystore
                storePassword = providers.environmentVariable("TN_DEBUG_KEYSTORE_PASSWORD").getOrElse("android")
                keyAlias = providers.environmentVariable("TN_DEBUG_KEY_ALIAS").getOrElse("androiddebugkey")
                keyPassword = providers.environmentVariable("TN_DEBUG_KEY_PASSWORD").getOrElse("android")
            }
        }
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                // Un magasin PKCS12 n'a qu'un mot de passe, pour le magasin et pour la clé.
                storePassword = providers.environmentVariable("TN_RELEASE_KEYSTORE_PASSWORD").get()
                keyPassword = providers.environmentVariable("TN_RELEASE_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("TN_RELEASE_KEY_ALIAS").getOrElse("task-norris")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            if (ciDebugKeystore != null) {
                signingConfig = signingConfigs.getByName("ciDebug")
            }
        }
        release {
            if (releaseKeystore != null) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        generateLocaleConfig = true
        // Seules langues de l'appli : on écarte les traductions des bibliothèques.
        localeFilters += listOf("en", "fr")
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
    // Mode « Passer par Agendula » : lire et écrire ses tâches (version normale et « offline »).
    "de.jeanlucmakiola.agendula.permission.READ_TASKS",
    "de.jeanlucmakiola.agendula.permission.WRITE_TASKS",
    "de.jeanlucmakiola.agendula.offline.permission.READ_TASKS",
    "de.jeanlucmakiola.agendula.offline.permission.WRITE_TASKS",
    // Synchro intégrée : parler au serveur CalDAV que l'utilisateur configure.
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

// Le CHANGELOG du dépôt est copié dans les assets de l'APK, pour l'écran « Quoi de neuf ».
abstract class CopyChangelogTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val changelog: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val target = outputDir.get().asFile
        target.mkdirs()
        changelog.get().asFile.copyTo(target.resolve("CHANGELOG.md"), overwrite = true)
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

        val changelogTask = tasks.register<CopyChangelogTask>("copy${name}Changelog") {
            changelog.set(rootProject.layout.projectDirectory.file("CHANGELOG.md"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(changelogTask, CopyChangelogTask::outputDir)
    }
}
