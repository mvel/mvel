/*
 * Copyright 2021 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * 
 * Borrowed from MVEL, under the ASL2.0 license.
 *  
 */

package org.mvel3;

import org.mvel3.MVELBuilder.ContentBuilder;
import org.mvel3.MVELBuilder.TypesBuilderCollector;
import org.mvel3.parser.antlr4.MvelValidation;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MVEL {

    private static final MVEL COMPILED_INSTANCE    = new MVEL(false);
    private static final MVEL INTERPRETED_INSTANCE = new MVEL(true);

    @Deprecated(forRemoval = true)
    public static final MVEL COMPILED    = COMPILED_INSTANCE;
    @Deprecated(forRemoval = true)
    public static final MVEL INTERPRETED = INTERPRETED_INSTANCE;

    private final boolean interpreted;

    public MVEL() {
        this(false);
    }

    @Deprecated(forRemoval = true)
    public MVEL(boolean interpreted) {
        this.interpreted = interpreted;
    }

    public boolean isInterpreted() {
        return interpreted;
    }

    private static MVEL instance(Mode mode) {
        return mode == Mode.INTERPRETED ? INTERPRETED_INSTANCE : COMPILED_INSTANCE;
    }


    public <T, K, R> MVELBuilder<T, K, R> content(String content) {
        MVELBuilder<T, K, R> builder = new MVELBuilder<>();
        return builder;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <V> MVELBuilder.WithBuilder<Map<String, V>> map() {
        return new MVELBuilder.WithBuilder(ContextType.MAP, Declaration.of(MVELBuilder.CONTEXT_NAME, Type.MAP), null);
    }

    public static <V> MVELBuilder.WithBuilder<Map<String, V>> map(TypesBuilderCollector types) {
        return map(types.toArray());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <V> MVELBuilder.WithBuilder<Map<String, V>> map(Declaration<?>... types) {
        return new MVELBuilder.WithBuilder(ContextType.MAP, Declaration.of(MVELBuilder.CONTEXT_NAME, Type.MAP), types);
    }

    public static <V> MVELBuilder.WithBuilder<List<V>> list(TypesBuilderCollector types) {
        return list(types.toArray());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <V> MVELBuilder.WithBuilder<List<V>> list(Declaration<?>... types) {
        return new MVELBuilder.WithBuilder(ContextType.LIST, Declaration.of(MVELBuilder.CONTEXT_NAME, Type.LIST), types);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <C> MVELBuilder.WithBuilder<C> pojo(Class<? extends C> cls) {
        return new MVELBuilder.WithBuilder(ContextType.POJO, Declaration.of(MVELBuilder.CONTEXT_NAME, Type.type(cls)), null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <C> MVELBuilder.WithBuilder<C> pojo(Type type) {
        return new MVELBuilder.WithBuilder(ContextType.POJO, Declaration.of(MVELBuilder.CONTEXT_NAME, type), null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <C> MVELBuilder.WithBuilder<C> pojo(Class<? extends C> cls, TypesBuilderCollector types) {
        return new MVELBuilder.WithBuilder(ContextType.POJO, Declaration.of(MVELBuilder.CONTEXT_NAME, Type.type(cls)), types.toArray());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <V> MVELBuilder.WithBuilder<V> pojo(Class<? extends V> cls, Declaration<?> type, Declaration<?>... types) {
        Declaration<?>[] merged = new Declaration[types.length + 1];
        merged[0] = type;
        System.arraycopy(types, 0, merged, 1, types.length);
        return new MVELBuilder.WithBuilder(ContextType.POJO, Declaration.of(MVELBuilder.CONTEXT_NAME, Type.type(cls)), merged);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <W> MVELBuilder.OutBuilder<Void, W> with(Class<W> cls) {
        return new MVELBuilder.OutBuilder(ContextType.NONE, Declaration.of(MVELBuilder.CONTEXT_NAME, Type.VOID));
    }

    public <C, W, O> Evaluator<C, W, O> compile(CompilerParameters<C, W, O> evalInfo) {
        MVELCompiler       compiler = new MVELCompiler();
        Evaluator<C, W, O> eval     = compiler.compile(evalInfo);
        return eval;
    }

    public <V, R> Evaluator<Map<String, V>, Void, R> compileMapBlock(final String content, final Class<R> outClass, final Set<String> imports, final Map<String, Type<?>> types) {
        return compileMapBlock(content, outClass, imports, types, new ClassManager(), ClassLoader.getSystemClassLoader());
    }

    public <V, R> Evaluator<Map<String, V>, Void, R> compileMapBlock(final String content, final Class<R> outClass, final Set<String> imports, final Map<String, Type<?>> types,
                                                                     ClassManager clsManager, ClassLoader classLoader) {

        Evaluator<Map<String, V>, Void, R> evaluator = MVEL.<V>map(Declaration.from(types))
                                                           .<R>out(outClass)
                                                           .block(content)
                                                           .imports(imports)
                                                           .classManager(clsManager)
                                                           .classLoader(classLoader)
                                                           .compile();

        return evaluator;
    }

    public <V, R> Evaluator<Map<String, V>, Void, R> compileMapExpression(final String content, final Class<R> outClass, final Set<String> imports, final Map<String, Type<?>> types) {
        return compileMapExpression(content, outClass, imports, types, new ClassManager(), ClassLoader.getSystemClassLoader());
    }

    public <V, R> Evaluator<Map<String, V>, Void, R> compileMapExpression(final String content, final Class<R> outClass, final Set<String> imports, final Map<String, Type<?>> types,
                                                                          ClassManager clsManager, ClassLoader classLoader) {

        Evaluator<Map<String, V>, Void, R> evaluator = MVEL.<V>map(Declaration.from(types))
                                                           .<R>out(outClass)
                                                           .expression(content)
                                                           .imports(imports)
                                                           .classManager(clsManager)
                                                           .classLoader(classLoader)
                                                           .compile();

        return evaluator;
    }

    public <V, R> Evaluator<List<V>, Void, R> compileListBlock(final String content, Class<R> outClass, final Set<String> imports, final Declaration<V>[] types) {
        return compileListBlock(content, outClass, imports, types, new ClassManager(), ClassLoader.getSystemClassLoader());
    }

    public <V, R> Evaluator<List<V>, Void, R> compileListBlock(final String content, Class<R> outClass, final Set<String> imports, final Declaration<V>[] types,
                                                               ClassManager clsManager, ClassLoader classLoader) {

        Evaluator<List<V>, Void, R> evaluator = MVEL.<V>list(types)
                                                    .<R>out(outClass)
                                                    .block(content)
                                                    .imports(imports)
                                                    .classManager(clsManager)
                                                    .classLoader(classLoader)
                                                    .compile();

        return evaluator;
    }


    public <V, R> Evaluator<List<V>, Void, R> compileListExpression(final String content, Class<R> outClass, final Set<String> imports, final Declaration<V>[] types) {
        return compileListExpression(content, outClass, imports, types, new ClassManager(), ClassLoader.getSystemClassLoader());
    }

    public <V, R> Evaluator<List<V>, Void, R> compileListExpression(final String content, Class<R> outClass, final Set<String> imports, final Declaration<V>[] types,
                                                                    ClassManager clsManager, ClassLoader classLoader) {
        Evaluator<List<V>, Void, R> evaluator = MVEL.<V>list(types)
                                                    .<R>out(outClass)
                                                    .expression(content)
                                                    .imports(imports)
                                                    .classManager(clsManager)
                                                    .classLoader(classLoader)
                                                    .compile();

        return evaluator;
    }

    public <T, K, R> Evaluator<T, K, R> compilePojoEvaluator(CompilerParameters<T, K, R> info) {
        MVELCompiler       compiler  = new MVELCompiler();
        Evaluator<T, K, R> evaluator = compiler.compile(info);

        return evaluator;
    }


    @SuppressWarnings("unchecked")
    public <R> Evaluator<Map<String, Object>, Void, R> compileExpression(final String expr, Set<String> imports, final Map<String, Object> vars, Class<R> outClass) {
        MvelValidation.validateNotEmpty(expr);
        if (interpreted) {
            return new org.mvel3.interpreter.InterpretedEvaluator<>(expr, imports);
        }
        Map<String, Type<?>> types = getTypeMap(vars);
        ContentBuilder<Map<String, Object>, Void, R> contentBuilder = MVEL.map(Declaration.from(types))
                                                                          .<R>out(outClass != null ? Type.type(outClass) : null);
        MVELBuilder<Map<String, Object>, Void, R> mvelBuilder;
        if (containsBlockSemicolon(expr)) {
            mvelBuilder = contentBuilder.block(expr);
        } else {
            mvelBuilder = contentBuilder.expression(expr);
        }
        return mvelBuilder.imports(imports)
                          .classManager(new ClassManager())
                          .classLoader(ClassLoader.getSystemClassLoader())
                          .compile();
    }

    public Evaluator<Map<String, Object>, Void, Object> compileExpression(final String expr, Set<String> imports, final Map<String, Object> vars) {
        return compileExpression(expr, imports, vars, Object.class);
    }

    public Evaluator<Map<String, Object>, Void, Object> compileExpression(final String expr) {
        return compileExpression(expr, new HashSet<>(), new HashMap<>(), Object.class);
    }

    public Object executeExpression(final String content) {
        return compileExpression(content).eval(new HashMap<>());
    }

    public Object executeExpression(final String expression, Set<String> imports, final Map<String, Object> vars) {
        return compileExpression(expression, imports, vars).eval(vars);
    }

    @SuppressWarnings("unchecked")
    public <R> R executeExpression(final String expr, Set<String> imports, final Map<String, Object> vars, Class<R> outClass) {
        return (R) compileExpression(expr, imports, vars, outClass).eval(vars);
    }

    public <R> R executeExpression(final String expr, Set<String> imports,
                                   final Map<String, Type<?>> types,
                                   Type<R> outType,
                                   final Map<String, Object> vars) {
        return executeExpression(expr, imports, types, outType, vars, new ClassManager(), ClassLoader.getSystemClassLoader());
    }

    public <R> R executeExpression(final String expr, Set<String> imports,
                                   final Map<String, Type<?>> types,
                                   Type outType,
                                   final Map<String, Object> vars,
                                   ClassManager clsManager, ClassLoader classLoader) {
        MvelValidation.validateNotEmpty(expr);

        ContentBuilder<Map<String, Object>, Void, R> contentBuilder = MVEL.map(Declaration.from(types)).<R>out(outType);

        MVELBuilder<Map<String, Object>, Void, R> mvelBuilder;
        if (containsBlockSemicolon(expr)) {
            mvelBuilder = contentBuilder.block(expr);
        } else {
            mvelBuilder = contentBuilder.expression(expr);
        }

        Evaluator<Map<String, Object>, Void, R> evaluator = mvelBuilder.imports(imports)
                                                                       .classManager(clsManager)
                                                                       .classLoader(classLoader)
                                                                       .compile();

        return evaluator.eval(vars);
    }

    public static Object eval(String expression, Map<String, Object> vars) {
        return instance(Mode.INTERPRETED).executeExpression(expression, new HashSet<>(), vars);
    }

    public static Object executeExpression(Mode mode, final String expression, Set<String> imports, final Map<String, Object> vars) {
        return instance(mode).executeExpression(expression, imports, vars);
    }

    @SuppressWarnings("unchecked")
    public static <R> R executeExpression(Mode mode, final String expr, Set<String> imports, final Map<String, Object> vars, Class<R> outClass) {
        return instance(mode).executeExpression(expr, imports, vars, outClass);
    }

    public static <R> R executeExpression(Mode mode, final String expr, Set<String> imports,
                                          final Map<String, Type<?>> types,
                                          Type<R> outType,
                                          final Map<String, Object> vars) {
        return instance(mode).executeExpression(expr, imports, types, outType, vars);
    }


    public static Map<String, Type<?>> getTypeMap(Map<String, ?> vars) {
        Map<String, Type<?>> types = new HashMap<>();

        for (Map.Entry<String, ?> o : vars.entrySet()) {
            Class<?> rawType = o.getValue() != null ? org.mvel3.util.ClassUtils.publicType(o.getValue().getClass()) : Object.class;
            String generics = o.getValue() != null ? inferGenerics(o.getValue(), rawType) : "";
            types.put(o.getKey(), Type.type(rawType, generics));
        }

        return types;
    }

    private static String inferGenerics(Object value, Class<?> rawType) {
        if (value instanceof java.util.Collection<?> col && !col.isEmpty()) {
            Object first = col.iterator().next();
            if (first != null) {
                Class<?> elementType = org.mvel3.util.ClassUtils.publicType(first.getClass());
                return "<" + elementType.getCanonicalName() + ">";
            }
        }
        if (value instanceof java.util.Map<?, ?> map && !map.isEmpty()) {
            Class<?> keyType = null;
            Class<?> valType = null;
            for (java.util.Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    return "";
                }
                Class<?> k = org.mvel3.util.ClassUtils.publicType(entry.getKey().getClass());
                Class<?> v = org.mvel3.util.ClassUtils.publicType(entry.getValue().getClass());
                if (keyType == null) {
                    keyType = k;
                    valType = v;
                } else if (keyType != k || valType != v) {
                    return "";
                }
            }
            if (keyType != null) {
                return "<" + keyType.getCanonicalName() + ", " + valType.getCanonicalName() + ">";
            }
        }
        return "";
    }

    public static <T> T putMap(Map map, String key, T v) {
        map.put(key, v);
        return v;
    }

    public static int postIncrementMap(Map map, String key, int v) {
        map.put(key, v + 1);
        return v;
    }

    public static long postIncrementMap(Map map, String key, long v) {
        map.put(key, v + 1);
        return v;
    }

    public static int postDecrementMap(Map map, String key, int v) {
        map.put(key, v - 1);
        return v;
    }

    public static long postDecrementMap(Map map, String key, long v) {
        map.put(key, v - 1);
        return v;
    }

    public static double postIncrementMap(Map map, String key, double v) {
        map.put(key, v + 1);
        return v;
    }

    public static double postDecrementMap(Map map, String key, double v) {
        map.put(key, v - 1);
        return v;
    }

    public static float postIncrementMap(Map map, String key, float v) {
        map.put(key, v + 1);
        return v;
    }

    public static float postDecrementMap(Map map, String key, float v) {
        map.put(key, v - 1);
        return v;
    }

    public static int postIncrementList(List list, int index, int v) {
        list.set(index, v + 1);
        return v;
    }

    public static long postIncrementList(List list, int index, long v) {
        list.set(index, v + 1);
        return v;
    }

    public static int postDecrementList(List list, int index, int v) {
        list.set(index, v - 1);
        return v;
    }

    public static long postDecrementList(List list, int index, long v) {
        list.set(index, v - 1);
        return v;
    }

    public static double postIncrementList(List list, int index, double v) {
        list.set(index, v + 1);
        return v;
    }

    public static double postDecrementList(List list, int index, double v) {
        list.set(index, v - 1);
        return v;
    }

    public static float postIncrementList(List list, int index, float v) {
        list.set(index, v + 1);
        return v;
    }

    public static float postDecrementList(List list, int index, float v) {
        list.set(index, v - 1);
        return v;
    }

    public static <T> T setList(List list, int index, T v) {
        list.set(index, v);
        return v;
    }


    static boolean containsBlockSemicolon(String expr) {
        String trimmed = expr.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            return true;
        }
        boolean inString = false;
        char    quote    = 0;
        int     parenDepth = 0;
        for (int i = 0; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;
                    continue;
                }
                if (c == quote) {inString = false;}
            } else {
                if (c == '"' || c == '\'') {
                    inString = true;
                    quote    = c;
                } else if (c == '(') {
                    parenDepth++;
                } else if (c == ')') {
                    parenDepth--;
                } else if (c == ';' && parenDepth == 0) {
                    return true;
                }
            }
        }
        return false;
    }
}
