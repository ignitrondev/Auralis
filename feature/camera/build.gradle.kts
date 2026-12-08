plugins {
    alias(libs.plugins.auralis.android.feature)
}

android {
    namespace = "com.ignitrondev.auralis.feature.camera"
}

dependencies {
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.segmentation.selfie)
    implementation(libs.litert)
    implementation(libs.litert.gpu)
    implementation(libs.coil.compose)
}
