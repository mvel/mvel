package org.mvel3.compiler.testprocessor;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedSourceVersion;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.tools.JavaFileObject;
import java.io.IOException;
import java.io.Writer;
import java.util.Set;

@SupportedAnnotationTypes("org.mvel3.compiler.testprocessor.GenerateHelper")
@SupportedSourceVersion(SourceVersion.RELEASE_17)
public class GeneratingProcessor extends AbstractProcessor {

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        for (Element element : roundEnv.getElementsAnnotatedWith(GenerateHelper.class)) {
            String className = element.getSimpleName() + "Helper";
            PackageElement pkg = processingEnv.getElementUtils().getPackageOf(element);
            String packageName = pkg.getQualifiedName().toString();
            String fqn = packageName.isEmpty() ? className : packageName + "." + className;

            try {
                JavaFileObject file = processingEnv.getFiler().createSourceFile(fqn, element);
                try (Writer writer = file.openWriter()) {
                    if (!packageName.isEmpty()) {
                        writer.write("package " + packageName + ";\n\n");
                    }
                    writer.write("public class " + className + " {\n");
                    writer.write("    public static String help() {\n");
                    writer.write("        return \"Helper for " + element.getSimpleName() + "\";\n");
                    writer.write("    }\n");
                    writer.write("}\n");
                }
            } catch (IOException e) {
                processingEnv.getMessager().printMessage(
                        javax.tools.Diagnostic.Kind.ERROR, "Failed to generate: " + e.getMessage(), element);
            }
        }
        return false;
    }
}
