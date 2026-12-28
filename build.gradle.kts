import groovy.json.JsonOutput
import groovy.json.JsonParserType
import groovy.json.JsonSlurper
import java.io.FilterReader
import java.io.Reader
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

plugins {
    jacoco
    id("net.minecraftforge.gradle") version "6.0.54"
    id("org.spongepowered.mixin") version "0.7.38"
    java
}

val minecraftVersion = project.property("minecraft_version") as String
val forgeVersion = project.property("forge_version") as String
val modId = project.property("mod_id") as String
val modName = project.property("mod_name") as String
val modVersion = project.property("mod_version") as String

group = project.property("mod_group") as String
version = modVersion

base {
    archivesName.set("ore-deposits-and-surface-samples")
}

repositories {
    mavenCentral()
    maven("https://maven.minecraftforge.net")
    maven("https://repo.spongepowered.org/repository/maven-public/")
    maven("https://www.cursemaven.com") { content { includeGroup("curse.maven") } }
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
    withSourcesJar()
}

mixin {
    add(sourceSets.main.get(), "ore_deposits.refmap.json")
    config("ore_deposits.mixins.json")
}

// Native review fixture is never included in the production JAR.
val exposureHarness by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().output
}
configurations[exposureHarness.implementationConfigurationName].extendsFrom(configurations.implementation.get())
configurations[exposureHarness.runtimeOnlyConfigurationName].extendsFrom(configurations.runtimeOnly.get())

val gameTestFixtures by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().output
}
configurations[gameTestFixtures.implementationConfigurationName].extendsFrom(configurations.implementation.get())
configurations[gameTestFixtures.runtimeOnlyConfigurationName].extendsFrom(configurations.runtimeOnly.get())

val sampleGameTestDirectory = layout.buildDirectory.dir("gametest/${UUID.randomUUID()}")

minecraft {
    mappings("official", minecraftVersion)

    runs {
        configureEach {
            workingDirectory(project.file("run"))
            property("forge.logging.markers", "REGISTRIES")
            property("forge.logging.console.level", "debug")
            mods {
                create(modId) {
                    source(sourceSets.main.get())
                }
            }
        }

        val baseClient = create("client") {
            property("forge.enabledGameTestNamespaces", modId)
        }

        val baseServer = create("server") {
            property("forge.enabledGameTestNamespaces", modId)
            arg("--nogui")
        }

        create("gameTestServer") {
            workingDirectory(sampleGameTestDirectory.get().asFile)
            property("forge.enabledGameTestNamespaces", modId)
            property("forge.enableGameTest", "true")
            property("forge.gameTestServer", "true")
            arg("--nogui")
            jvmArgs("-Xmx2G", "-XX:ActiveProcessorCount=2")
            mods { named(modId) { source(gameTestFixtures) } }
        }

        create("exposureServer") {
            parent(baseServer)
            workingDirectory(project.file("run-exposure/server"))
            property("ore_deposits.exposureProbe", "true")
            jvmArgs("-Xmx3G", "-XX:ActiveProcessorCount=4")
            arg("--nogui")
            mods { create("better_ore_exposure_probe") { source(exposureHarness) } }
        }
        create("exposureClient") {
            parent(baseClient)
            workingDirectory(project.file("run-exposure/client"))
            jvmArgs("-Xmx4G", "-XX:ActiveProcessorCount=4")
            args("--quickPlayMultiplayer", "127.0.0.1:25585", "--width", "1280", "--height", "900")
            mods { create("better_ore_exposure_probe") { source(exposureHarness) } }
        }
        create("data") {
            args(
                "--mod", modId,
                "--all",
                "--output", file("src/generated/resources").absolutePath,
                "--existing", file("src/main/resources").absolutePath
            )
        }
    }
}

