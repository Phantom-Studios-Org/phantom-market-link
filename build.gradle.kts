plugins {
    id("dev.kikugie.stonecutter")
    // Two Loom variants, applied conditionally below: MC 26.x ships a
    // deobfuscated jar and uses plain fabric-loom (no remap, no mappings);
    // older versions use fabric-loom-remap, which provides the `mappings` +
    // `modImplementation` configs to remap intermediary -> Yarn. This is the
    // same split Carpet-TIS-Addition uses to span old versions through 26.x.
    // Pinned (not -SNAPSHOT) so builds are reproducible. 1.19.x is the first
    // Loom that parses MC 26.4's non-numeric LWJGL version ("3.4.3-mojang");
    // 1.17 aborted configuration with NumberFormatException on it.
    id("net.fabricmc.fabric-loom") version "1.19.7" apply false
    id("net.fabricmc.fabric-loom-remap") version "1.19.7" apply false
    java
}

// Parse the Stonecutter node: "1.21.1-fabric" -> mcVersion="1.21.1", loader="fabric".
// This mod is Fabric-only, but we keep the "-fabric" suffix so the layout mirrors
// the team's other Stonecutter mods.
val mcVersion = stonecutter.current.project.substringBeforeLast("-")

// Numeric MC version for comparisons (e.g. 1.21.4 -> 12104, 26.2 -> 260200).
val mcParts = mcVersion.split(".").map { it.toIntOrNull() ?: 0 }
val mcVersionNum = mcParts[0] * 10000 + mcParts.getOrElse(1) { 0 } * 100 + mcParts.getOrElse(2) { 0 }

// MC 26.0+ ships deobfuscated (Mojang names, no Yarn): plain fabric-loom, no
// mappings, Java 25. Everything older: fabric-loom-remap + Yarn.
val is26Plus = mcVersionNum >= 260000
apply(plugin = if (is26Plus) "net.fabricmc.fabric-loom" else "net.fabricmc.fabric-loom-remap")

// Java toolchain: 1.20.1/1.20.4 on 17, 1.20.5+ (all 1.21.x) on 21, 26.x on 25.
val javaVersion = when {
    mcVersionNum >= 260000 -> 25
    mcVersionNum >= 12005  -> 21
    else                   -> 17
}

fun prop(name: String) = property(name) as String

val modId = prop("modId")
val modName = prop("modName")
val modVersion = prop("modVersion")
val modGroup = prop("modGroup")

group = modGroup
version = "$modVersion+$mcVersion-fabric"

base {
    archivesName.set("$modId-fabric")
}

// Per-version dependency pins (see versions/<node>/gradle.properties).
val fabricLoaderVersion = prop("fabricLoaderVersion")
val fabricApiVersion = prop("fabricApiVersion")
val yarnMappings = findProperty("yarnMappings") as String? // absent on 26.x (deobfuscated, no mappings)
val litematicaVersion = prop("litematicaVersion")
val malilibVersion = prop("malilibVersion")
// Modrinth Maven resolves a coordinate by version NUMBER, which is not unique
// per project: Litematica "0.30.0" is both the 26.4 Fabric build and an old
// LiteLoader 1.12.2 .litemod, and Maven picks the latter (no .jar -> 404).
// Such a node gives the Modrinth version ID instead; the version number above
// still drives the `>=` pin in fabric.mod.json.
val litematicaArtifact = findProperty("litematicaMavenVersion") as String? ?: litematicaVersion
val malilibArtifact = findProperty("malilibMavenVersion") as String? ?: malilibVersion

repositories {
    maven("https://maven.fabricmc.net/")
    maven("https://maven.architectury.dev/")
    maven("https://masa.dy.fi/maven")
    maven("https://api.modrinth.com/maven") {
        name = "Modrinth"
        content { includeGroup("maven.modrinth") }
    }
    mavenCentral()
}

