// binary container format (.mochypck) shared between mochy and the modulestuff compiler
plugins {
    id("kotlin")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    testImplementation(libs.junit)
}

// The original archive stays in the source tree for attribution and reproducible builds.
val providerInput = layout.projectDirectory.file("vendor/mochy-essentials.mochypck")
val providerAssets = layout.buildDirectory.dir("generated/sonoraAssets")
val providerClasspath = extensions.getByType<org.gradle.api.tasks.SourceSetContainer>().getByName("main").runtimeClasspath
tasks.register<JavaExec>("prepareSonoraProviders") {
    classpath = providerClasspath
    mainClass.set("com.mochyy.mochymusic.pack.SonoraProviders")
    inputs.file(providerInput)
    outputs.dir(providerAssets)
    args(providerInput.asFile.absolutePath, providerAssets.get().asFile.absolutePath)
}
