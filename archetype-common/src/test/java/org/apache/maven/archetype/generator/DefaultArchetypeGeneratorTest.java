/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.archetype.generator;

import javax.inject.Inject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.apache.maven.archetype.ArchetypeGenerationRequest;
import org.apache.maven.archetype.ArchetypeGenerationResult;
import org.apache.maven.archetype.test.RepositorySessions;
import org.apache.maven.model.Model;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;
import org.codehaus.plexus.testing.PlexusTest;
import org.codehaus.plexus.util.FileUtils;
import org.codehaus.plexus.util.xml.XmlStreamReader;
import org.codehaus.plexus.util.xml.pull.XmlPullParserException;
import org.eclipse.aether.DefaultRepositorySystemSession;
import org.eclipse.aether.RepositorySystem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.codehaus.plexus.testing.PlexusExtension.getBasedir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@PlexusTest
public class DefaultArchetypeGeneratorTest {
    // archetypes prepared by antrun execution (see pom.xml) from src/test/archetypes
    private static final Archetype ARCHETYPE_BASIC = new Archetype("archetypes", "basic", "1.0");

    private static final Archetype ARCHETYPE_PARTIAL = new Archetype("archetypes", "partial", "1.0");

    private static final Archetype ARCHETYPE_SITE = new Archetype("archetypes", "site", "1.0");

    private static final Archetype ARCHETYPE_FILESET = new Archetype("archetypes", "fileset", "1.0");

    private static final Archetype ARCHETYPE_OLD = new Archetype("archetypes", "old", "1.0");

    private static final Archetype ARCHETYPE_FILESET_WITH_POSTCREATE_SCRIPT =
            new Archetype("archetypes", "fileset_with_postscript", "1.0");

    private static final String POM = "<project><modelVersion>4.0.0</modelVersion><groupId>${groupId}</groupId>"
            + "<artifactId>${artifactId}</artifactId><version>1</version><packaging>pom</packaging></project>";

    private static final Properties ADDITIONAL_PROPERTIES = new Properties();

    static {
        ADDITIONAL_PROPERTIES.setProperty("property-without-default-1", "file-value");
        ADDITIONAL_PROPERTIES.setProperty("property-without-default-2", "file-value");
        ADDITIONAL_PROPERTIES.setProperty("property-without-default-3", "file-value");
        ADDITIONAL_PROPERTIES.setProperty("property-without-default-4", "file-value");
        ADDITIONAL_PROPERTIES.setProperty("property-with-default-1", "file-value");
        ADDITIONAL_PROPERTIES.setProperty("property-with-default-2", "file-value");
        ADDITIONAL_PROPERTIES.setProperty("property-with-default-3", "file-value");
        ADDITIONAL_PROPERTIES.setProperty("property-with-default-4", "file-value");
        ADDITIONAL_PROPERTIES.setProperty("property_underscored_1", "prop1");
        ADDITIONAL_PROPERTIES.setProperty("property_underscored-2", "prop2");
    }

    private String localRepository;

    private String remoteRepository;

    @Inject
    private ArchetypeGenerator generator;

    @Inject
    private RepositorySystem repositorySystem;

    private String outputDirectory;

    private File projectDirectory;

    private void generateProjectFromArchetype(ArchetypeGenerationRequest request) throws Exception {
        ArchetypeGenerationResult result = new ArchetypeGenerationResult();

        generator.generateArchetype(request, result);

        if (result.getCause() != null) {
            throw result.getCause();
        }
    }

    private ArchetypeGenerationResult generateProjectFromArchetypeWithFailure(ArchetypeGenerationRequest request) {
        ArchetypeGenerationResult result = new ArchetypeGenerationResult();

        generator.generateArchetype(request, result);

        if (result.getCause() == null) {
            fail("Exception must be thrown.");
        }

        return result;
    }

    @Test
    public void testArchetypeNotDefined() {
        Archetype archetype = new Archetype("archetypes", null, "1.0");

        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-2", archetype);

        ArchetypeGenerationResult result = generateProjectFromArchetypeWithFailure(request);

        assertEquals("The archetype is not defined", result.getCause().getMessage(), "Exception not correct");
    }

