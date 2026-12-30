package org.mvel3.compiler.testprocessor;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedSourceVersion;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.tools.FileObject;
import javax.tools.StandardLocation;
import java.io.IOException;
import java.io.Writer;
import java.util.Set;

@SupportedAnnotationTypes("org.mvel3.compiler.testprocessor.GenerateHelper")
@SupportedSourceVersion(SourceVersion.RELEASE_17)
public class ResourceProcessor extends AbstractProcessor {

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (roundEnv.processingOver()) return false;
        for (Element element : roundEnv.getElementsAnnotatedWith(GenerateHelper.class)) {
            try {
                FileObject resource = processingEnv.getFiler().createResource(
                        StandardLocation.CLASS_OUTPUT, "", "META-INF/services/com.example.Spi");
                try (Writer writer = resource.openWriter()) {
                    writer.write(((TypeElement) element).getQualifiedName().toString());
                }
            } catch (IOException e) {
                // ignore duplicates in multi-round
            }
        }
        return true;
    }
}
