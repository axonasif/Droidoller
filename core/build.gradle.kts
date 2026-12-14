plugins { id("org.jetbrains.kotlin.jvm") }

kotlin { jvmToolchain(21) }

dependencies {
    // Use the Android org.json API on the JVM. The APK uses the platform implementation.
    val androidJson = "com.vaadin.external.google:android-json:0.0.20131108.vaadin1"
    compileOnly(androidJson)
    testImplementation(androidJson)
    testImplementation("junit:junit:4.13.2")
}

tasks.register<JavaExec>("serveFixture") {
    group = "verification"
    description = "Run a deterministic DSU controller for the standalone Python client."
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("dev.droidoller.core.ServeFixtureKt")
}
