plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.campusguide.digitaltwin"
    compileSdk = 35

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    defaultConfig {
        applicationId = "com.campusguide.digitaltwin"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/campusAssets"))
}

val syncCampusAssets = tasks.register<Copy>("syncCampusAssets") {
    from(rootProject.file("../Digital_Twin.kml"))
    from(rootProject.file("../campus-config.json"))
    into(layout.buildDirectory.dir("generated/campusAssets"))
}

tasks.named("preBuild").configure {
    dependsOn(syncCampusAssets)
}

dependencies {
    implementation("org.maplibre.gl:android-sdk:11.5.2")
}
