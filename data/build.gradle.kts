plugins {
    alias(libs.plugins.auralis.android.library)
    alias(libs.plugins.auralis.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.ignitrondev.umangsattawan.data"
}

dependencies {
    api(projects.domain)
    implementation(projects.provider.api)
    implementation(projects.core.database)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.kotlinx.coroutines.test)
}