sourceSets.main {
    resources.srcDir("src/generated/resources")
    // Definitions drive registration, not just worldgen. Keep the historical
    // art and generator fixtures out of both dev runtime and packaged resources.
    resources.exclude("**/*ironstone*", "**/*ironstone*/**", "data/forge/tags/blocks/ores/iron.json")
}

dependencies {
    minecraft("net.minecraftforge:forge:$minecraftVersion-$forgeVersion")
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
    // Only the optional client config API; the pack supplies BetterGrassify 1.4.4.
    compileOnly("curse.maven:bettergrassify-1026394:6071597")
    compileOnly("curse.maven:large-ore-deposits-318833:9919365")
    compileOnly("curse.maven:forgeendertech-244844:9919349")
    compileOnly(fg.deobf("curse.maven:emi-580555:8081375"))
    compileOnly(fg.deobf("curse.maven:excavated-variants-577411:5166315"))
    compileOnly(fg.deobf("curse.maven:dynamic-asset-generator-577096:5008421"))
    add(exposureHarness.implementationConfigurationName, fg.deobf("curse.maven:excavated-variants-577411:5166315"))
    add(exposureHarness.implementationConfigurationName, fg.deobf("curse.maven:dynamic-asset-generator-577096:5008421"))
    add(exposureHarness.runtimeOnlyConfigurationName, fg.deobf("curse.maven:unearthed-406825:7742307"))
    add(exposureHarness.implementationConfigurationName, fg.deobf("curse.maven:hyle-609850:7736352"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testImplementation("com.google.code.gson:gson:2.10.1")
}

class RetireIronstone(source: Reader) : FilterReader(StringReader(transform(source.use { it.readText() }))) {
    companion object {
        private val retiredPath = "(?:core_|deepslate_|surface_sample_|crushed_|ore_chunk_|rinsed_|small_ore_chunk_)?ironstone"
        private val resource = Regex("#?ore_deposits:$retiredPath|#ore_deposits:(?:deposit_ore_blocks|crushed_feeds|deposit_chunks|rinsed_feeds|small_ore_chunks)/ironstone")
        private val translation = Regex("(?:block|item)\\.ore_deposits\\.$retiredPath")

        private fun retired(entry: Any?): Boolean {
            val id = if (entry is Map<*, *>) entry["id"] else entry
            return id is String && (resource.matches(id) || id == "ore:ironstone")
        }

        private fun retain(value: Any?): Any? = when (value) {
            is List<*> -> value.filterNot(::retired).map(::retain)
            is Map<*, *> -> value.filterKeys { it !is String || !translation.matches(it) }.mapValues { retain(it.value) }
            else -> value
        }

        fun transform(text: String): String {
            if (!text.contains("ironstone")) return text
            // Generated `.json5` modifiers use this parser's JSON5-style comments/keys
            // subset. Write ordinary JSON, also a valid JSON5 document.
            val parsed = JsonSlurper().setType(JsonParserType.LAX).parseText(text)
            return JsonOutput.prettyPrint(JsonOutput.toJson(retain(parsed))) + "\n"
        }
    }
}

tasks.processResources {
    inputs.file(layout.projectDirectory.file("build.gradle.kts")).withPathSensitivity(PathSensitivity.NONE)
    // Filter whole values, not lines. Compact or reordered generator output is legal.
    filesMatching(listOf("data/*/tags/**/*.json", "assets/ore_deposits/lang/en_us.json",
        "defaultresources/**/non_realistic_ore_item_tags.json5")) {
        filter(RetireIronstone::class.java)
    }
    val props = mapOf(
        "modId" to modId,
        "modName" to modName,
        "modVersion" to modVersion,
        "minecraftVersion" to minecraftVersion,
        "forgeVersion" to forgeVersion
    )
    inputs.properties(props)
    filesMatching("META-INF/mods.toml") {
        expand(props)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

tasks.register("prepareExposureLaunch") {
    group = "verification"
    description = "Prepares nonshipping native probes and exports direct Java launches (no concurrent Gradle runtimes)."
    dependsOn("prepareRunExposureServer", "prepareRunExposureClient", "prepareRunServer", "prepareRunClient", "exposureHarnessClasses")
    doLast {
        for (side in listOf("Server", "Client", "StandaloneServer", "StandaloneClient")) {
            val baseSide = side.removePrefix("Standalone")
            val taskName = if (side.startsWith("Standalone")) "run$baseSide" else "runExposure$side"
            val run = tasks.named<JavaExec>(taskName).get()
            // ForgeGradle assembles JavaExec inputs only inside exec(); use its pinned token resolver
            // to export the same launch without holding a Gradle invocation open beside Minecraft.
            val generator = net.minecraftforge.gradle.common.util.runs.RunConfigGenerator::class.java
            fun resolve(name: String, vararg arguments: Any): Any {
                val method = generator.declaredMethods.single { it.name == name && it.parameterCount == arguments.size }
                method.isAccessible = true
                return requireNotNull(method.invoke(null, *arguments))
            }
            val config = (run.javaClass.getMethod("getRunConfig").invoke(run)
                as org.gradle.api.provider.Property<net.minecraftforge.gradle.common.util.RunConfig>).get()
            if (config.main == null) config.mergeParents()
            check(config.main != null) { "Missing native main for ${config.name}; parents=${config.parents.map { it.name + ":" + it.main }}; base=${minecraft.runs.getByName(baseSide.lowercase()).main}" }
            val tokens = resolve("configureTokensLazy", project, config,
                resolve("mapModClassesToGradle", project, config),
                resolve("getMinecraftArtifacts", project), resolve("getRuntimeClasspathArtifacts", project)) as Map<String, *>
            val gameArgs = (resolve("getArgsStream", config, tokens, false) as java.util.stream.Stream<*>).map { it.toString() }.toList()
            val additional = if (side.endsWith("Client")) {
                val getter = run.javaClass.getMethod("getAdditionalClientArgs")
                (getter.invoke(run) as org.gradle.api.provider.ListProperty<*>).get().map { config.replace(tokens, it.toString()) }
            } else emptyList()
            val properties = config.properties.map { (name, value) -> "-D$name=${config.replace(tokens, value)}" }
            val classpath = files(config.allSources.map { it.runtimeClasspath }).asPath
            val command = listOf(run.javaLauncher.get().executablePath.asFile.absolutePath) +
                run.allJvmArgs + config.jvmArgs.map { config.replace(tokens, it) } + additional + properties +
                listOf("-cp", classpath, config.main) + gameArgs
            val output = layout.buildDirectory.file("exposure-launch/${side.lowercase()}.json").get().asFile
            output.parentFile.mkdirs()
            output.writeText(groovy.json.JsonOutput.toJson(mapOf(
                "command" to command, "cwd" to config.workingDirectory,
                "environment" to config.environment.mapValues { config.replace(tokens, it.value) }
            )))
        }
    }
}

tasks.named<Jar>("jar") {
    destinationDirectory = layout.buildDirectory.dir("intermediates/main-jar")
    finalizedBy("reobfJar")
}

val stageRuntimeJar by tasks.registering {
    group = "build"
    description = "Stages the reobfuscated runtime jar into build/libs using the canonical release filename."
    val reobf = tasks.named<net.minecraftforge.gradle.userdev.tasks.RenameJarInPlace>("reobfJar")
    dependsOn(reobf)
    val source = reobf.flatMap { it.input }
    val output = layout.buildDirectory.file("libs/${base.archivesName.get()}-$version.jar")
    inputs.file(source)
    outputs.file(output)
    doLast {
        val sourceFile = source.get().asFile
        check(sourceFile.isFile && sourceFile.length() > 0) { "Missing reobfuscated runtime JAR: $sourceFile" }
        val target = output.get().asFile.toPath()
        Files.createDirectories(target.parent)
        val temporary = Files.createTempFile(target.parent, ".runtime-", ".jar")
        try {
            Files.copy(sourceFile.toPath(), temporary, StandardCopyOption.REPLACE_EXISTING)
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(temporary) }
    }
}

tasks.named("assemble") {
    dependsOn(stageRuntimeJar)
}

tasks.test {
    useJUnitPlatform()
    inputs.files(
        layout.projectDirectory.file("tools/ore_art_manifest.json"),
        layout.projectDirectory.file("tools/geological_worldgen.json")
    )
    finalizedBy(tasks.jacocoTestReport)
}

tasks.register("verifyFast") {
    group = "verification"
    description = "Runs deterministic unit/resource checks without Forge game tests."
    dependsOn(tasks.named("check"))
}

tasks.register<JavaExec>("renderWorldgenGallery") {
    group = "documentation"
    description = "Renders one geological worldgen review sheet per family archetype."
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.goodcontent.oredeposits.worldgen.DepositMorphologyGallery")
    args(layout.buildDirectory.dir("worldgen-gallery").get().asFile.absolutePath)
    jvmArgs("-Djava.awt.headless=true")
}

val verifyBodyArt by tasks.registering(Exec::class) {
    group = "verification"
    description = "Verify exact selected item, badge and ore pixels, host composites and master/prompt provenance."
    commandLine(providers.gradleProperty("artPython").getOrElse("python3"), "-B", "tools/ore_body_art.py", "--check")
}
val verifyItemTextures by tasks.registering { dependsOn(verifyBodyArt) }

val verifyBlockMasters by tasks.registering(Exec::class) {
    group = "verification"
    description = "Validates the complete geology-v7 standalone alpha master suite."
    commandLine(
        javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(17))
        }.get().executablePath.asFile.absolutePath,
        "tools/GenerateDepositTextures.java",
        "--validate-masters"
    )
}

val verifyExposureMasters by tasks.registering(Exec::class) {
    group = "verification"
    description = "Validates all 96 approved independent exposure masters."
    commandLine(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(17)) }
        .get().executablePath.asFile.absolutePath, "tools/GenerateDepositTextures.java", "--validate-exposure-masters")
}

