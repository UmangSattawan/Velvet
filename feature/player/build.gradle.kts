plugins {
    alias(libs.plugins.auralis.android.feature)
}

android {
    namespace = "com.ignitrondev.umangsattawan.feature.player"
}

dependencies {
    implementation(projects.core.share)
}
