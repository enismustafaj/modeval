package com.emu.codemodeval.codesearch;

import com.emu.codemodeval.codemod.model.Ecosystem;
import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * Reads a package's version from a pom.xml, as the parent or a (managed) dependency, resolving {@code ${property}}
 * from the same pom. Packages are named "groupId:artifactId".
 * ponytail: pom.xml only; Gradle builds (build.gradle, version catalogs) need their own reader.
 */
@Component
class MavenManifestReader implements ManifestReader {

    private static final Pattern PROPERTY = Pattern.compile("\\$\\{([^}]+)}");

    @Override
    public Ecosystem ecosystem() {
        return Ecosystem.maven;
    }

    @Override
    public List<String> queries(String packageName) {
        return List.of(artifactId(packageName) + " filename:pom.xml");
    }

    @Override
    public Optional<String> requirement(String manifest, String packageName) {
        Element project = parse(manifest);
        if (project == null)
            return Optional.empty();
        String groupId = packageName.substring(0, packageName.indexOf(':'));
        String artifactId = artifactId(packageName);
        Element managed = child(project, "dependencyManagement");
        return Stream.of(children(project, "parent"), dependencies(project), dependencies(managed))
            .flatMap(List::stream)
            .filter(e -> groupId.equals(text(e, "groupId")) && artifactId.equals(text(e, "artifactId")))
            .map(e -> text(e, "version"))
            .filter(version -> version != null)
            .map(version -> resolve(project, version))
            .filter(version -> version != null)
            .findFirst();
    }

    /** The section's dependency elements; none if the section (e.g. dependencyManagement) is absent. */
    private List<Element> dependencies(Element section) {
        if (section == null)
            return List.of();
        Element dependencies = child(section, "dependencies");
        return dependencies == null ? List.of() : children(dependencies, "dependency");
    }

    private String artifactId(String packageName) {
        return packageName.substring(packageName.indexOf(':') + 1);
    }

    /** ${x} from the pom's own properties, project.version or project.parent.version; null if it can't be resolved. */
    private String resolve(Element project, String version) {
        Matcher m = PROPERTY.matcher(version);
        if (!m.matches())
            return version;
        String name = m.group(1);
        String value = switch (name) {
            case "project.version" -> text(project, "version");
            case "project.parent.version" -> child(project, "parent") == null ? null : text(child(project, "parent"), "version");
            default -> child(project, "properties") == null ? null : text(child(project, "properties"), name);
        };
        return value == null || PROPERTY.matcher(value).find() ? null : value;
    }

    /** The root element, or null if this isn't well-formed XML. DTDs are refused: the pom is untrusted (XXE). */
    private Element parse(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml))).getDocumentElement();
        } catch (ParserConfigurationException | SAXException | IOException e) {
            return null;
        }
    }

    private List<Element> children(Element parent, String name) {
        return Stream.iterate(parent.getFirstChild(), node -> node != null, Node::getNextSibling)
            .filter(node -> node instanceof Element e && name.equals(e.getTagName()))
            .map(Element.class::cast)
            .toList();
    }

    private Element child(Element parent, String name) {
        List<Element> found = children(parent, name);
        return found.isEmpty() ? null : found.getFirst();
    }

    private String text(Element parent, String name) {
        Element e = child(parent, name);
        return e == null ? null : e.getTextContent().strip();
    }
}
