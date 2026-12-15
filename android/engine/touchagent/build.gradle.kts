plugins {
    id("java-library")
}

// The JVM of Minecraft 1.8.9 runs on Java 8, so the agent must be Java 8
// bytecode regardless of the JDK that builds the app.
tasks.withType<JavaCompile>().configureEach {
    options.release.set(8)
}

tasks.jar {
    archiveBaseName.set("hcl-touch-agent")
    manifest {
        attributes(
            "Implementation-Title" to "HCL vanilla crosshair target reader",
            "Premain-Class" to "top.haicube.hcl.touchagent.TouchTargetAgent",
        )
    }
}
