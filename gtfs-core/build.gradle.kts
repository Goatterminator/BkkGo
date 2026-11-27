plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test { useJUnitPlatform() }

// Compiles an official BKK GTFS zip into the compact offline timetable that ships in the APK.
// Usage: ./gradlew :gtfs-core:compileTimetable -Pgtfs=/path/budapest_gtfs.zip
tasks.register<JavaExec>("compileTimetable") {
    group = "bkk"
    description = "GTFS zip -> app/src/main/assets/timetable.bin"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("hu.bkkmenetrend.core.CompileTimetableKt")
    maxHeapSize = "3g"
    val gtfs = (project.findProperty("gtfs") as String?) ?: "build/budapest_gtfs.zip"
    args(file(gtfs).absolutePath, rootProject.file("app/src/main/assets/timetable.bin").absolutePath)
}
