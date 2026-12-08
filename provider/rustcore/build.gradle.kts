plugins {
    alias(libs.plugins.auralis.android.library)
}

android {
    namespace = "com.ignitrondev.auralis.provider.rustcore"
}

dependencies {
    api(projects.provider.api)
    implementation(projects.domain)
    implementation(libs.kotlinx.coroutines.core)
    implementation("net.java.dev.jna:jna:5.17.0@aar")
}
