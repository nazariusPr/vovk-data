val apacheCommonsCsvVersion = "1.10.0"

dependencies {
    // add dependencies here if needed
    implementation(project(":vovk-data-core"))
    implementation("org.apache.commons:commons-csv:${apacheCommonsCsvVersion}")
}

// Specific publishing settings for this artifact
publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "vovk-data-files"
        }
    }
    repositories {
        mavenLocal()
    }
}