val verifyExposureResources by tasks.registering(Exec::class) {
    group = "verification"
    description = "Rejects drift in native exposure blockstates and models."
    commandLine("python3", "-B", "tools/generate_exposure_models.py", "--check")
}

val verifySurfaceHosts by tasks.registering(Exec::class) {
    group = "verification"
    description = "Reject drift in surface host registrations and the ADLODS eligibility tag."
    commandLine("python3", "-B", "tools/generate_subwild_hosts.py", "--check")
}

val verifyWorldgenGenerator by tasks.registering(Exec::class) {
    group = "verification"
    description = "Tests worldgen output ownership and optional-biome selector equivalence."
    commandLine("python3", "-B", "tools/test_generate_geological_worldgen.py")
}

val verifyExposureDiagnostics by tasks.registering(Exec::class) {
    group = "verification"
    description = "Tests strict isolated-native diagnostic classification and rejection boundaries."
    commandLine("python3", "-B", "tools/test_exposure_diagnostics.py")
}

val verifyOptionalData by tasks.registering(Exec::class) {
    group = "verification"
    description = "Rejects drift in optional-mod recipe and tag guards."
    commandLine("python3", "-B", "tools/generate_phase3_resources.py", "--check-optional-data")
}

val verifyBlockTextures by tasks.registering { dependsOn(verifyBodyArt) }