    @Test
    public void testGenerateArchetypeCompleteWithoutParent() throws Exception {
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-4", ARCHETYPE_BASIC);

        FileUtils.forceDelete(projectDirectory);

        generateProjectFromArchetype(request);

        assertTemplateContent("src/main/java/file/value/package/App.java");
        assertTemplateContent("src/main/java/file/value/package/inner/package/App2.java");
        assertTemplateContent("src/main/c/file/value/package/App.c");
        assertTemplateContent("src/test/java/file/value/package/AppTest.java");
        assertTemplateContent("src/test/c/file/value/package/AppTest.c");
        assertTemplateContent("src/main/resources/App.properties");
        assertTemplateContent("src/main/resources/inner/dir/App2.properties");
        assertTemplateContent("src/main/mdo/App.mdo");
        assertTemplateContent("src/test/resources/AppTest.properties");
        assertTemplateContent("src/test/mdo/AppTest.mdo");

        Model model = readPom(new File(projectDirectory, "pom.xml"));
        assertNull(model.getParent());
        assertEquals("file-value", model.getGroupId());
        assertEquals("file-value", model.getArtifactId());
        assertEquals("file-value", model.getVersion());
    }

    @Test
    public void testGenerateArchetypeCompleteWithParent() throws Exception {
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-5", ARCHETYPE_BASIC);

        File projectFile = getProjectFile();
        File projectFileSample = getProjectSampleFile();
        copy(projectFileSample, projectFile);

        FileUtils.forceDelete(projectDirectory);

        generateProjectFromArchetype(request);

        Model model = readPom(new File(projectDirectory, "pom.xml"));
        assertEquals("org.apache.maven.archetype", model.getParent().getGroupId());
        assertEquals("test-generate-5-parent", model.getParent().getArtifactId());
        assertEquals("1.0-SNAPSHOT", model.getParent().getVersion());
        assertEquals("file-value", model.getGroupId());
        assertEquals("file-value", model.getArtifactId());
        assertEquals("file-value", model.getVersion());

        Model parentModel = readPom(projectFile);
        assertTrue(parentModel.getModules().contains("file-value"));
    }

    @Test
    public void testGenerateArchetypePartialOnChild() throws Exception {
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-8", ARCHETYPE_PARTIAL);

        File parentProjectFile = getProjectFile();
        File parentProjectFileSample = getProjectSampleFile();
        copy(parentProjectFileSample, parentProjectFile);

        File projectFile = new File(projectDirectory, "pom.xml");
        File projectFileSample = new File(projectDirectory, "pom.xml.sample");
        copy(projectFileSample, projectFile);

        FileUtils.forceDelete(new File(projectDirectory, "src"));

        generateProjectFromArchetype(request);

        Model model = readPom(projectFile);
        assertNotNull(model.getParent());
        assertEquals("org.apache.maven.archetype", model.getGroupId());
        assertEquals("file-value", model.getArtifactId());
        assertEquals("1.0-SNAPSHOT", model.getVersion());
        assertTrue(model.getModules().isEmpty());
        assertFalse(model.getDependencies().isEmpty());
        assertFalse(model.getBuild().getPlugins().isEmpty());
        assertFalse(model.getReporting().getPlugins().isEmpty());
    }

    @Test
    public void testGenerateArchetypePartialOnChildDontOverride() throws Exception {
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-9", ARCHETYPE_PARTIAL);

        File projectFile = new File(projectDirectory, "pom.xml");
        File projectFileSample = new File(projectDirectory, "pom.xml.sample");
        copy(projectFileSample, projectFile);

        FileUtils.forceDelete(new File(projectDirectory, "src"));

        generateProjectFromArchetype(request);

        Model model = readPom(projectFile);
        assertNotNull(model.getParent());
        assertEquals("org.apache.maven.archetype", model.getGroupId());
        assertEquals("file-value", model.getArtifactId());
        assertEquals("1.0-SNAPSHOT", model.getVersion());
        assertTrue(model.getModules().isEmpty());
        assertFalse(model.getDependencies().isEmpty());
        assertEquals("1.0", model.getDependencies().get(0).getVersion());
        assertFalse(model.getBuild().getPlugins().isEmpty());
        assertEquals("1.0", model.getBuild().getPlugins().get(0).getVersion());
        assertFalse(model.getReporting().getPlugins().isEmpty());
        assertEquals("1.0", model.getReporting().getPlugins().get(0).getVersion());
    }

