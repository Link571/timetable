plugins {
    alias(libs.plugins.android.application)
}

val packageProjectDocuments by tasks.registering(Sync::class) {
    from(rootProject.file("LICENSE"), rootProject.file("PRIVACY.md"))
    into(layout.buildDirectory.dir("generated/projectDocuments"))
}

val exampleArchive by tasks.registering(Sync::class) {
    from(rootProject.file("docs/example-semester.json"))
    from("schemas/io.github.link571.timetable.data.database.AppDatabase/2.json") {
        rename { "room-v2.json" }
    }
    into(layout.buildDirectory.dir("generated/archiveFixture"))
}

tasks.named("preBuild") {
    dependsOn(packageProjectDocuments, exampleArchive)
}

android {
    namespace = "io.github.link571.timetable"
    compileSdk = 35
    sourceSets["androidTest"].assets.srcDir(layout.buildDirectory.dir("generated/archiveFixture"))

    defaultConfig {
        manifestPlaceholders["appTitle"] = "@string/app_name"
        applicationId = "io.github.link571.timetable"
        minSdk = 24
        targetSdk = 35
        versionCode = 13
        versionName = "v2.4.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        javaCompileOptions {
            annotationProcessorOptions {
                arguments += mapOf("room.schemaLocation" to "$projectDir/schemas")
            }
        }
    }

    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/projectDocuments"))
    sourceSets.getByName("androidTest").assets.srcDir("../docs/screenshots")

    // Opt in only for distribution builds so normal Run and device tests keep a single APK.
    if (providers.gradleProperty("splitApks").orNull == "true") {
        splits {
            abi {
                isEnable = true
                reset()
                include("arm64-v8a")
                isUniversalApk = true
            }
        }
    }

    buildTypes {
        debug {
            if (providers.gradleProperty("previewApp").isPresent) {
                applicationIdSuffix = ".preview"
                manifestPlaceholders["appTitle"] = "课程表预览"
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {

    implementation(libs.mlkit.chinese)
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.constraintlayout)
    implementation(libs.lifecycle.livedata.ktx)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.fragment)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