tasks.matching { it.name == "runGameTestServer" }.configureEach {
    doFirst {
        val directory = sampleGameTestDirectory.get().asFile
        directory.mkdirs()
        directory.resolve("server.properties").writeText("# Isolated surface sample fixture\n")
        copy {
            from("src/gameTestFixtures/resources/gameteststructures")
            into(directory.resolve("gameteststructures"))
        }
    }
    doLast {
        val log = sampleGameTestDirectory.get().file("logs/latest.log").asFile.readText()
        check(log.contains("All 6 required tests passed") && log.contains(" 6 GAME TESTS COMPLETE")) {
            "Missing native surface-sample and geology placement completion in ${sampleGameTestDirectory.get()}"
        }
    }
}

tasks.register("verifyFull") {
    group = "verification"
    description = "Runs the full verification lane for this repo."
    dependsOn(tasks.named("verifyFast"))
    dependsOn(verifyItemTextures)
    dependsOn(verifyBlockMasters)
    dependsOn(verifyBlockTextures)
    dependsOn(verifyExposureMasters, verifyExposureResources, verifyOptionalData, verifyExposureDiagnostics, verifyWorldgenGenerator, verifySurfaceHosts)
}

jacoco {
    toolVersion = "0.8.12"
}

val coveredModelClasses = listOf(
    "com.goodcontent.oredeposits.ore.OreDefinition",
    "com.goodcontent.oredeposits.ore.OreDefinition\$VariantDefinition",
    "com.goodcontent.oredeposits.ore.OreDefinition\$TextureMode",
    "com.goodcontent.oredeposits.ore.DisabledFeaturesDefinition",
    "com.goodcontent.oredeposits.visual.ExposureField",
    "com.goodcontent.oredeposits.compat.exposure.ExcavatedExposureModels",
    "com.goodcontent.oredeposits.compat.exposure.ExposureComposite"
)
val coveredModelFiles = sourceSets.main.get().output.classesDirs.asFileTree.matching {
    include(coveredModelClasses.map { it.replace('.', '/') + ".class" })
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
    classDirectories.setFrom(coveredModelFiles)
}