    @Test
    public void testGenerateArchetypePartialOnParent() throws Exception {
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-7", ARCHETYPE_PARTIAL);

        File projectFile = new File(outputDirectory, "pom.xml");
        File projectFileSample = new File(outputDirectory, "pom.xml.sample");
        copy(projectFileSample, projectFile);

        FileUtils.forceDelete(new File(outputDirectory, "src"));

        generateProjectFromArchetype(request);

        Model model = readPom(getProjectFile());
        assertNull(model.getParent());
        assertEquals("org.apache.maven.archetype", model.getGroupId());
        assertEquals("test-generate-7", model.getArtifactId());
        assertEquals("1.0-SNAPSHOT", model.getVersion());
        assertTrue(model.getModules().isEmpty());
        assertFalse(model.getBuild().getPlugins().isEmpty());
    }

    @Test
    public void testGenerateArchetypePartialWithoutPoms() throws Exception {
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-6", ARCHETYPE_PARTIAL);

        File projectFile = new File(projectDirectory, "pom.xml");

        FileUtils.forceDelete(projectDirectory);

        generateProjectFromArchetype(request);

        Model model = readPom(projectFile);
        assertNull(model.getParent());
        assertEquals("file-value", model.getGroupId());
        assertEquals("file-value", model.getArtifactId());
        assertEquals("file-value", model.getVersion());
    }

    @Test
    public void testGenerateArchetypeSite() throws Exception {
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-10", ARCHETYPE_SITE);

        File projectFile = new File(projectDirectory, "pom.xml");

        FileUtils.forceDelete(projectDirectory);

        generateProjectFromArchetype(request);

        assertTemplateContent("src/site/site.xml");
        assertTemplateContent("src/site/apt/test.apt");

        Model model = readPom(projectFile);
        assertNull(model.getParent());
        assertEquals("file-value", model.getGroupId());
        assertEquals("file-value", model.getArtifactId());
        assertEquals("file-value", model.getVersion());
    }

    @Test
    public void testGenerateFileSetArchetype() throws Exception {
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-12", ARCHETYPE_FILESET);

        FileUtils.forceDelete(projectDirectory);

        generateProjectFromArchetype(request);

        assertFileSetArchetypeGenerated();
        // Verify the root project POM generated from the fileset archetype.
        Model rootModel = readPom(new File(projectDirectory, "pom.xml"));
        assertEquals("file-value", rootModel.getGroupId());
        assertEquals("file-value", rootModel.getArtifactId());
        assertEquals("file-value", rootModel.getVersion());
        assertEquals("pom", rootModel.getPackaging());

        // GH-274: a module directory name ("openapi") that contains the fileSet directory's own
        // name ("api") as a substring must not corrupt the output path of files in that fileSet.
        assertTemplateCopiedWithFileSetArchetype("openapi/api/index.ts");

        assertTemplateContentGeneratedWithFileSetArchetype(
                "subproject/subsubproject/src/main/java/file/value/package/"
                        + "M_subsubproject_prop1Testprop2file-value.java",
                "subsubproject");

        // Module "demoapi" has a fileSet directory "api" that is also a substring of the module's own
        // directory name, e.g. "demoapi" contains "api" (see GitHub issue #274).
        assertTemplateContentGeneratedWithFileSetArchetype("demoapi/api/Marker.properties", "demoapi");

        Model model = readPom(new File(projectDirectory, "demoapi/pom.xml"));
        assertNotNull(model.getParent());
        assertEquals("file-value", model.getParent().getGroupId());
        assertEquals("file-value", model.getParent().getArtifactId());
        assertEquals("file-value", model.getParent().getVersion());
        assertEquals("file-value", model.getGroupId());
        assertEquals("demoapi", model.getArtifactId());
        assertEquals("file-value", model.getVersion());
    }

    @Test
    public void testGenerateOldArchetype() throws Exception {
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-11", ARCHETYPE_OLD);

        File projectFile = new File(projectDirectory, "pom.xml");

        FileUtils.forceDelete(projectDirectory);

        generateProjectFromArchetype(request);

        assertTemplateContentGeneratedWithOldArchetype("src/main/java/file/value/package/App.java");
        assertTemplateContentGeneratedWithOldArchetype("src/main/resources/App.properties");
        assertTemplateContentGeneratedWithOldArchetype("src/site/site.xml");

        Model model = readPom(projectFile);
        assertNull(model.getParent());
        assertEquals("file-value", model.getGroupId());
        assertEquals("file-value", model.getArtifactId());
        assertEquals("file-value", model.getVersion());
    }

