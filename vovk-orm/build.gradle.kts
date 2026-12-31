dependencies {
// add dependencies here if needed
    api(project(":vovk-data-core"))

    // For copying between different data sources
    testImplementation(project(":vovk-data-files"))
    testImplementation(project(":vovk-data-in-memory"))
    testImplementation("com.h2database:h2:2.3.232")
}

// Specific publishing settings for this artifact
publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "vovk-orm"
        }
    }
    repositories {
        mavenLocal()
    }
}