dependencies {
    // add dependencies here if needed
    api(project(":vovk-data-core"))
}

// Specific publishing settings for this artifact
publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "vovk-data-in-memory"
        }
    }
    repositories {
        mavenLocal()
    }
}
