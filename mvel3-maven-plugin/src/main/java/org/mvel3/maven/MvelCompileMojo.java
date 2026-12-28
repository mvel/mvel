package org.mvel3.maven;

import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.ResolutionScope;

import java.nio.file.Path;
import java.util.List;

@Mojo(name = "compile", defaultPhase = LifecyclePhase.COMPILE,
      requiresDependencyResolution = ResolutionScope.COMPILE)
public class MvelCompileMojo extends AbstractMvelMojo {

    @Override
    protected Path getDefaultSourceRoot() {
        return project.getBasedir().toPath().resolve("src/main/mvel");
    }

    @Override
    protected Path getOutputDirectory() {
        return Path.of(project.getBuild().getOutputDirectory());
    }

    @Override
    protected List<String> getClasspathElements() throws org.apache.maven.artifact.DependencyResolutionRequiredException {
        return project.getCompileClasspathElements();
    }
}
