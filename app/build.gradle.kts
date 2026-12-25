plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Version façon commune (guide du kit, § 13) : X.Y décidé ici, N = numéro de fabrication GitHub.
val numeroFabrication = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// Clé de signature : fournie seulement par les secrets GitHub, sur la branche principale.
// Sans elle, l'APK de release n'est pas signé et rien n'est publié.
val fichierCle: String? = System.getenv("KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "io.github.auborddulit.johnmcclean"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.github.auborddulit.johnmcclean"
        minSdk = 29
        targetSdk = 37
        versionCode = numeroFabrication
        versionName = "0.1.$numeroFabrication"
    }

    signingConfigs {
        if (fichierCle != null) {
            create("vraieCle") {
                storeFile = file(fichierCle)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (fichierCle != null) signingConfig = signingConfigs.getByName("vraieCle")
        }
        debug {
            // L'app d'essai s'installe à côté de la vraie, sans jamais la remplacer.
            applicationIdSuffix = ".essai"
            versionNameSuffix = "-essai"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    dependenciesInfo {
        // Pas de bloc de dépendances chiffré par Google (exigence F-Droid).
        includeInApk = false
        includeInBundle = false
    }
    lint {
        // Un texte sans traduction, ou une vraie erreur, arrête la fabrication.
        abortOnError = true
        error += "MissingTranslation"
        // Les versions des bibliothèques sont choisies à la main.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":kit-compose"))

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")

    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
