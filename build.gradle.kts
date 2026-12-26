plugins {
    kotlin("jvm") version "2.5.0"
    id("net.fabricmc.fabric-loom") version "1.20.2"
}

group = "net.mx1d"
version = "1.0.0"

loom {
    accessWidenerPath = file("src/main/resources/super_inventory.classtweaker")
    splitEnvironmentSourceSets()

    mods {
        register("super_inventory") {
            sourceSet("main")
            sourceSet("client")
        }
    }
}

fabricApi {
    configureTests {
        createSourceSet = true
        modId = "super_inventory_test"
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    implementation("net.fabricmc:fabric-language-kotlin:${property("kotlin_loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_version")}")
}

kotlin {
    jvmToolchain(25)
}

java {
    withSourcesJar()
}

tasks.processResources {
    val props = mapOf("version" to version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("fabric.mod.json") {
        expand(props)
    }
}

tasks.jar {
    from("LICENSE") {
        rename { "${it}_Super_Inventory" }
    }
}