    @Test
    public void testPropertiesNotDefined() {
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("generate-3", ARCHETYPE_BASIC);

        request.setProperties(new Properties());

        ArchetypeGenerationResult result = generateProjectFromArchetypeWithFailure(request);

        String message = result.getCause().getMessage();
        assertTrue(message.startsWith("Archetype archetypes:basic:1.0 is not configured"), message);
        assertTrue(message.endsWith("Property property-without-default-4 is missing."), message);
    }

    @Test
    public void testGenerateArchetypeWithPostScriptIncluded() throws Exception {
        ArchetypeGenerationRequest request =
                createArchetypeGenerationRequest("generate-13", ARCHETYPE_FILESET_WITH_POSTCREATE_SCRIPT);

        FileUtils.forceDelete(projectDirectory);

        generateProjectFromArchetype(request);

        assertFileSetArchetypeGenerated();

        File templateFile = new File(projectDirectory, "src/main/java/file/value/package/ToDelete.java");
        assertFalse(templateFile.exists(), templateFile + " should have been removed (by post-generate.groovy script");
    }

    @Test
    public void testFileOutsideProjectDirectory(@TempDir Path tempDir) throws Exception {
        String descriptor = "<archetype-descriptor name='outside'><fileSets><fileSet><directory></directory>"
                + "<includes><include>**/*.txt</include></includes></fileSet></fileSets></archetype-descriptor>";
        Path archetype = createArchetype(
                tempDir, "META-INF/maven/archetype-metadata.xml", descriptor, "archetype-resources/../outside.txt");

        assertNotGenerated(tempDir, archetype, "outside.txt");
    }

    @Test
    public void testModuleOutsideProjectDirectory(@TempDir Path tempDir) throws Exception {
        String descriptor = "<archetype-descriptor name='outside'><modules>"
                + "<module id='outside' dir='../outside' name='outside'/></modules></archetype-descriptor>";
        Path archetype = createArchetype(
                tempDir, "META-INF/maven/archetype-metadata.xml", descriptor, "archetype-resources/../outside/pom.xml");

        assertNotGenerated(tempDir, archetype, "outside");
    }

    @Test
    public void testFileOutsideProjectDirectoryOldArchetype(@TempDir Path tempDir) throws Exception {
        String descriptor = "<archetype><id>outside</id><resources>"
                + "<resource filtered='false'>../outside.txt</resource></resources></archetype>";
        Path archetype = createArchetype(
                tempDir, "META-INF/maven/archetype.xml", descriptor, "archetype-resources/../outside.txt");

        assertNotGenerated(tempDir, archetype, "outside.txt");
    }

    @Test
    public void testSourceDirectoryOutsideProjectDirectoryOldArchetype(@TempDir Path tempDir) throws Exception {
        String pom = "<project><modelVersion>4.0.0</modelVersion><groupId>${groupId}</groupId>"
                + "<artifactId>${artifactId}</artifactId><version>1</version>"
                + "<build><sourceDirectory>../outside</sourceDirectory></build></project>";
        Path archetype = createArchetype(
                tempDir,
                "META-INF/maven/archetype.xml",
                "<archetype><id>outside</id></archetype>",
                "archetype-resources/pom.xml",
                pom);

        assertNotGenerated(tempDir, archetype, "outside");
    }

    private static Path createArchetype(Path directory, String descriptorName, String descriptor, String resource)
            throws IOException {
        return createArchetype(directory, descriptorName, descriptor, resource, POM);
    }

