package com.emu.codemodeval.codesearch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MavenManifestReaderTest {

    MavenManifestReader reader = new MavenManifestReader();
    String parent = "org.springframework.boot:spring-boot-starter-parent";

    @Test
    void searchesPomsForTheArtifactId() {
        assertEquals(List.of("spring-boot-starter-parent filename:pom.xml"), reader.queries(parent));
    }

    @Test
    void readsTheParentVersion() {
        assertEquals(Optional.of("3.2.0"), reader.requirement(pom("""
            <parent><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-parent</artifactId>
              <version>3.2.0</version></parent>"""), parent));
    }

    @Test
    void readsADependencyVersionThroughAProperty() {
        assertEquals(Optional.of("6.1.4"), reader.requirement(pom("""
            <properties><spring.version>6.1.4</spring.version></properties>
            <dependencies><dependency><groupId>org.springframework</groupId><artifactId>spring-web</artifactId>
              <version>${spring.version}</version></dependency></dependencies>"""), "org.springframework:spring-web"));
    }

    @Test
    void readsAManagedDependencyThroughTheParentVersion() {
        assertEquals(Optional.of("3.3.1"), reader.requirement(pom("""
            <parent><groupId>com.acme</groupId><artifactId>acme-parent</artifactId><version>3.3.1</version></parent>
            <dependencyManagement><dependencies><dependency><groupId>org.springframework.boot</groupId>
              <artifactId>spring-boot-dependencies</artifactId><version>${project.parent.version}</version>
            </dependency></dependencies></dependencyManagement>"""), "org.springframework.boot:spring-boot-dependencies"));
    }

    @Test
    void nothingWhenThePackageIsMissingVersionlessUnresolvableOrNotAPom() {
        String spring = "org.springframework:spring-web";
        assertEquals(Optional.empty(), reader.requirement(pom("<dependencies/>"), spring));
        assertEquals(Optional.empty(), reader.requirement(pom("""
            <dependencies><dependency><groupId>org.springframework</groupId><artifactId>spring-web</artifactId>
            </dependency></dependencies>"""), spring));
        assertEquals(Optional.empty(), reader.requirement(pom("""
            <dependencies><dependency><groupId>org.springframework</groupId><artifactId>spring-web</artifactId>
              <version>${from.somewhere.else}</version></dependency></dependencies>"""), spring));
        assertEquals(Optional.empty(), reader.requirement("not xml", spring));
    }

    @Test
    void refusesExternalEntities() {
        String xxe = """
            <?xml version="1.0"?><!DOCTYPE p [<!ENTITY x SYSTEM "file:///etc/passwd">]>
            <project><parent><groupId>org.springframework.boot</groupId>
              <artifactId>spring-boot-starter-parent</artifactId><version>&x;</version></parent></project>""";

        assertEquals(Optional.empty(), reader.requirement(xxe, parent));
    }

    private String pom(String body) {
        return "<project xmlns=\"http://maven.apache.org/POM/4.0.0\"><modelVersion>4.0.0</modelVersion>" + body + "</project>";
    }
}
