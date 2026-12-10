plugins {
    id("net.frozenblock.triangle.fabric")
    id("org.quiltmc.gradle.licenser")
    checkstyle
}

checkstyle {
    configFile = rootProject.file("checkstyle.xml")
    toolVersion = "10.20.2"
}

val mod_id: String by project
val mod_version: String by project
val subproject_prefix: String by project
val minecraft_version: String by project
val maven_group: String by project
val archives_base_name: String by project

val sodium_version: String by project
val modmenu_version: String by project
val run_sodium: String by project
val shouldRunSodium = run_sodium == "true"

group = maven_group

fabric {
    dependOn(project(":$subproject_prefix-common"))
    accessWidener(project(":$subproject_prefix-common"))
    dataGen {
        owner = project(":$subproject_prefix-common")
        splitSourceSet("datagen")
    }
}

loom {
    enableTransitiveAccessWideners = true
    interfaceInjection {
        enableDependencyInterfaceInjection = true
    }
}

repositories {
    maven("https://maven.terraformersmc.com") {
        content {
            includeGroup("com.terraformersmc")
        }
    }
    flatDir {
        dirs("libs")
    }
}

dependencies {
    // Sodium
    if (shouldRunSodium)
        implementation("net.caffeinemc:sodium-fabric:$sodium_version")
    else
        compileOnly("net.caffeinemc:sodium-fabric:$sodium_version")

    // Mod Menu
    compileOnly("com.terraformersmc:modmenu:$modmenu_version") {
        isTransitive = false
    }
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

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

val sourcesJar: Jar by tasks
val javadocJar: Jar by tasks

artifacts {
    archives(sourcesJar)
    archives(javadocJar)
}



upload {
    curseforge {
        dependencies {
            required("fabric-api")
        }
    }

    modrinth {
        dependencies {
            required("fabric-api")
        }
    }
}
