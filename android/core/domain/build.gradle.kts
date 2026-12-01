plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":core:model"))
    api(project(":core:nlp"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.serialization.json)
}

// The recurrence/Today vectors are shared with northstar/mcp's npm test.
tasks.withType<Test>().configureEach { systemProperty("domainCases", rootProject.file("../shared/domain-cases.json").absolutePath) }
