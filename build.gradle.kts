import java.util.Properties

plugins {
    `java-library`
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
}

group = "dev.chunkbot"
version = "1.4.0"
description = "Inventory-based AFK bot management for Paper 26.2"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    paperweight.paperDevBundle("26.2.build.135-stable")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks {
    compileJava {
        options.encoding = Charsets.UTF_8.name()
        options.release.set(25)
    }
    processResources {
        filteringCharset = Charsets.UTF_8.name()
    }
}

val checkTranslations = tasks.register("checkTranslations") {
    val folder = layout.projectDirectory.dir("src/main/resources/lang")
    val sources = fileTree("src/main/java") { include("**/*.java") }
    inputs.dir(folder)
    inputs.files(sources)
    doLast {
        fun load(lang: String): Properties {
            val file = folder.file("$lang.properties").asFile
            val messages = Properties()
            file.reader(Charsets.UTF_8).use { messages.load(it) }
            val lines = file.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
            check(messages.size == lines.size) { "Duplicate translation in $lang" }
            return messages
        }
        val en = load("en")
        val tr = load("tr")
        check(en.keys == tr.keys) { "Unmatched translation keys: ${(en.keys - tr.keys) + (tr.keys - en.keys)}" }
        val format = Regex("""%(?:\.\d+)?[sdf]""")
        for (key in en.stringPropertyNames()) {
            val a = en.getProperty(key)
            val b = tr.getProperty(key)
            check(a.isNotBlank() && b.isNotBlank()) { "Blank message: $key" }
            check(format.findAll(a).map { it.value }.toList() == format.findAll(b).map { it.value }.toList()) {
                "Format arguments disagree: $key"
            }
        }
        val lookup = Regex("""(?:\.t\(|Lang\.send\([^,]+, (?:true|false), )"([\w.]+)"""")
        for (source in sources) {
            for (match in lookup.findAll(source.readText())) {
                check(en.containsKey(match.groupValues[1])) { "Missing key: ${match.groupValues[1]}" }
            }
        }
        println("Checked ${en.size} English and Turkish message pairs")
    }
}
tasks.named("check") { dependsOn(checkTranslations) }
