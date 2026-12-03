plugins { java }

// full (default) or legit: which Stray jar the loader downloads.
val edition = (findProperty("edition") ?: "full").toString()
val legit = edition == "legit"
// release (default): player releases only. dev: the newest GitHub Actions build of multiversion
// (the "dev" pre-release), falling back to the newest release.
val channel = (findProperty("channel") ?: "release").toString()
val dev = channel == "dev"
val fileBase = "stray" + (if (legit) "-legit" else "") + (if (dev) "-dev" else "") + "-loader"
val modId = fileBase
val modName = "Stray" + (if (legit) " Legit" else "") + (if (dev) " Dev" else "") + " Loader"
version = property("mod.version").toString()
val loaderVersion = property("fabric.loader").toString()

tasks.withType<JavaCompile> { options.release = 21 }

repositories { maven("https://maven.fabricmc.net") }
dependencies { compileOnly("net.fabricmc:fabric-loader:$loaderVersion") }

base { archivesName = fileBase }

tasks.processResources {
    val props = mapOf("id" to modId, "name" to modName, "version" to version, "edition" to edition, "channel" to channel)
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