// Loom is applied in the body (apply(plugin=...)), not the plugins {} block, so
// its Kotlin DSL accessors aren't generated — reference the configs by string
// name. `implementation` is a standard java-plugin config (typed accessor is fine).
dependencies {
    "minecraft"("com.mojang:minecraft:$mcVersion")

    if (is26Plus) {
        // Deobfuscated jar: no mappings, no remap → plain `implementation`.
        implementation("net.fabricmc:fabric-loader:$fabricLoaderVersion")
        implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
        implementation("maven.modrinth:litematica:$litematicaArtifact")
        implementation("maven.modrinth:malilib:$malilibArtifact")
    } else {
        // Litematica / MaLiLib are consumed with Yarn intermediary in dev (masa
        // convention); fabric-loom-remap remaps the mod jars intermediary -> Yarn.
        "mappings"("net.fabricmc:yarn:$yarnMappings:v2")
        "modImplementation"("net.fabricmc:fabric-loader:$fabricLoaderVersion")
        "modImplementation"("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
        "modImplementation"("maven.modrinth:litematica:$litematicaArtifact")
        "modImplementation"("maven.modrinth:malilib:$malilibArtifact")
    }
}

java {
    val target = JavaVersion.toVersion(javaVersion)
    sourceCompatibility = target
    targetCompatibility = target
    toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion))
}

tasks.withType<JavaCompile> {
    options.release.set(javaVersion)
    options.encoding = "UTF-8"
}

// Upper-bound the Minecraft dependency to the next patch so a per-version jar
// (each built against ONE MC version) can't be loaded on a different MC/
// Litematica install: e.g. mcVersion "1.20.1" -> "1.20.2". Litematica/MaLiLib
// pull in their own minecraft dep, so bounding minecraft here is the real
// cross-version guard; their pins below just require the compiled API level.
val mcVersionNextPatch: String = run {
    val parts = mcVersion.split(".").toMutableList()
    val last = parts.last().toIntOrNull()
    if (last != null) { parts[parts.size - 1] = (last + 1).toString(); parts.joinToString(".") }
    else mcVersion
}

tasks.processResources {
    val props = mapOf(
        "mod_id" to modId,
        "mod_name" to modName,
        "mod_version" to version,
        "mod_description" to (project.findProperty("modDescription") ?: ""),
        "mod_author" to (project.findProperty("modAuthor") ?: ""),
        "mod_license" to (project.findProperty("modLicense") ?: ""),
        "mc_version" to mcVersion,
        "mc_version_next_patch" to mcVersionNextPatch,
        "java_version" to javaVersion,
        "fabric_loader_version" to fabricLoaderVersion,
        "litematica_version" to litematicaVersion,
        "malilib_version" to malilibVersion,
    )

    inputs.properties(props)
    // Both files carry per-version placeholders (fabric.mod.json: deps; mixins
    // json: compatibilityLevel = JAVA_17 for 1.20.x / JAVA_21 for 1.21.x, so it
    // matches the actual bytecode level of each jar instead of a hardcoded 17).
    filesMatching(listOf("fabric.mod.json", "phantom-market-link.mixins.json")) { expand(props) }
}

// Stonecutter preprocessor constants for version-gated source.
stonecutter {
    const("fabric", true)
    const("mc1204", mcVersionNum >= 12004)   // 1.20.4+
    const("mc1211", mcVersionNum >= 12101)    // 1.21.1+
    const("mc1214", mcVersionNum >= 12104)    // 1.21.4+
    // 1.21.11+: Litematica migrated File→Path (getSchematicsBaseDirectory,
    // createFromFile) and vanilla renamed GameVersion.getName()→name() and
    // Entity.getPos()→getEntityPos().
    const("mc12111", mcVersionNum >= 12111)  // 1.21.11+
    // 26.x: deobfuscated jar → vanilla uses Mojang names (Minecraft, level,
    // player.position(), BlockPos.containing, Util.getPlatform().openUri,
    // getCurrentVersion, ServerData .name/.ip, getWorldData, getUser().getName).
    const("mc26", is26Plus)
    // 26.3+: vanilla dropped Util.OS.openUri/openFile/openPath; opening a URI
    // now goes through com.mojang.blaze3d.Blaze3D.openUri (see ConfirmLinkScreen).
    const("mc263", mcVersionNum >= 260300)
    // 26.4+: MaLiLib 0.31 changed GuiBase.addButton to take an
    // IButtonActionHandler (boolean handleAction) instead of IButtonActionListener.
    const("mc264", mcVersionNum >= 260400)
}
