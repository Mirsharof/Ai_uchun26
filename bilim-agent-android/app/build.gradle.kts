plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val webAssets = layout.buildDirectory.dir("generated/webassets")

android {
    namespace = "uz.bilimagent"
    compileSdk = 35
    defaultConfig {
        applicationId = "uz.bilimagent"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    sourceSets.getByName("main").assets.srcDir(webAssets.get().asFile)
}

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
}

// Kengaytmaning tahlil, bilim bazasi va sozlamalar sahifalari ilovaga ham ko'chiriladi
val copyWeb by tasks.registering(Copy::class) {
    from("../../bilim-agent") {
        include("review.html", "knowledge.html", "options.html", "common.js", "analysis.js",
            "review.js", "knowledge.js", "options.js", "style.css",
            "restricted.js", "restricted.json")
    }
    from("src/main/web")
    into(webAssets)
    filesMatching("*.html") {
        filter { line: String ->
            line.replace("<script src=\"common.js\"></script>",
                "<script src=\"android-shim.js\"></script><script src=\"common.js\"></script>")
        }
    }
}
tasks.named("preBuild") { dependsOn(copyWeb) }
