package org.mvel3.compiler;

import org.antlr.v4.runtime.ParserRuleContext;
import org.mvel3.ClassFilter;
import org.mvel3.interpreter.EvalContext;
import org.mvel3.interpreter.InterpretedClass;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Mvel3Parser;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MvelFileInterpreter {

    private final Map<String, InterpretedClass> classRegistry = new LinkedHashMap<>();
    private final Map<String, Class<?>>         loadedClasses = new LinkedHashMap<>();

    public MvelFileInterpreter(ProjectCompilationResult compilationResult,
                               ClassFilter classFilter) {
        java.util.Set<String>         allImports   = new java.util.LinkedHashSet<>();
        List<InterpretedClass.InFile> declarations = new ArrayList<>();
        for (MvelCompilationUnit unit : compilationResult.units()) {
            declarations.addAll(parseUnit(unit, allImports));
        }

        EvalContext projectContext = new EvalContext(Map.of(),
                                                     List.of(new org.mvel3.interpreter.MapPropertyResolver(),
                                                             new org.mvel3.interpreter.ReflectivePropertyResolver()),
                                                     allImports);
        projectContext.withClassLoader(getClass().getClassLoader());
        if (classFilter != null) {
            projectContext.withClassFilter(classFilter);
            for (String imp : allImports) {
                if (!imp.endsWith(".*")) {
                    projectContext.resolveClass(imp.substring(imp.lastIndexOf('.') + 1));
                }
            }
        }
        if (compilationResult.metaModel() != null) {
            projectContext.withMetaModel(compilationResult.metaModel());
        }

        for (InterpretedClass declared : InterpretedClass.declareAll(declarations, projectContext)) {
            classRegistry.put(declared.getName(), declared);
            loadedClasses.put(declared.getName(), declared.getType());
        }
    }

    private static List<InterpretedClass.InFile> parseUnit(MvelCompilationUnit unit,
                                                           java.util.Set<String> imports) {
        List<InterpretedClass.InFile> result = new ArrayList<>();
        try {
            String source = Files.readString(unit.mvelFile());
            Mvel3Parser.CompilationunitContext cu =
                    Antlr4MvelParser.parseCompilationUnitAsAntlrAST(source).compilationunit();
            for (Mvel3Parser.ImportDeclarationContext imp : cu.importDeclaration()) {
                String name = imp.qualifiedName().getText();
                if (imp.MUL() != null) {
                    imports.add(name + ".*");
                } else {
                    imports.add(name);
                }
            }
            for (Mvel3Parser.TypeDeclarationContext typeDecl : cu.typeDeclaration()) {
                ParserRuleContext declaration = typeDecl.classDeclaration() != null
                                                ? typeDecl.classDeclaration() : typeDecl.recordDeclaration();
                if (declaration == null) {
                    continue;
                }
                String simpleName = declaration.getRuleContext(Mvel3Parser.IdentifierContext.class, 0).getText();
                String name       = unit.packageName().isEmpty() ? simpleName : unit.packageName() + "." + simpleName;
                List<String> modifiers = typeDecl.classOrInterfaceModifier().stream()
                                                 .map(ParserRuleContext::getText).toList();
                result.add(new InterpretedClass.InFile(name, declaration, modifiers, source));
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to read: " + unit.mvelFile(), e);
        }
        return result;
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
            Class<?>         clazz    = loadClass(className);
            InterpretedClass ic       = classRegistry.get(className);
            Object[]         ctorArgs = new Object[args.length + 1];
            ctorArgs[0] = ic;
            System.arraycopy(args, 0, ctorArgs, 1, args.length);
            for (java.lang.reflect.Constructor<?> ctor : clazz.getConstructors()) {
                if (ctor.getParameterCount() == ctorArgs.length) {
                    return ctor.newInstance(ctorArgs);
                }
            }
            throw new IllegalArgumentException("No constructor with " + args.length
                                               + " arg(s) on " + className);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("Class not found: " + className, e);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new RuntimeException(e.getCause());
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