    private static Path createArchetype(
            Path directory, String descriptorName, String descriptor, String resource, String content)
            throws IOException {
        // not in the temporary directory: the generator keeps the jar open, so Windows can't delete it
        Path archetype = Paths.get(getBasedir(), "target", directory.getFileName() + ".jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(archetype))) {
            Map<String, String> entries = new LinkedHashMap<>();
            entries.put(descriptorName, descriptor);
            entries.put("archetype-resources/pom.xml", POM);
            entries.put(resource, content);
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                out.putNextEntry(new JarEntry(entry.getKey()));
                out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return archetype;
    }

    private void assertNotGenerated(Path directory, Path archetype, String name) throws IOException {
        Path output = Files.createDirectory(directory.resolve("output"));
        ArchetypeGenerationRequest request = createArchetypeGenerationRequest("outside", ARCHETYPE_BASIC);
        request.setOutputDirectory(output.toString());
        ArchetypeGenerationResult result = new ArchetypeGenerationResult();

        generator.generateArchetype(request, archetype.toFile(), result);

        assertFalse(Files.exists(output.resolve(name)), name + " generated");
        assertNotNull(result.getCause());
        assertTrue(
                result.getCause().getMessage().contains("outside the project directory"),
                result.getCause().getMessage());
    }

    /** Asserts the output shared by the generated fileset archetypes. */
    private void assertFileSetArchetypeGenerated() throws Exception {
        assertTemplateContentGeneratedWithFileSetArchetype("src/main/java/file/value/package/App.java", "file-value");
        assertTemplateContentGeneratedWithFileSetArchetype(
                "src/main/java/file/value/package/inner/package/App2.java", "file-value");

        assertTemplateCopiedWithFileSetArchetype("src/main/java/file/value/package/App.ogg");

        assertTemplateContentGeneratedWithFileSetArchetype("src/main/resources/App.properties", "file-value");
        assertTemplateContentGeneratedWithFileSetArchetype("src/main/resources/file-value/touch.txt", "file-value");
        assertTemplateContentGeneratedWithFileSetArchetype(
                "src/main/resources/file-value/touch_root.txt", "file-value");

        assertTemplateCopiedWithFileSetArchetype("src/main/resources/some-dir/App.png");

        assertTemplateContentGeneratedWithFileSetArchetype("src/site/site.xml", "file-value");
        assertTemplateContentGeneratedWithFileSetArchetype("src/site/apt/usage.apt", "file-value");
        assertTemplateContentGeneratedWithFileSetArchetype(".classpath", "file-value");
        assertTemplateContentGeneratedWithFileSetArchetype("profiles.xml", "file-value");

        Model model = readPom(new File(projectDirectory, "pom.xml"));
        assertNull(model.getParent());
        assertEquals("file-value", model.getGroupId());
        assertEquals("file-value", model.getArtifactId());
        assertEquals("file-value", model.getVersion());

        assertTemplateContentGeneratedWithFileSetArchetype(
                "subproject/src/main/java/file/value/package/App.java", "subproject");

        model = readPom(new File(projectDirectory, "subproject/pom.xml"));
        assertNotNull(model.getParent());
        assertEquals("file-value", model.getParent().getGroupId());
        assertEquals("file-value", model.getParent().getArtifactId());
        assertEquals("file-value", model.getParent().getVersion());
        assertEquals("file-value", model.getGroupId());
        assertEquals("subproject", model.getArtifactId());
        assertEquals("file-value", model.getVersion());

        assertTemplateContentGeneratedWithFileSetArchetype(
                "subproject/subsubproject/src/main/java/file/value/package/App.java", "subsubproject");

        assertTemplateContentGeneratedWithFileSetArchetype(
                "subproject/subsubproject/src/main/java/file/value/package/"
                        + "file-value/inner/subsubproject/innest/Somefile-valueClasssubsubproject.java",
                "subsubproject");

        assertTemplateContentGeneratedWithFileSetArchetype(
                "subproject/subsubproject/src/main/java/file/value/package/ArbitraryProperty-file-value.java",
                "subsubproject");

        // Test that undefined properties are safely ignored (and skipped)
        assertTemplateContentGeneratedWithFileSetArchetype(
                "subproject/subsubproject/src/main/java/file/value/package/"
                        + "SkipsUndefinedProperty-__undefined-property__-file-value.java",
                "subsubproject");

        model = readPom(new File(projectDirectory, "subproject/subsubproject/pom.xml"));
        assertNotNull(model.getParent());
        assertEquals("file-value", model.getParent().getGroupId());
        assertEquals("subproject", model.getParent().getArtifactId());
        assertEquals("file-value", model.getParent().getVersion());
        assertEquals("file-value", model.getGroupId());
        assertEquals("subsubproject", model.getArtifactId());
        assertEquals("file-value", model.getVersion());
    }

    @BeforeEach
    protected void setUp() {
        File repositories = new File(getBasedir(), "target/test-classes/repositories");
        localRepository = new File(repositories, "local").toString();
        remoteRepository = new File(repositories, "central").toURI().toString();
    }

    private ArchetypeGenerationRequest createArchetypeGenerationRequest(String project, Archetype archetype) {
        outputDirectory = getBasedir() + "/target/test-classes/projects/" + project;

        projectDirectory = new File(outputDirectory, "file-value");

        ArchetypeGenerationRequest request = new ArchetypeGenerationRequest();
        request.setArchetypeRepository(remoteRepository);
        request.setOutputDirectory(outputDirectory);

        request.setArchetypeGroupId(archetype.groupId);
        request.setArchetypeArtifactId(archetype.artifactId);
        request.setArchetypeVersion(archetype.version);

        request.setGroupId("file-value");
        request.setArtifactId("file-value");
        request.setVersion("file-value");
        request.setPackage("file.value.package");

        request.setProperties(ADDITIONAL_PROPERTIES);

        DefaultRepositorySystemSession repositorySession =
                RepositorySessions.withLocalRepository(repositorySystem, new File(localRepository));

        request.setRepositorySession(repositorySession);
        return request;
    }

    private void assertTemplateContent(final String template) throws IOException {
        Properties properties = loadProperties(template);
        assertEquals("file-value", properties.getProperty("groupId"));
        assertEquals("file-value", properties.getProperty("artifactId"));
        assertEquals("file-value", properties.getProperty("version"));
        assertEquals("file.value.package", properties.getProperty("package"));
        assertEquals("file-value", properties.getProperty("property-with-default-1"));
        assertEquals("file-value", properties.getProperty("property-with-default-2"));
        assertEquals("file-value", properties.getProperty("property-with-default-3"));
        assertEquals("file-value", properties.getProperty("property-with-default-4"));
        assertEquals("file-value", properties.getProperty("property-without-default-1"));
        assertEquals("file-value", properties.getProperty("property-without-default-2"));
        assertEquals("file-value", properties.getProperty("property-without-default-3"));
        assertEquals("file-value", properties.getProperty("property-without-default-4"));
    }

    private void assertTemplateContentGeneratedWithFileSetArchetype(String template, String artifactId)
            throws IOException {
        Properties properties = loadProperties(template);
        assertEquals("file-value", properties.getProperty("groupId"));
        assertEquals(artifactId, properties.getProperty("artifactId"));
        assertEquals("file-value", properties.getProperty("version"));
        assertEquals("file.value.package", properties.getProperty("package"));
        assertEquals("file/value/package", properties.getProperty("packageInPathFormat"));
    }

    private void assertTemplateContentGeneratedWithOldArchetype(final String template) throws IOException {
        Properties properties = loadProperties(template);
        assertEquals("file-value", properties.getProperty("groupId"));
        assertEquals("file-value", properties.getProperty("artifactId"));
        assertEquals("file-value", properties.getProperty("version"));
        assertEquals("file.value.package", properties.getProperty("package"));
    }

    private void assertTemplateCopiedWithFileSetArchetype(String template) throws IOException {
        Properties properties = loadProperties(template);
        assertEquals("${groupId}", properties.getProperty("groupId"));
        assertEquals("${artifactId}", properties.getProperty("artifactId"));
        assertEquals("${version}", properties.getProperty("version"));
        assertEquals("${package}", properties.getProperty("package"));
        assertEquals("${packageInPathFormat}", properties.getProperty("packageInPathFormat"));
    }

    private void copy(final File in, final File out) throws IOException {
        Files.copy(in.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private Properties loadProperties(File propertyFile) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(propertyFile.toPath())) {
            properties.load(in);
            return properties;
        }
    }

    private Properties loadProperties(final String template) throws IOException {
        File templateFile = new File(projectDirectory, template);
        if (!templateFile.exists()) {
            fail("Missing File: " + templateFile);
        }

        return loadProperties(templateFile);
    }

    private File getProjectFile() {
        return new File(outputDirectory, "/pom.xml");
    }

    private File getProjectSampleFile() {
        return new File(outputDirectory, "/pom.xml.sample");
    }

    private Model readPom(final File pomFile) throws IOException, XmlPullParserException {
        try (Reader pomReader = new XmlStreamReader(pomFile)) {
            MavenXpp3Reader reader = new MavenXpp3Reader();

            return reader.read(pomReader);
        }
    }

    private static class Archetype {
        final String groupId;

        final String artifactId;

        final String version;

        Archetype(String groupId, String artifactId, String version) {
            this.groupId = groupId;
            this.artifactId = artifactId;
            this.version = version;
        }
    }
}
