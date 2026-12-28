package org.mvel3.maven;

import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.ResolutionScope;

import java.nio.file.Path;
import java.util.List;

@Mojo(name = "test-compile", defaultPhase = LifecyclePhase.TEST_COMPILE,
      requiresDependencyResolution = ResolutionScope.TEST)
public class MvelTestCompileMojo extends AbstractMvelMojo {

    @Override
    protected Path getDefaultSourceRoot() {
        return project.getBasedir().toPath().resolve("src/test/mvel");
    }

    @Override
    protected Path getOutputDirectory() {
        return Path.of(project.getBuild().getTestOutputDirectory());
    }

    @Override
    protected List<String> getClasspathElements() throws org.apache.maven.artifact.DependencyResolutionRequiredException {
        return project.getTestClasspathElements();
    }
}
