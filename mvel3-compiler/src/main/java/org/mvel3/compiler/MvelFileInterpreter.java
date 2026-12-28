package org.mvel3.compiler;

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
import java.util.Set;

public class MvelFileInterpreter {

    private final Map<String, InterpretedClass> classRegistry = new LinkedHashMap<>();
    private final Map<String, Class<?>> loadedClasses = new LinkedHashMap<>();
    private final EvalContext projectContext;
    private final ProjectClassLoader projectLoader;

    public MvelFileInterpreter(ProjectCompilationResult compilationResult,
                               ClassFilter classFilter) {
        this.projectLoader = new ProjectClassLoader(getClass().getClassLoader());
        this.projectContext = new EvalContext(Map.of());
        projectContext.withClassLoader(projectLoader);
        if (classFilter != null) {
            projectContext.withClassFilter(classFilter);
        }
        if (compilationResult.metaModel() != null) {
            projectContext.withMetaModel(compilationResult.metaModel());
        }

        List<ParsedUnit> parsed = new ArrayList<>();
        for (MvelCompilationUnit unit : compilationResult.units()) {
            parsed.addAll(parseUnit(unit));
        }

        for (ParsedUnit pu : parsed) {
            projectContext.declareForwardType(pu.simpleName, pu.internalName);
        }

        for (ParsedUnit pu : parsed) {
            createClass(pu);
        }
    }

    private record ParsedUnit(String packageName, String simpleName, String fqn,
                               String internalName, String source,
                               Mvel3Parser.TypeDeclarationContext typeDecl,
                               Set<String> imports) {}

    private List<ParsedUnit> parseUnit(MvelCompilationUnit unit) {
        List<ParsedUnit> result = new ArrayList<>();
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

            for (Mvel3Parser.TypeDeclarationContext typeDecl : cu.typeDeclaration()) {
                String simpleName = extractSimpleName(typeDecl);
                if (simpleName != null) {
                    String fqn = packageName.isEmpty() ? simpleName : packageName + "." + simpleName;
                    String internalName = fqn.replace('.', '/');
                    result.add(new ParsedUnit(packageName, simpleName, fqn, internalName,
                            source, typeDecl, fileImports));
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to read: " + unit.mvelFile(), e);
        }
        return result;
    }

    private String extractSimpleName(Mvel3Parser.TypeDeclarationContext typeDecl) {
        if (typeDecl.classDeclaration() != null) {
            return typeDecl.classDeclaration().identifier().getText();
        } else if (typeDecl.recordDeclaration() != null) {
            return typeDecl.recordDeclaration().identifier().getText();
        }
        return null;
    }

    private void createClass(ParsedUnit pu) {
        EvalContext fileContext = new EvalContext(projectContext);

        List<String> modifiers = pu.typeDecl.classOrInterfaceModifier().stream()
                .map(org.antlr.v4.runtime.ParserRuleContext::getText).toList();
        org.antlr.v4.runtime.ParserRuleContext declaration = null;
        if (pu.typeDecl.classDeclaration() != null) {
            declaration = pu.typeDecl.classDeclaration();
        } else if (pu.typeDecl.recordDeclaration() != null) {
            declaration = pu.typeDecl.recordDeclaration();
        }
        if (declaration == null) {
            return;
        }

        InterpretedClass ic = InterpretedClass.forDeclaration(declaration, modifiers, fileContext, pu.source);
        classRegistry.put(pu.fqn, ic);
        loadedClasses.put(pu.fqn, ic.getType());
        projectLoader.register(pu.fqn, ic.getType());
        projectContext.declareClass(ic);
    }

    private static class ProjectClassLoader extends ClassLoader {
        private final Map<String, Class<?>> classes = new LinkedHashMap<>();

        ProjectClassLoader(ClassLoader parent) { super(parent); }

        void register(String name, Class<?> clazz) { classes.put(name, clazz); }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            Class<?> clazz = classes.get(name);
            if (clazz != null) return clazz;
            throw new ClassNotFoundException(name);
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
            Object[] ctorArgs = new Object[args.length + 1];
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
