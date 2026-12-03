plugins { java }

// full (default) or legit: which Stray jar the loader downloads.
val edition = (findProperty("edition") ?: "full").toString()
val legit = edition == "legit"
val fileBase = if (legit) "stray-legit-loader" else "stray-loader"
val modId = fileBase
val modName = if (legit) "Stray Legit Loader" else "Stray Loader"
version = property("mod.version").toString()
val loaderVersion = property("fabric.loader").toString()

tasks.withType<JavaCompile> { options.release = 21 }

repositories { maven("https://maven.fabricmc.net") }
dependencies { compileOnly("net.fabricmc:fabric-loader:$loaderVersion") }

base { archivesName = fileBase }

tasks.processResources {
    val props = mapOf("id" to modId, "name" to modName, "version" to version, "edition" to edition)
    inputs.properties(props)
    filesMatching(listOf("fabric.mod.json", "stray-loader.properties")) { expand(props) }
}

val stubJar = tasks.register<Jar>("stubJar") {
    description = "the empty stray mod nested in the loader"
    archiveFileName = "stray-stub.jar"
    destinationDirectory = layout.buildDirectory.dir("stub")
    from("src/stub/resources")
}

tasks.jar {
    from(stubJar) { into("META-INF/jars") }
    from("LICENSE-NoammAddons-Loader")
}
