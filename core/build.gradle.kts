import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    testImplementation(kotlin("test"))
}

application {
    mainClass.set("io.github.tra1c0.groupcounter.core.cli.MainKt")
}

tasks.test {
    useJUnitPlatform()
    // Integration tests read the unpacked research kit if tools/kit.sh has run.
    systemProperty("groupcounter.kit", rootProject.layout.buildDirectory.dir("kit/GroupCounter-Research-Kit").get().asFile.absolutePath)
}
