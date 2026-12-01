plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":core:model"))
    testImplementation(libs.junit)
}

dependencies {
    testImplementation(libs.kotlinx.serialization.json)
}

// The shared vectors live outside the module.
tasks.withType<Test>().configureEach { systemProperty("nlpCases", rootProject.file("../shared/nlp-cases.json").absolutePath) }
