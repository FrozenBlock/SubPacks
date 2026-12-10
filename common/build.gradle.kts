plugins {
    id("net.frozenblock.triangle.common")
    id("org.quiltmc.gradle.licenser")
    checkstyle
}

checkstyle {
    configFile = rootProject.file("checkstyle.xml")
    toolVersion = "10.20.2"
}

val mod_id: String by project
val sodium_version: String by project
val junit_version: String by project

dependencies {
    compileOnly("net.caffeinemc:sodium-fabric:$sodium_version")

    testImplementation(platform("org.junit:junit-bom:$junit_version"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Triangle only sets up mod development after evaluation.
afterEvaluate {
    neoForge {
        addModdingDependenciesTo(sourceSets.test.get())
    }
}

// Triangle turns tests off; these need no loader or running game.
tasks.compileTestJava {
    setOnlyIf { true }
}

tasks.test {
    setOnlyIf { true }
    useJUnitPlatform()
}

val githubActions: Boolean = System.getenv("GITHUB_ACTIONS") == "true"
val licenseChecks: Boolean = githubActions

tasks {
    license {
        if (licenseChecks) {
            rule(rootProject.file("codeformat/HEADER"))

            include("**/*.java")
        }
    }
}

configurations {
    create("commonJava") {
        isCanBeResolved = false
        isCanBeConsumed = true
    }
    create("commonResources") {
        isCanBeResolved = false
        isCanBeConsumed = true
    }
}

upload.maven {
    name.set("$mod_id-common")
}
