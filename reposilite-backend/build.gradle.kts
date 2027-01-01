/*
 * Copyright (c) 2023 dzikoysk
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

//import io.gitlab.arturbosch.detekt.Detekt
//import io.gitlab.arturbosch.detekt.DetektCreateBaselineTask
import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import com.github.jk1.license.filter.LicenseBundleNormalizer
import com.github.jk1.license.render.InventoryHtmlReportRenderer
import com.github.jk1.license.render.ReportRenderer
import com.github.jk1.license.render.JsonReportRenderer
import ingot.plugin.CheckPluginApiClosureTask
import ingot.plugin.EmbeddedPluginJars
import ingot.plugin.IngotBaselineRepository
import ingot.plugin.IngotInternalClassesTask
import ingot.plugin.IngotPluginApiReportTask
import ingot.plugin.PluginApiAllowlist
import me.champeau.gradle.japicmp.JapicmpTask
import org.apache.tools.ant.filters.ReplaceTokens
import org.cyclonedx.Version
import org.cyclonedx.gradle.CyclonedxDirectTask
import org.cyclonedx.model.Component
import org.gradle.api.GradleException
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.jetbrains.kotlin.gradle.tasks.KaptGenerateStubs

plugins {
    jacoco
    kotlin("jvm")
    kotlin("kapt")
    `java-test-fixtures`
    id("com.coditory.integration-test") version "2.2.5"
    id("com.gradleup.shadow") version "9.4.2"
    id("com.github.jk1.dependency-license-report") version "3.1.4"
    // CycloneDX SBOM of the standalone jar, see cyclonedxDirectBom below. Pinned here, Renovate proposes the updates.
    id("org.cyclonedx.bom") version "3.5.1"
    // Binary comparison of the plugin API with Reposilite 3.5.28, see pluginApiReport below. Released 2025-02-14.
    id("me.champeau.gradle.japicmp") version "0.4.6"
//    id("io.gitlab.arturbosch.detekt").version("1.22.0")
}

application {
    mainClass.set("com.reposilite.ReposiliteLauncherKt")
}

dependencies {
    implementation(project(":reposilite-frontend"))

    // Transitive dependencies that ship in the fat jar and reach the network, pinned to
    // versions without known advisories. Neither is declared directly: netty arrives with
    // the AWS SDK's netty-nio-client and jetty with javalin-ssl, so a platform is the only
    // way to raise them without waiting for those projects to bump.
    //
    // Both stay on the line their consumers expect. netty 4.2.x and jetty 12.1.x are not
    // interchangeable with what the AWS SDK and Javalin compile against.
    implementation(platform("io.netty:netty-bom:4.1.137.Final"))
    implementation(platform("org.eclipse.jetty:jetty-bom:12.1.12"))

    // Transitive libraries with no direct declaration. A constraint raises them to the first
    // release that fixes the advisory without waiting for the projects that pull them in.
    constraints {
        implementation("org.bouncycastle:bcprov-jdk18on:1.85") {
            because("CVE-2026-8763 and CVE-2026-13506 are fixed in 1.85")
        }
        implementation("org.bouncycastle:bcpkix-jdk18on:1.85") {
            because("it has to match bcprov-jdk18on; the modules are released together and mixing versions is unsupported")
        }
        implementation("org.bouncycastle:bcutil-jdk18on:1.85") {
            because("it has to match bcprov-jdk18on; the modules are released together and mixing versions is unsupported")
        }
        implementation("org.bouncycastle:bcpg-jdk18on:1.85") {
            because("it has to match bcprov-jdk18on; the modules are released together and mixing versions is unsupported")
        }
        implementation("org.apache.httpcomponents.core5:httpcore5:5.4.3") {
            because("CVE-2026-54399 is fixed in 5.4.3")
        }
        implementation("org.apache.httpcomponents.core5:httpcore5-h2:5.4.3") {
            because("CVE-2026-54428 is reported against httpcore5-h2 5.4 and is no longer reported at 5.4.3")
        }
        implementation("org.apache.httpcomponents.client5:httpclient5:5.6.4") {
            because("CVE-2026-64607 is fixed in 5.6.3 and CVE-2026-71290 in 5.6.4")
        }
    }

//    val detekt = "1.23.5"
//    detektPlugins("io.gitlab.arturbosch.detekt:detekt-formatting:$detekt")

    val kotlin = "2.4.0"
    implementation("org.jetbrains.kotlin:kotlin-reflect:$kotlin")
    implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8:$kotlin")

    val javalin = "7.2.2"
    api("io.javalin:javalin:$javalin") {
        exclude(group = "org.eclipse.jetty", module = "jetty-server")
        exclude(group = "org.eclipse.jetty", module = "jetty-http")
    }
    api("io.javalin.community.ssl:javalin-ssl:$javalin")

    val javalinOpenApi = "7.2.2"
    api("io.javalin.community.openapi:javalin-openapi-plugin:$javalinOpenApi")
    kapt("io.javalin.community.openapi:openapi-annotation-processor:$javalinOpenApi")

    val javalinRouting = "7.2.2"
    api("io.javalin.community.routing:routing-dsl:$javalinRouting")

    val bcrypt = "0.10.2"
    implementation("at.favre.lib:bcrypt:$bcrypt")

    // Argon2id for local login passwords. Declared explicitly although bcrypt already brings the same version in: the
    // login code calls it directly, so it must not depend on a transitive version that another library could change.
    val bouncyCastle = "1.84"
    implementation("org.bouncycastle:bcprov-jdk18on:$bouncyCastle")
    // OpenPGP support for the signature check of plugin jars from the plugin store. It is released with bcprov, see the constraints.
    implementation("org.bouncycastle:bcpg-jdk18on:$bouncyCastle")

    // JWT for browser sessions (HS256 only). Verification pins the algorithm, so an unsigned token is never accepted.
    val nimbus = "10.9.1"
    implementation("com.nimbusds:nimbus-jose-jwt:$nimbus")

    // WebAuthn verification of passkeys (Apache-2.0). Used for the registration and assertion ceremonies only; it is
    // chosen over Yubico's java-webauthn-server because its licence is the same as Ingot's.
    val webauthn4j = "0.32.0.RELEASE"
    implementation("com.webauthn4j:webauthn4j-core:$webauthn4j")

    val expressible = "1.3.6"
    api("org.panda-lang:expressible:$expressible")
    api("org.panda-lang:expressible-kt:$expressible")
    testImplementation("org.panda-lang:expressible-junit:$expressible")

    val cdn = "1.14.9"
    api("net.dzikoysk:cdn:$cdn")
    api("net.dzikoysk:cdn-kt:$cdn")

    val picocli = "4.7.7"
    kapt("info.picocli:picocli-codegen:$picocli")
    api("info.picocli:picocli:$picocli")

    val awssdk = "2.46.3"
    implementation(platform("software.amazon.awssdk:bom:$awssdk"))
    implementation("software.amazon.awssdk:s3:$awssdk")
    // STS is needed so it Web Identity Tokens can be used
    // See https://docs.aws.amazon.com/eks/latest/userguide/iam-roles-for-service-accounts-minimum-sdk.html
    implementation("software.amazon.awssdk:sts:$awssdk")

    val awsSdkV1 = "1.12.797"
    testImplementation("com.amazonaws:aws-java-sdk-s3:$awsSdkV1")

    implementation("com.github.ben-manes.caffeine:caffeine:3.2.4")

    val exposed = "1.3.0"
    api("org.jetbrains.exposed:exposed-core:$exposed")
    api("org.jetbrains.exposed:exposed-dao:$exposed")
    api("org.jetbrains.exposed:exposed-jdbc:$exposed")
    api("org.jetbrains.exposed:exposed-java-time:$exposed")

    // Drivers
    implementation("com.zaxxer:HikariCP:7.0.2")
    implementation("org.xerial:sqlite-jdbc:3.53.2.1")
    implementation("org.mariadb.jdbc:mariadb-java-client:3.5.11")
    implementation("org.postgresql:postgresql:42.7.13")
    implementation("com.h2database:h2:2.3.232")
    implementation("com.mysql:mysql-connector-j:9.7.0") {
        exclude(group = "com.google.protobuf", module = "protobuf-java")
    }
    implementation("com.google.protobuf:protobuf-java:4.35.0")

    // Redis and Valkey transport of the optional cluster bus (MIT). Only plain PUBLISH and SUBSCRIBE are used, so the
    // server needs no module. Pinned to a release at least two weeks old, as the Renovate policy requires.
    val jedis = "8.0.2"
    implementation("redis.clients:jedis:$jedis") {
        // Jedis uses org.json only for its JSON module, which the transport never calls. The library is declared
        // Public Domain, a licence this build does not allow, so it stays out of the bundle.
        exclude(group = "org.json", module = "json")
    }

    // ComparableVersion orders versions the way Maven does (qualifiers, RC, SNAPSHOT, numeric segments). Apache-2.0.
    // Its only runtime dependency is plexus-utils; a hand-written ordering gets these rules subtly wrong.
    val mavenArtifact = "3.9.16"
    implementation("org.apache.maven:maven-artifact:$mavenArtifact")

    val jackson = "2.21.7"
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:$jackson")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:$jackson")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-xml:$jackson")

    // Pinned at 4.x: jsonschema-generator 5.x requires Jackson 3.x (full tools.jackson.* package rename); we're on Jackson 2.21.x.
    val jsonSchema = "4.38.0"
    implementation("com.github.victools:jsonschema-generator:$jsonSchema")

    val httpClient = "2.1.0"
    implementation("com.google.http-client:google-http-client:$httpClient") {
        exclude(group = "commons-codec", module = "commons-codec")
        exclude(group = "com.google.guava", module = "guava")
    }
    api("commons-codec:commons-codec:1.22.0")
    api("com.google.guava:guava:33.7.2-android")
    testImplementation("com.google.http-client:google-http-client-jackson2:$httpClient")

    // NATS client for the optional cluster bus (net.onelitefeather.ingot.cluster). Apache-2.0. It brings its own Bouncy
    // Castle build under another artifact name, which would duplicate the org.bouncycastle packages pinned above, so that
    // one is excluded and the pinned bcprov serves the NKey signatures.
    val jnats = "2.26.4"
    implementation("io.nats:jnats:$jnats") {
        exclude(group = "org.bouncycastle")
    }

    // The OpenTelemetry API, Apache-2.0. The JSON console journalist reads the active span through it, so the trace fields
    // appear under the Java agent, which bridges its own spans to an API that the application ships itself.
    val openTelemetry = "1.67.0"
    implementation("io.opentelemetry:opentelemetry-api:$openTelemetry")

    val journalist = "1.0.12"
    api("com.reposilite:journalist:$journalist")
    implementation("com.reposilite:journalist-slf4j:$journalist")
    implementation("com.reposilite:journalist-tinylog:$journalist")

    val tinylog = "2.7.0"
    implementation("org.tinylog:slf4j-tinylog:$tinylog")
    implementation("org.tinylog:tinylog-api:$tinylog")
    implementation("org.tinylog:tinylog-impl:$tinylog")

    val testcontainers = "2.0.5"
    testImplementation("org.testcontainers:testcontainers-mariadb:$testcontainers")
    testImplementation("org.testcontainers:testcontainers:$testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter:$testcontainers")
    testImplementation("org.testcontainers:testcontainers-mysql:$testcontainers")
    testImplementation("org.testcontainers:testcontainers-postgresql:$testcontainers") {
        exclude(group = "org.apache.commons", module = "commons-compress")
    }
    testImplementation("org.apache.commons:commons-compress:1.28.0")
    // Compiles the Kotlin samples of ExperimentalIngotPluginApiTest in process. Keep the version equal to kotlinVersion of the root build.
    testImplementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.4.0")

    val ldap = "7.0.4"
    testImplementation("com.unboundid:unboundid-ldapsdk:$ldap")

    // Architecture rules over the compiled backend classes, see net.onelitefeather.ingot.architecture. Apache-2.0.
    val archUnit = "1.5.1"
    testImplementation("com.tngtech.archunit:archunit-junit5:$archUnit")
}

tasks.withType<ShadowJar> {
    archiveFileName.set("ingot-${archiveVersion.get()}.jar")
    // Shadow 9 changed the default duplicates strategy to EXCLUDE, under which
    // mergeServiceFiles() stops merging and silently keeps only the first
    // META-INF/services file it encounters. That is not a cosmetic difference: the fat jar
    // then declared journalist's own tinylog writer and none of tinylog's, so the server
    // came up logging "Service implementation 'rolling file' not found" and wrote nothing
    // to /var/log/reposilite at all. Shadow 8, which produced the last upstream release,
    // defaulted to INCLUDE. See https://github.com/GradleUp/shadow/releases/tag/9.0.0
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
    minimize {
        exclude(dependency("org.eclipse.jetty:.*"))
        exclude(dependency("org.eclipse.jetty.http2:.*"))
        exclude(dependency("org.eclipse.jetty.websocket:.*"))
        exclude(dependency("org.bouncycastle:.*"))
        exclude(dependency("com.fasterxml.woodstox:woodstox-core:.*"))
        exclude(dependency("commons-logging:commons-logging:.*"))
        exclude(dependency("org.jetbrains.kotlin:kotlin-reflect:.*"))
        exclude(dependency("org.jetbrains.exposed:.*"))
        exclude(dependency("org.xerial:sqlite-jdbc.*"))
        exclude(dependency("org.sqlite:.*"))
        exclude(dependency("mysql:.*"))
        exclude(dependency("com.mysql:.*"))
        exclude(dependency("org.mariadb.jdbc:.*"))
        exclude(dependency("org.postgresql:.*"))
        exclude(dependency("org.h2:.*"))
        exclude(dependency("com.h2database:.*"))
        exclude(dependency("org.tinylog:.*"))
        exclude(dependency("org.slf4j:.*"))
        exclude(dependency("software.amazon.awssdk:.*"))
        // this is need otherwise the class com.github.benmanes.caffeine.cache.SSMSAW is not found at runtime
        // see also https://github.com/ben-manes/caffeine/discussions/762
        exclude(dependency("com.github.ben-manes.caffeine:.*"))
    }
    // With minimize on, the shadow plugin lists the classes of every source set as an input, which makes this jar depend
    // on their compile tasks, the container tests included. Those tests use nothing from the shipped classpath, so they
    // are left out of that list and the server jar builds without resolving their dependencies.
    sourceSetsClassesDirs.setFrom(
        minimizeJar.map { minimize ->
            if (minimize) {
                sourceSets.filter { it.name != "containerTest" }.map { it.output.classesDirs.filter(File::isDirectory) }
            } else {
                emptyList()
            }
        }
    )
}

// Plugin modules that the server jar embeds as embedded-plugins/<jar name>, see openspec change add-embedded-plugin-jars.
// The javadoc viewer is embedded by default, so a server jar started outside the image keeps the viewer and its settings domain.
// The cleanup policies are embedded by default, so a server jar started outside the image keeps the cleanup routes and schedule.
val embeddedPluginProjects: List<String> = listOf(":reposilite-plugins:cleanup-plugin", ":reposilite-plugins:javadoc-plugin")

// The shadow jars of those modules. The configuration is on no classpath, so the compile and runtime classpaths do not change.
val embeddedPlugin by configurations.creating {
    description = "The shadow jars of the plugin modules that the server jar embeds"
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

dependencies {
    embeddedPluginProjects.forEach { "embeddedPlugin"(project(path = it, configuration = "shadow")) }
}

// A jar is copied as it is into embedded-plugins/, so its classes stay in their own jar and the loader opens it on its own.
tasks.withType<ShadowJar> {
    from(embeddedPlugin) { into("embedded-plugins") }
}

// Fails the build when the server jar does not embed exactly the plugin jars named in embeddedPluginProjects. It runs in check.
val embeddedPluginArtifacts = embeddedPlugin.incoming.artifacts.resolvedArtifacts
val verifyEmbeddedPlugins by tasks.registering {
    group = "verification"
    description = "Fails when the server jar does not embed exactly the plugin jars named in embeddedPluginProjects."
    dependsOn(tasks.named("shadowJar"))
    val serverJar = tasks.named<ShadowJar>("shadowJar").flatMap { it.archiveFile }
    inputs.file(serverJar)
    doLast {
        val expected = embeddedPluginArtifacts.get().mapNotNull { artifact ->
            (artifact.id.componentIdentifier as? ProjectComponentIdentifier)
                ?.let { EmbeddedPluginJars.Expected(module = it.projectPath, jarName = artifact.file.name) }
        }
        val violations = EmbeddedPluginJars.violations(serverJar.get().asFile, expected)
        if (violations.isNotEmpty()) {
            throw GradleException(violations.joinToString(separator = "\n"))
        }
    }
}

tasks.named("check") {
    dependsOn(verifyEmbeddedPlugins)
}

// CycloneDX SBOM of the runtime classpath that the standalone jar contains. The release workflow attaches it to the
// release as ingot-<version>.cdx.json. It is the Direct task rather than the Aggregate cyclonedxBom, because only the
// Direct task can scope to the runtime classpath, and this jar is the output of this project alone.
//
// The dashboard is a project dependency, so its npm packages are not listed here. The release workflow writes a second
// SBOM for them from reposilite-frontend/package-lock.json. Both files land in the root build directory.
tasks.named<CyclonedxDirectTask>("cyclonedxDirectBom") {
    componentName = "ingot"
    includeConfigs = listOf("runtimeClasspath")
    projectType = Component.Type.APPLICATION
    schemaVersion = Version.VERSION_16
    xmlOutput.unsetConvention()
    jsonOutput = rootProject.layout.buildDirectory.file("sbom/ingot-${project.version}.cdx.json")
}

// The slim plugin API jar (see openspec change add-plugin-api-artifact). It holds only the classes that plugin-api-classes.txt
// lists, and pluginApiClosure fails the build when a listed class names a new Ingot type that the jar does not hold. Only the
// jar and the check are built here. The publication of the jar follows in its own change, and the bundle is not touched.
val pluginApiClasses = PluginApiAllowlist.parse(file("plugin-api-classes.txt").readText())

val pluginApiJar by tasks.registering(Jar::class) {
    group = "build"
    description = "Builds the slim plugin API jar: the classes listed in plugin-api-classes.txt and nothing else."
    archiveBaseName.set("ingot-plugin-api")
    destinationDirectory.set(layout.buildDirectory.dir("plugin-api"))
    from(sourceSets.main.get().output) {
        include(pluginApiClasses.map { it.replace('.', '/') + ".class" })
    }
}

val pluginApiClosure by tasks.registering(CheckPluginApiClosureTask::class) {
    group = "verification"
    description = "Fails when a class of the slim plugin API jar names a new Ingot type that the jar does not hold."
    artifact.set(pluginApiJar.flatMap { it.archiveFile })
    allowlist.set(layout.projectDirectory.file("plugin-api-classes.txt"))
}

// The test fixtures hold the search backend contract for the integration tests and are not published. Left in the java
// component, their variants add a dependency of this project on itself, which Gradle cannot map to one of the
// publications below, and no POM of this project could be written.
val javaComponent = components["java"] as AdhocComponentWithVariants
javaComponent.withVariantsFromConfiguration(configurations["testFixturesApiElements"]) { skip() }
javaComponent.withVariantsFromConfiguration(configurations["testFixturesRuntimeElements"]) { skip() }

publishing {
    publications {
        create<MavenPublication>("bundle") {
            from(components.getByName("java"))
            artifactId = "ingot"
            // Gradle generator does not support <repositories> section from Maven specification.
            // ~ https://github.com/gradle/gradle/issues/15932
            pom.withXml {
                val repositories = asNode().appendNode("repositories")
                project.repositories
                    .filterIsInstance<MavenArtifactRepository>()
                    .filter { it.url.toString().startsWith("https") }
                    // Only the plugin API report reads from it, and only with credentials, see ingotPluginApiReport.
                    .filter { it.name != IngotBaselineRepository.NAME }
                    .forEach { repo ->
                        val repository = repositories.appendNode("repository")
                        repository.appendNode("id", repo.url.toString().replace("https://", "").replace(".", "-").replace("/", "-"))
                        repository.appendNode("url", repo.url.toString())
                    }
            }
        }
        // The slim plugin API artifact (openspec change add-plugin-api-artifact). It is built from the same sources as the bundle and
        // holds only the classes that plugin-api-classes.txt lists. The bundle above keeps its coordinates and its contents.
        create<MavenPublication>("pluginApi") {
            artifactId = "ingot-plugin-api"
            artifact(pluginApiJar)
        }
    }
}

tasks {
    register<Copy>("generateKotlin") {
        inputs.property("version", version)
        from("$projectDir/src/template/kotlin")
        into("$projectDir/src/generated/kotlin")
        filter(ReplaceTokens::class, "tokens" to mapOf("version" to version))
    }
    compileKotlin { dependsOn("generateKotlin") }
    sourcesJar { dependsOn("generateKotlin") }
    kotlinSourcesJar { dependsOn("generateKotlin") }
    withType<KaptGenerateStubs> { dependsOn("generateKotlin") }
}

kotlin.sourceSets.main {
    kotlin.srcDir("$projectDir/src/generated/kotlin")
}

kapt {
    arguments {
        arg("project", "${project.group}/${project.name}") // picocli requirement
    }
}

jacoco {
    toolVersion = "0.8.14"
}

// Trivy cannot see Gradle dependencies. It reads lockfiles, and this build has none; the
// shadow jar is no help either, because merging the dependencies flattens away the nested
// jars it would identify them by. So the resolved runtime classpath is copied out and the
// scanner is pointed at the jars themselves, which it identifies by checksum.
val collectRuntimeDependencies by tasks.registering(Copy::class) {
    group = "verification"
    description = "Copies the resolved runtime classpath so a vulnerability scanner can read it"

    from(configurations.named("runtimeClasspath"))
    into(layout.buildDirectory.dir("dependency-jars"))
}

// Ingot ships as FOSS, so every bundled dependency has to stay compatible with that.
// ApexCharts is what this guards against: same package id, new licence, one dependency
// bump, and nobody notices until a distribution packages the product. `checkLicense`
// fails the build on any licence that is not on the list, which forces the decision to
// be made deliberately instead of silently.
licenseReport {
    configurations = arrayOf("runtimeClasspath")
    filters = arrayOf(LicenseBundleNormalizer())
    renderers = arrayOf<ReportRenderer>(InventoryHtmlReportRenderer(), JsonReportRenderer())
    allowedLicensesFile = file("allowed-licenses.json")
}

// Set in the root build: true in CI, or with -Pcoverage=true, or when testCoverage is requested.
val ingotTestCoverageEnabled = rootProject.extra["ingotTestCoverageEnabled"] as Boolean

tasks.withType<Test>().configureEach {
    // Without coverage the agent is not attached at all, which saves its instrumentation on every class load.
    extensions.configure(JacocoTaskExtension::class) {
        isEnabled = ingotTestCoverageEnabled
    }
}

tasks.test {
    extensions.configure(JacocoTaskExtension::class) {
        setDestinationFile(file("${project.layout.buildDirectory.get()}/jacoco/jacoco.exec"))
    }

    // JavadocModuleBoundaryTest reads the backend's own compiled classes. The javadoc module's classes are on the test class
    // path as well, so a class lookup cannot tell the two apart.
    val mainClassesDirs = sourceSets.main.get().output.classesDirs
    // CleanupEmbeddedReplacementTest embeds the shipped cleanup-plugin.jar, the jar the server jar embeds, in a server jar of its own.
    inputs.files(embeddedPlugin)
    doFirst {
        systemProperty("ingot.backend.mainClasses", mainClassesDirs.files.joinToString(File.pathSeparator) { it.absolutePath })
        systemProperty("ingot.cleanupPlugin.jar", embeddedPlugin.files.single { it.name == "cleanup-plugin.jar" }.absolutePath)
    }

    finalizedBy("jacocoTestReport")
}

// Upstream plugin jars, unmodified, for the binary canaries (UpstreamPluginCanaryIntegrationTest). A test never
// downloads them: Gradle resolves and caches them like any dependency. The migration plugin needs kaml-jvm at runtime,
// which arrives transitively, so the configuration is transitive as well.
val pluginCanary by configurations.creating {
    description = "Upstream Reposilite 3.5.28 plugin jars that the integration tests load unmodified"
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = true
}

dependencies {
    "pluginCanary"("com.reposilite.plugin:checksum-plugin:3.5.28")
    "pluginCanary"("com.reposilite.plugin:migration-plugin:3.5.28")
}

// The OpenTelemetry Java agent, attached with -javaagent to the child JVM of OtelAgentLogIntegrationTest. Not transitive, and
// not on any classpath of the server: the test starts a child process with it, exporters off, and reads the trace id of a log line.
val otelAgent by configurations.creating {
    description = "The OpenTelemetry Java agent that the agent integration test attaches to a child JVM"
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

dependencies {
    "otelAgent"("io.opentelemetry.javaagent:opentelemetry-javaagent:2.33.0")
}

// The Nexus import jar, loaded into a fresh instance by NexusImportIntegrationTest, and the fake Nexus that test serves from
// the plugin's test fixtures. The jar is the plugin's own shadow jar, so the test runs the shipped artefact.
val nexusImportPlugin by configurations.creating {
    description = "The Nexus import plugin jar that the migration integration tests load into a fresh instance"
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

dependencies {
    "nexusImportPlugin"(project(path = ":reposilite-plugins:nexus-import-plugin", configuration = "shadow"))
    // Only the fixtures variant: its transitive main classes would put the plugin and its service file on the integration
    // classpath, and every integration test would then load the plugin. The migration test loads the shipped jar itself.
    val nexusImportFixtures = testFixtures(project(":reposilite-plugins:nexus-import-plugin")) as org.gradle.api.artifacts.ModuleDependency
    nexusImportFixtures.isTransitive = false
    add("integrationImplementation", nexusImportFixtures)
}

dependencies {
    // The abstract contract suite of search backends (search backend registration, D9), shared with the integration tests.
    "integrationImplementation"(testFixtures(project(":reposilite-backend")))
    // The contract uses JUnit and AssertJ. The versions match the root build, which gives them to the test source sets.
    testFixturesApi("org.junit.jupiter:junit-jupiter-api:6.1.0")
    testFixturesApi("org.assertj:assertj-core:4.0.0-M1")
    // The SQLite test database of the scheduling helpers pools its connections with Hikari.
    testFixturesImplementation("com.zaxxer:HikariCP:7.0.2")
}

// The OpenSearch backend of the plugin, as compiled classes only. Its service file stays out, so the integration tests do not
// load the plugin; the container test builds the backend through the factory the plugin exposes.
val openSearchPlugin = project(":reposilite-plugins:opensearch-plugin")
// The HTTP classes that the search backends use from reposilite-search-http. Each plugin bundles its own copy in its shadow jar.
val searchHttp = project(":reposilite-search-http")
dependencies {
    "integrationImplementation"(
        files(openSearchPlugin.layout.buildDirectory.dir("classes/kotlin/main"))
            .builtBy(":reposilite-plugins:opensearch-plugin:compileKotlin"),
    )
    "integrationImplementation"(
        files(searchHttp.layout.buildDirectory.dir("classes/kotlin/main"))
            .builtBy(":reposilite-search-http:compileKotlin"),
    )
}

// The Meilisearch backend of its plugin, as compiled classes only, for the same reason as the OpenSearch one above.
val meilisearchPlugin = project(":reposilite-plugins:meilisearch-plugin")
dependencies {
    "integrationImplementation"(
        files(meilisearchPlugin.layout.buildDirectory.dir("classes/kotlin/main"))
            .builtBy(":reposilite-plugins:meilisearch-plugin:compileKotlin"),
    )
}

// The Elasticsearch backend of the plugin, compiled classes only, for the same reason as the OpenSearch one above.
val elasticsearchPlugin = project(":reposilite-plugins:elasticsearch-plugin")
dependencies {
    "integrationImplementation"(
        files(elasticsearchPlugin.layout.buildDirectory.dir("classes/kotlin/main"))
            .builtBy(":reposilite-plugins:elasticsearch-plugin:compileKotlin"),
    )
}

// Splits the integration suite over CI shards: `-PintegrationShard=<index> -PintegrationShards=<count>`, both or neither.
// Each top-level test class gets a position in the list of all of them sorted by class path, and a shard runs the classes
// whose position modulo the count equals its index. A nested class (Outer$Inner.class) follows its outer class, so the
// two never land on different shards. The assignment reads the class paths only, never the machine or the scan order.
val integrationShardIndex = providers.gradleProperty("integrationShard")
val integrationShardCount = providers.gradleProperty("integrationShards")

fun integrationShardKey(classPath: String): String = classPath.substringBefore('$').removeSuffix(".class")

fun integrationShardAssignment(classesDirs: FileCollection, count: Int): Map<String, Int> {
    val keys = sortedSetOf<String>()
    classesDirs.asFileTree.visit {
        if (!isDirectory && path.endsWith(".class")) keys += integrationShardKey(path)
    }
    return keys.withIndex().associate { (position, key) -> key to position % count }
}

// The storage cache plugin, compiled classes only. Its service file stays out, so the integration tests build the cache through its
// factory and do not load the plugin from the class path.
val storageCachePlugin = project(":reposilite-plugins:storage-cache-plugin")
dependencies {
    "integrationImplementation"(
        files(storageCachePlugin.layout.buildDirectory.dir("classes/kotlin/main"))
            .builtBy(":reposilite-plugins:storage-cache-plugin:compileKotlin"),
    )
}

// The javadoc viewer, compiled classes, generated settings schema and api document fragment, and service file. The server runs
// from its classes directory in the integration tests, which embeds no jar, so the test server loads the plugin from the class
// path instead, as the server jar loads its embedded copy.
val javadocPlugin = project(":reposilite-plugins:javadoc-plugin")
val javadocPluginClasses = files(
    javadocPlugin.layout.buildDirectory.dir("classes/kotlin/main"),
    javadocPlugin.layout.buildDirectory.dir("tmp/kapt3/classes/main"),
).builtBy(":reposilite-plugins:javadoc-plugin:compileKotlin")
dependencies {
    "integrationImplementation"(
        javadocPluginClasses + files(javadocPlugin.layout.buildDirectory.dir("resources/main"))
            .builtBy(":reposilite-plugins:javadoc-plugin:processResources"),
    )
    // The unit tests of the viewer stay in the backend (design D7 of extract-javadoc-plugin). They see its classes and generated
    // resources, but not its service file, so no unit test loads the plugin from the class path.
    testImplementation(javadocPluginClasses)
}

// The cleanup plugin, compiled classes, generated settings schema and api document fragment, and service file. The server runs from
// its classes directory in the integration tests, which embeds no jar, so the test server loads the plugin from the class path
// instead, as the server jar loads its embedded copy.
val cleanupPlugin = project(":reposilite-plugins:cleanup-plugin")
dependencies {
    "integrationImplementation"(
        files(
            cleanupPlugin.layout.buildDirectory.dir("classes/kotlin/main"),
            cleanupPlugin.layout.buildDirectory.dir("tmp/kapt3/classes/main"),
            cleanupPlugin.layout.buildDirectory.dir("resources/main"),
        ).builtBy(":reposilite-plugins:cleanup-plugin:compileKotlin", ":reposilite-plugins:cleanup-plugin:processResources"),
    )
}

tasks.named<Test>("integration") {
    // Never replayed from the build cache. The suite starts containers that Gradle cannot see, so a cached pass would
    // say nothing about the images and services of this run. CI reads the cache with --build-cache for the unit suite.
    outputs.cacheIf { false }

    // Floci (used in S3 integration tests) does not auto-rewrite virtual-host requests
    // to the container's random port, so the AWS SDK must use path-style addressing.
    systemProperty("reposilite.s3.pathStyleAccessEnabled", "true")

    // Rewrites docs/openapi/ingot-openapi.json from the served document instead of comparing it. Pass it with
    //   ./gradlew :reposilite-backend:integration --tests 'com.reposilite.web.OpenApiSnapshotIntegrationTest' -PrefreshOpenApiSnapshot
    // after an intended API change, and commit the rewritten file with that change.
    systemProperty(
        "ingot.openapi.refresh",
        if (providers.gradleProperty("refreshOpenApiSnapshot").isPresent) "true" else "false"
    )
    // The snapshot test reads this file, so an edit to it must rerun the test rather than reuse a passing result.
    inputs.files(rootProject.file("docs/openapi/ingot-openapi.json"))

    // Resolved at execution time, so the canary jars are only fetched when the integration suite runs.
    inputs.files(pluginCanary)
    inputs.files(nexusImportPlugin)
    inputs.files(otelAgent)
    doFirst {
        systemProperty("reposilite.canary.plugins", pluginCanary.files.joinToString(File.pathSeparator) { it.absolutePath })
        systemProperty("reposilite.nexusImport.plugin", nexusImportPlugin.singleFile.absolutePath)
        systemProperty("ingot.otelAgent", otelAgent.singleFile.absolutePath)
    }

    // Without the shard properties every class runs, as before. With them, this task runs one shard (see above).
    val shardIndexValue = integrationShardIndex.orNull
    val shardCountValue = integrationShardCount.orNull
    if (shardIndexValue != null || shardCountValue != null) {
        if (shardIndexValue == null || shardCountValue == null) {
            throw GradleException("Set both integrationShard and integrationShards, or neither: integrationShard=${shardIndexValue ?: "unset"}, integrationShards=${shardCountValue ?: "unset"}.")
        }
        val shardCount = shardCountValue.toIntOrNull()
        if (shardCount == null || shardCount < 1) {
            throw GradleException("integrationShards must be a whole number of at least 1, but was '$shardCountValue'.")
        }
        val shardIndex = shardIndexValue.toIntOrNull()
        if (shardIndex == null || shardIndex !in 0 until shardCount) {
            throw GradleException("integrationShard must be a whole number from 0 to ${shardCount - 1} (integrationShards=$shardCount), but was '$shardIndexValue'.")
        }
        // A shard can hold no class of a partial selection, which is not a failure of the suite.
        failOnNoDiscoveredTests = false
        // The same holds for a --tests filter: its classes can all sit on other shards.
        filter.isFailOnNoMatchingTests = false
        val assignment by lazy { integrationShardAssignment(testClassesDirs, shardCount) }
        exclude { element ->
            !element.isDirectory && element.relativePath.pathString.endsWith(".class") &&
                assignment[integrationShardKey(element.relativePath.pathString)] != shardIndex
        }
    }
}

// Builds and resolves what the integration task needs, without running a test. CI runs it once before the shards
// (.github/workflows/heavy.yml, integration-prepare), so the shards restore the dependencies and the build cache it leaves.
tasks.register("prepareIntegration") {
    group = "verification"
    description = "Compiles the integration suite and downloads the plugin jars it loads, without running a test"
    dependsOn("integrationClasses", pluginCanary, nexusImportPlugin, otelAgent)
    doLast {
        // The integration task resolves these in its own execution. Resolving them here fetches the jars in this run.
        listOf(pluginCanary, nexusImportPlugin, otelAgent).forEach { it.resolve() }
    }
}

// The packages that plugins link against: the surface docs/gitbook/references/plugins/plugin-api.md documents and the bundled plugins
// use. japicmp matches a name together with its subpackages. Widening this list is a reviewed one-line change.
// com.reposilite.journalist is a separate third-party artifact and never belongs here.
val pluginApiPackages = listOf(
    "com.reposilite.plugin",
    "com.reposilite.plugin.api",
    "com.reposilite.maven",
    "com.reposilite.maven.api",
    "com.reposilite.maven.application",
    "com.reposilite.storage",
    "com.reposilite.storage.api",
    "com.reposilite.token",
    "com.reposilite.token.api",
    "com.reposilite.statistics.api",
    "com.reposilite.shared",
    "com.reposilite.web.api",
    "com.reposilite.configuration.shared.api",
    "com.reposilite.console.api",
    "com.reposilite.status",
)

// The Ingot packages that plugins are documented to use (docs/gitbook/references/plugins/plugin-api.md). Each prerequisite adds
// its own package in its own pull request. com.reposilite.frontend.api is the dashboard facade, which keeps its com.reposilite.*
// name. com.reposilite.journalist is a third-party library and never belongs here.
val ingotPluginApiPackages = listOf(
    "net.onelitefeather.ingot.access",
    "net.onelitefeather.ingot.format",
    "net.onelitefeather.ingot.plugin.ui",
    "net.onelitefeather.ingot.repository",
    "net.onelitefeather.ingot.search.backend",
    "net.onelitefeather.ingot.storage.capability",
    "com.reposilite.frontend.api",
)

// The packages of ingotPluginApiPackages whose findings are experimental, because the documentation marks them so.
val ingotExperimentalPackages = listOf(
    "net.onelitefeather.ingot.access",
    "net.onelitefeather.ingot.format",
    "net.onelitefeather.ingot.plugin.ui",
    "net.onelitefeather.ingot.search.backend",
    "net.onelitefeather.ingot.storage.capability",
)

// Compares the jar of this build with the jar Reposilite 3.5.28 published, the release Ingot forked from. The report is
// written for review and never fails the build: a finding is triaged, not blocked, until the gate is made blocking.
tasks.register<JapicmpTask>("pluginApiReport") {
    group = "verification"
    description = "Compares the plugin API with Reposilite 3.5.28 and writes HTML and Markdown reports under build/reports/plugin-api"

    val baseline = "com.reposilite:reposilite:3.5.28"
    // The archive is the upstream jar alone. Its transitive dependencies only serve as the classpath, so japicmp can follow supertypes.
    val baselineArchive = configurations.detachedConfiguration(dependencies.create(baseline))
        .apply { isTransitive = false }
    val baselineClasspath = configurations.detachedConfiguration(dependencies.create(baseline))

    oldArchives.from(baselineArchive)
    oldClasspath.from(baselineClasspath)
    newArchives.from(tasks.named("jar"))
    newClasspath.from(configurations.named("runtimeClasspath"))

    packageIncludes.set(pluginApiPackages)
    onlyBinaryIncompatibleModified.set(true)
    failOnModification.set(false)
    // Without it japicmp stops on the first class that one of the two sides references but no classpath provides.
    ignoreMissingClasses.set(true)
    htmlOutputFile.set(layout.buildDirectory.file("reports/plugin-api/report.html"))
    mdOutputFile.set(layout.buildDirectory.file("reports/plugin-api/report.md"))
}

// The last Ingot release, the baseline of ingotPluginApiReport. The release process raises it, so each release is compared with the
// one before it (design D2 of extend-plugin-abi-gate).
val ingotBaseline = "1.1.1"

// The releases repository asks for credentials even to read. Without them, in a fork or a local run, the repository is not added and
// the report is skipped with a message that names what to set. See ingot.plugin.IngotBaselineRepository.
val ingotBaselineCredentials = IngotBaselineRepository.credentials(
    environment = { providers.environmentVariable(it).orNull },
    property = { providers.gradleProperty(it).orNull },
)
ingotBaselineCredentials?.let { IngotBaselineRepository.register(repositories, it) }
val ingotBaselineSkipReason = IngotBaselineRepository.skipReason(ingotBaselineCredentials)

// The coordinate of the baseline release. The archive is the released jar alone. Its dependencies only serve as the classpath, so
// japicmp can follow supertypes.
val ingotBaselineCoordinate = "net.onelitefeather.ingot:ingot:$ingotBaseline"
val ingotBaselineArchive = configurations.detachedConfiguration(dependencies.create(ingotBaselineCoordinate))
    .apply { isTransitive = false }

// The Kotlin internal classes of the Ingot plugin API packages in the jar of this build, which the comparison leaves out (design D4
// of extend-plugin-abi-gate). japicmp sees them as public.
val ingotInternalClasses = tasks.register<IngotInternalClassesTask>("ingotInternalClasses") {
    group = "verification"
    description = "Writes the Kotlin internal classes of the Ingot plugin API packages to build/plugin-api/ingot-internal.txt"
    archive.set(tasks.named<Jar>("jar").flatMap { it.archiveFile })
    packages.set(ingotPluginApiPackages)
    internalClasses.set(layout.buildDirectory.file("plugin-api/ingot-internal.txt"))
}

// Compares the Ingot plugin API packages of this build with the last Ingot release. Report-only, like pluginApiReport.
// ingotPluginApiReport below groups the findings it writes.
val ingotPluginApiCompare = tasks.register<JapicmpTask>("ingotPluginApiCompare") {
    group = "verification"
    description = "Compares the Ingot plugin API with the last Ingot release and writes an HTML report under build/reports/plugin-api"

    val skipReason = ingotBaselineSkipReason
    onlyIf("credentials for the Ingot releases repository are set") {
        if (skipReason != null) it.logger.lifecycle(skipReason)
        skipReason == null
    }

    oldArchives.from(ingotBaselineArchive)
    oldClasspath.from(configurations.detachedConfiguration(dependencies.create(ingotBaselineCoordinate)))
    newArchives.from(tasks.named("jar"))
    newClasspath.from(configurations.named("runtimeClasspath"))

    packageIncludes.set(ingotPluginApiPackages)
    classExcludes.set(ingotInternalClasses.flatMap { it.internalClasses }.map { it.asFile.readLines().filter(String::isNotBlank) })
    onlyBinaryIncompatibleModified.set(true)
    failOnModification.set(false)
    ignoreMissingClasses.set(true)
    htmlOutputFile.set(layout.buildDirectory.file("reports/plugin-api/ingot-report.html"))
    xmlOutputFile.set(layout.buildDirectory.file("plugin-api/ingot-comparison.xml"))
}

// Groups the findings of ingotPluginApiCompare into promised and experimental (design D3 of extend-plugin-abi-gate) and writes
// build/reports/plugin-api/ingot-report.md, which the job summary counts. Report-only.
tasks.register<IngotPluginApiReportTask>("ingotPluginApiReport") {
    group = "verification"
    description = "Compares the Ingot plugin API with the last Ingot release and writes HTML and Markdown reports under build/reports/plugin-api"

    val skipReason = ingotBaselineSkipReason
    onlyIf("credentials for the Ingot releases repository are set") { skipReason == null }

    comparison.set(ingotPluginApiCompare.flatMap { it.xmlOutputFile })
    newArchives.from(tasks.named("jar"))
    oldArchives.from(ingotBaselineArchive)
    experimentalPackages.set(ingotExperimentalPackages)
    baseline.set(ingotBaselineCoordinate)
    report.set(layout.buildDirectory.file("reports/plugin-api/ingot-report.md"))
}

// The OpenAPI annotation processor writes an index into the output of every source set it runs on. The test source sets
// have no @OpenApi annotations, so their index is empty, and it comes first on the test classpath and hides the index of
// main. The served /openapi document is built from that index, so every test would see {}. Only main is indexed.
//
// The processor also writes json-schemes/index, the compile-time settings schemes. That index was hidden by the same
// empty test index, so the tests used the runtime generator, which the settings tests assert on. Without the processor
// main's compile-time schemes would reach the tests instead, so the empty json-schemes indexes in the test resources
// keep the tests on the runtime generator.
configurations.matching { it.name == "kaptTest" || it.name == "kaptIntegration" || it.name == "kaptTestFixtures" }.configureEach {
    exclude(group = "io.javalin.community.openapi", module = "openapi-annotation-processor")
}


// Tests that run the published container images rather than the code inside them.
//
// They are a suite of their own, and deliberately not wired into `check`, because they
// need an image that already exists. Building it is not something this build can do for
// them: the image build runs Gradle, so a test that produced it would be this build
// invoking itself. CI builds the image and then points these tests at the tag:
//
//     ./gradlew :reposilite-backend:containerTest -Dingot.image=ingot:ci
//
// They also depend on nothing from the main source set. What they exercise is the image as
// an operator receives it, over HTTP and through Docker, so importing the server's own
// classes would only let them assert against the wrong thing.
testing {
    suites {
        register<JvmTestSuite>("containerTest") {
            useJUnitJupiter("6.1.0")

            targets.configureEach {
                testTask.configure {
                    // Both are passed through so a developer can check a local build, and so
                    // the upstream reference can be raised without touching the tests.
                    systemProperty("ingot.image", providers.systemProperty("ingot.image").getOrElse("ingot:ci"))
                    systemProperty("ingot.dashboard.image", providers.systemProperty("ingot.dashboard.image").getOrElse("ingot-dashboard:ci"))
                    systemProperty("ingot.upstream.image", providers.systemProperty("ingot.upstream.image").getOrElse("dzikoysk/reposilite:3.5.28"))
                    systemProperty("ingot.previous.image", providers.systemProperty("ingot.previous.image").getOrElse("ghcr.io/onelitefeathernet/ingot:1.1.1"))

                    // One container at a time, and several of them per test. Running the
                    // classes in parallel would just contend for the same Docker daemon.
                    maxParallelForks = 1
                    testLogging {
                        events("passed", "failed", "skipped")
                        showStandardStreams = false
                    }
                }
            }
        }
    }
}

// Declared next to the suite rather than inside it: a suite's own dependencies block cannot
// resolve `kotlin(...)`, and naming the standard library by coordinate would mean carrying
// the Kotlin version a second time and keeping the two in step by hand.
dependencies {
    "containerTestImplementation"(kotlin("stdlib"))
    "containerTestImplementation"("org.testcontainers:testcontainers:2.0.5")
    "containerTestImplementation"("org.testcontainers:testcontainers-junit-jupiter:2.0.5")
    "containerTestImplementation"("org.assertj:assertj-core:4.0.0-M1")
}

tasks.jacocoTestReport {
    onlyIf { ingotTestCoverageEnabled }
    reports {
        html.required.set(false)
        csv.required.set(false)
        xml.required.set(true)
        xml.outputLocation.set(file("./build/reports/jacoco/reposilite-backend-report.xml"))
    }

    executionData(fileTree(project.layout.buildDirectory.get()).include("jacoco/*.exec"))
    finalizedBy("jacocoTestCoverageVerification")
}

tasks.jacocoTestCoverageVerification {
    onlyIf { ingotTestCoverageEnabled }
    violationRules {
        rule {
            limit {
                minimum = "0.0".toBigDecimal()
            }
        }
        rule {
            enabled = true
            element = "CLASS"
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "0.0".toBigDecimal()
            }
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.0".toBigDecimal()
            }
            excludes = listOf()
        }
    }
}

val testCoverage by tasks.registering {
    group = "verification"
    description = "Runs the unit tests with coverage"

    dependsOn(
        ":reposilite-backend:test",
        ":reposilite-backend:integration",
        ":reposilite-backend:jacocoTestReport",
        ":reposilite-backend:jacocoTestCoverageVerification"
    )
}

tasks["integration"].mustRunAfter(tasks["test"])
tasks["jacocoTestReport"].mustRunAfter(tasks["integration"])
tasks["jacocoTestCoverageVerification"].mustRunAfter(tasks["jacocoTestReport"])

// The coditory plugin contributes `integration` and the JVM test suite plugin contributes
// `integrationTest`, and both write coverage into the build directory that jacocoTestReport
// reads. Only the first was ordered, so a run that reaches both, such as `gradle build test`,
// fails validation: the report would consume execution data from a task Gradle is free to
// schedule after it.
tasks["jacocoTestReport"].mustRunAfter(tasks["integrationTest"])

//detekt {
//    buildUponDefaultConfig = true
//    allRules = false
//    config = files("$projectDir/detekt.yml")
//    autoCorrect = true
//}
//
//tasks.withType<Detekt>().configureEach {
//    jvmTarget = "11"
//}
//
//tasks.withType<DetektCreateBaselineTask>().configureEach {
//    jvmTarget = "11"
//}
