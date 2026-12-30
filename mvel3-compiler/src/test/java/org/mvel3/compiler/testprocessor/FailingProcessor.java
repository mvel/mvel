package org.mvel3.compiler.testprocessor;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedSourceVersion;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import java.util.Set;

@SupportedAnnotationTypes("org.mvel3.compiler.testprocessor.GenerateHelper")
@SupportedSourceVersion(SourceVersion.RELEASE_17)
public class FailingProcessor extends AbstractProcessor {

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (!roundEnv.processingOver() && !roundEnv.getElementsAnnotatedWith(GenerateHelper.class).isEmpty()) {
            throw new RuntimeException("Processor intentionally failed");
        }
        return true;
    }
}
