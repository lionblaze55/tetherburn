// :core is plain Kotlin for the JVM. The Android app, the Linux version and the preview tool all use it.
plugins {
    `java-library`
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjdk-release=17")   // nothing newer than phones have, whatever Java builds this
    }
}

dependencies {
    // Only the JSON tree (no code generation): saves, backups and multiplayer messages.
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    // The race tests drive whole races at full speed; show what they print.
    testLogging {
        showStandardStreams = true
        events("passed", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    // -Ptetherburn.audio=<folder> makes SoundTest write every effect and tune there as WAV files
    (findProperty("tetherburn.audio") as String?)?.let { systemProperty("tetherburn.audio", it); outputs.upToDateWhen { false } }
    // -Ptetherburn.races=<number> makes ItemsTest judge the balance of items over that many races
    (findProperty("tetherburn.races") as String?)?.let { systemProperty("tetherburn.races", it); outputs.upToDateWhen { false } }
}
