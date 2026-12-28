package org.mvel3.compiler;

import org.mvel3.ClassFilter;
import org.mvel3.interpreter.EvalContext;
import org.mvel3.interpreter.InterpretedClass;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Mvel3Parser;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class MvelFileInterpreter {

    private final Map<String, InterpretedClass> classRegistry = new LinkedHashMap<>();
    private final Map<String, Class<?>> loadedClasses = new LinkedHashMap<>();
    private final EvalContext projectContext;

    public MvelFileInterpreter(ProjectCompilationResult compilationResult,
                               ClassFilter classFilter) {
        this.projectContext = new EvalContext(Map.of());
        if (classFilter != null) {
            projectContext.withClassFilter(classFilter);
        }
        if (compilationResult.metaModel() != null) {
            projectContext.withMetaModel(compilationResult.metaModel());
        }

        for (MvelCompilationUnit unit : compilationResult.units()) {
            processUnit(unit);
        }
    }

    private void processUnit(MvelCompilationUnit unit) {
        try {
            String source = Files.readString(unit.mvelFile());
            Mvel3Parser.MvelCompilationUnitContext tree =
                    Antlr4MvelParser.parseCompilationUnitAsAntlrAST(source);

            String packageName = unit.packageName();
            Mvel3Parser.CompilationunitContext cu = tree.compilationunit();

            Set<String> fileImports = new java.util.LinkedHashSet<>();
            for (Mvel3Parser.ImportDeclarationContext imp : cu.importDeclaration()) {
                String importName = imp.qualifiedName().getText();
                if (imp.MUL() != null) {
                    fileImports.add(importName + ".*");
                } else {
                    fileImports.add(importName);
                }
            }

            EvalContext fileContext = new EvalContext(Map.of(),
                    new java.util.ArrayList<>(java.util.List.of(
                            new org.mvel3.interpreter.MapPropertyResolver(),
                            new org.mvel3.interpreter.ReflectivePropertyResolver())),
                    fileImports);

            for (Mvel3Parser.TypeDeclarationContext typeDecl : cu.typeDeclaration()) {
                processTypeDeclaration(typeDecl, packageName, fileContext, source);
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to read: " + unit.mvelFile(), e);
        }
    }

    private void processTypeDeclaration(Mvel3Parser.TypeDeclarationContext typeDecl,
                                        String packageName, EvalContext ctx, String source) {
        List<String> modifiers = typeDecl.classOrInterfaceModifier().stream()
                .map(org.antlr.v4.runtime.ParserRuleContext::getText).toList();
        String simpleName = null;
        org.antlr.v4.runtime.ParserRuleContext declaration = null;
        if (typeDecl.classDeclaration() != null) {
            declaration = typeDecl.classDeclaration();
            simpleName = typeDecl.classDeclaration().identifier().getText();
        } else if (typeDecl.recordDeclaration() != null) {
            declaration = typeDecl.recordDeclaration();
            simpleName = typeDecl.recordDeclaration().identifier().getText();
        }
        if (declaration != null) {
            InterpretedClass ic = InterpretedClass.forDeclaration(declaration, modifiers, ctx, source);
            String fqn = packageName.isEmpty() ? simpleName : packageName + "." + simpleName;
            classRegistry.put(fqn, ic);
            loadedClasses.put(fqn, ic.getType());
            projectContext.declareClass(ic);
        }
    }

    public Class<?> loadClass(String fqn) throws ClassNotFoundException {
        Class<?> clazz = loadedClasses.get(fqn);
        if (clazz == null) {
            throw new ClassNotFoundException("No interpreted class: " + fqn);
        }
        return clazz;
    }

    public Object instantiate(String className, Object... args) {
        try {
            Class<?> clazz = loadClass(className);
            InterpretedClass ic = classRegistry.get(className);
            if (args.length == 0) {
                return clazz.getConstructors()[0].newInstance(ic);
            }
            Object[] ctorArgs = new Object[args.length + 1];
            ctorArgs[0] = ic;
            System.arraycopy(args, 0, ctorArgs, 1, args.length);
            return clazz.getConstructors()[0].newInstance(ctorArgs);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("Class not found: " + className, e);
        } catch (Exception e) {
            throw new RuntimeException("Failed to instantiate " + className, e);
        }
    }

    public Object invoke(String className, String methodName, Object... args) {
        Object instance = instantiate(className);
        return invokeOn(instance, methodName, args);
    }

    public Object invokeOn(Object instance, String methodName, Object... args) {
        try {
            for (Method method : instance.getClass().getMethods()) {
                if (method.getName().equals(methodName)
                        && method.getParameterCount() == args.length) {
                    return method.invoke(instance, args);
                }
            }
            throw new NoSuchMethodException(methodName + " with "
                    + args.length + " arg(s) on " + instance.getClass().getName());
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke " + methodName, e);
        }
    }

    Map<String, Class<?>> getLoadedClasses() {
        return Map.copyOf(loadedClasses);
    }
}
