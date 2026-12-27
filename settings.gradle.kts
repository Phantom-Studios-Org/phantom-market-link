pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/")
        maven("https://maven.architectury.dev/")
        // architectury-loom's plugin classpath pulls Forge tooling (DiffPatch, mcinjector)
        // even for Fabric-only builds, so these mavens are required at buildscript time.
        maven("https://maven.minecraftforge.net/")
        maven("https://maven.neoforged.net/releases/")
        maven("https://maven.kikugie.dev/releases")
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.10.1"
}

stonecutter {
    create(rootProject) {
        // Fabric only. PhantomMarket Link is a client-side Litematica addon.
        versions(
            listOf(
                "1.20.1",
                "1.20.4",
                "1.21.1",
                "1.21.4",
                "1.21.11",
                "26.1",
                "26.2",
                "26.3",
                "26.4",
            ).map { "$it-fabric" to it }
        )
        vcsVersion = "26.2-fabric"
    }
}
