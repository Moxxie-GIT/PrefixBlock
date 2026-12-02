plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

android {
    namespace = "fr.moxxie.prefixblock"
    // API 37 : exigée par core 1.19, lifecycle 2.11, navigation 2.10, Material 3 1.4+.
    // (Compose 1.13 exigerait 37.1, non géré par AGP 9.2.1 : voir libs.versions.toml.)
    compileSdk {
        version = release(37) {
            minorApiLevel = 0
        }
    }

    defaultConfig {
        applicationId = "fr.moxxie.prefixblock"
        // API 29 (Android 10) : minimum requis par RoleManager.ROLE_CALL_SCREENING.
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    // Clé de signature de la version finale : jamais dans le dépôt. Les quatre propriétés
    // `prefixblock.signing.*` viennent de ~/.gradle/gradle.properties (voir CLAUDE.md §2).
    // Sans elles, la release est produite non signée.
    val releaseSigning = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
        .associateWith { providers.gradleProperty("prefixblock.signing.$it").orNull }
        .takeIf { properties -> properties.values.all { !it.isNullOrBlank() } }
    signingConfigs {
        if (releaseSigning != null) {
            create("release") {
                storeFile = file(releaseSigning.getValue("storeFile")!!)
                storePassword = releaseSigning.getValue("storePassword")
                keyAlias = releaseSigning.getValue("keyAlias")
                keyPassword = releaseSigning.getValue("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Version de test installable à côté de la version finale (données séparées).
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // R8 : réduction, optimisation et obfuscation du code, retrait des ressources inutilisées.
            // (Le bloc `optimization {}` d'AGP 9 est encore expérimental : on garde le DSL stable.)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    bundle {
        // Les pluriels sont résolus dans la langue des textes (ui/components/AppLocale.kt) :
        // toutes les langues doivent rester dans l'installation, même distribuée en App Bundle.
        language {
            enableSplit = false
        }
    }
}

room {
    // Schémas versionnés dans le dépôt : base des futures migrations.
    schemaDirectory("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        // Futur comportement par défaut de Kotlin (KT-73255) : les annotations comme @StringRes
        // sur un paramètre de constructeur s'appliquent aussi à la propriété générée.
        freeCompilerArgs.add("-Xannotation-default-target=param-property")
    }
}

dependencies {
    implementation(project(":core:rules"))

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.core)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
