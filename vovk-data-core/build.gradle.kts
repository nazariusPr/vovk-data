dependencies {
    // add dependencies here if needed
}

// Specific publishing settings for this artifact
publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "vovk-data-core"
        }
    }
    repositories {
        mavenLocal()
    }
}