val verifyCoverageInputs by tasks.registering {
    group = "verification"
    description = "Rejects missing model classes or missing JaCoCo execution data."
    dependsOn(tasks.test)
    doLast {
        val selected = tasks.jacocoTestReport.get().classDirectories.asFileTree.files
        val missing = coveredModelClasses.filter { name ->
            selected.none { it.invariantSeparatorsPath.endsWith(name.replace('.', '/') + ".class") }
        }
        check(missing.isEmpty()) { "Coverage selection is missing expected classes: $missing" }
        val execution = tasks.test.get().extensions.getByType<JacocoTaskExtension>().destinationFile
        check(execution != null && execution.isFile && execution.length() > 0) {
            "Coverage execution data is missing or empty"
        }
    }
}

tasks.jacocoTestReport { dependsOn(verifyCoverageInputs) }

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.jacocoTestReport)
    classDirectories.setFrom(tasks.jacocoTestReport.map { it.classDirectories })
    doFirst {
        val xml = tasks.jacocoTestReport.get().reports.xml.outputLocation.get().asFile
        check(xml.isFile) { "Coverage report is missing" }
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        val document = factory.newDocumentBuilder().parse(xml)
        val classes = document.getElementsByTagName("class")
        val executableClasses = (0 until classes.length).mapNotNull { index ->
            val klass = classes.item(index) as org.w3c.dom.Element
            val counters = klass.childNodes
            val executable = (0 until counters.length).any { child ->
                val counter = counters.item(child) as? org.w3c.dom.Element
                counter?.tagName == "counter" && counter.getAttribute("type") == "LINE" &&
                    counter.getAttribute("missed").toLong() + counter.getAttribute("covered").toLong() > 0
            }
            if (executable) klass.getAttribute("name").replace('/', '.') else null
        }
        check(executableClasses.containsAll(coveredModelClasses)) {
            "Coverage report is missing executable counters for ${coveredModelClasses - executableClasses.toSet()}"
        }
    }
    violationRules {
        rule {
            element = "CLASS"
            includes = coveredModelClasses
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.90".toBigDecimal()
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "0.75".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}
