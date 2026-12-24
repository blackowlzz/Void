import versioning.BuildConfig
import org.gradle.api.tasks.bundling.AbstractArchiveTask

plugins {
    `maven-publish`
    void.`base-conventions`
}

repositories {
    // We still call mavenLocal() conditionally at the top for non-exclusive deps (general fallback)
    if (BuildConfig.mavenLocalOverride) mavenLocal()

    // PacketEvents
    exclusive("https://maven.grim.ac/public/snapshots") {
        includeGroup("com.github.retrooper")
    }

    exclusive("https://repo.papermc.io/repository/maven-public/", { name = "papermc" }) {
        includeGroup("io.papermc.paper")
        includeGroup("net.md-5")
    }

    exclusive("https://libraries.minecraft.net", { mavenContent { releasesOnly() } }) {
        includeModule("com.mojang", "brigadier")
    }

    // ViaVersion
    exclusive("https://repo.viaversion.com", { mavenContent { releasesOnly() } }) {
        includeGroup("com.viaversion")
    }

    // Configuralize
    exclusive("https://nexus.scarsz.me/content/repositories/releases", { mavenContent { releasesOnly() } }) {
        includeGroup("github.scarsz")
    }

    // Cumulus
    exclusive("https://repo.opencollab.dev/maven-releases/", { mavenContent { releasesOnly() } }) {
        includeGroup("org.geysermc.api")
    }

    // Floodgate
    exclusive("https://repo.opencollab.dev/maven-snapshots/", { mavenContent { snapshotsOnly() } }) {
        includeGroup("org.geysermc.floodgate")
        includeGroup("org.geysermc.cumulus")
        includeModule("org.geysermc", "common")
        includeModule("org.geysermc", "geyser-parent")
    }

    mavenCentral()
}


dependencies {
    if (BuildConfig.shadePE) {
        api(libs.packetevents.api)
    } else {
        compileOnly(libs.packetevents.api)
    }
    api(libs.cloud.core)
    api(libs.cloud.processors.requirements)
    api(libs.configuralize) {
        artifact {
            classifier = "slim"
        }
        exclude(group = "org.yaml", module = "snakeyaml")
    }
    // Bump snakeyaml (transitive dep of configuralize) 1.29 -> 2.2+ for geyser-fabric
    api(libs.snakeyaml)
    api(libs.fastutil)
    api(libs.adventure.text.minimessage)
    api(libs.jetbrains.annotations)
    api(libs.hikaricp)
    api(libs.disruptor)
    api(libs.mongodb.driver.sync)
    api(libs.jedis)
    compileOnly(libs.paper.api)


    compileOnly(libs.geyser.base.api) {
        isTransitive = false // messes with guava otherwise
    }

    compileOnly(libs.floodgate.api) { isTransitive = false }
    compileOnly(libs.viaversion)
    compileOnly(libs.viabackwards)
    compileOnly(libs.netty)
    testImplementation(testlibs.junitJupiter)
    testImplementation("com.github.retrooper:packetevents-netty-common:${libs.versions.packetevents.get()}")
    testRuntimeOnly(testlibs.junitPlatformLauncher)
    testRuntimeOnly(libs.viaversion)
    testImplementation(libs.netty)
    testRuntimeOnly(libs.paper.api)
    testRuntimeOnly(libs.packetevents.spigot)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

publishing.publications.create<MavenPublication>("maven") {
    artifact(tasks.named<AbstractArchiveTask>("jar"))
}
