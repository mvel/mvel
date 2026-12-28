package org.mvel3.interpreter;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.collections.MvelIterable;
import org.mvel3.parser.antlr4.Mvel3Parser;

import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The types that Java gives to the expressions of a script. They decide which field a name stands for if a subclass
 * hides it, and which methods there are to choose from. It evaluates nothing, and goes by what the code shows. Where
 * that is not enough, as for the result of a lambda, the type is not known, and the class of the value has to do.
 */
final class DeclaredTypes {

    private final EvalContext context;

    DeclaredTypes(EvalContext context) {
        this.context = context;
    }

    // ---- which members need a declared type

    /**
     * The names of a class that can stand for several members.
     *
     * @param methods    by the name, for which numbers of arguments, as bits
     * @param properties with a capital first letter, and with a small one
     */
    private record SharedNames(Map<String, Long> methods, Set<String> properties) {}

    private static final ClassValue<SharedNames> SHARED = new ClassValue<>() {
        @Override
        protected SharedNames computeValue(Class<?> type) {
            Map<String, Set<Object>>                          properties = new HashMap<>(); // the ways to read or to write each
            Map<String, Map<List<Class<?>>, Method>> methods    = new HashMap<>();
            for (Field field : type.getFields()) {
                String name = capitalized(field.getName());
                properties.computeIfAbsent(name, n -> new HashSet<>()).add(field.getDeclaringClass());
                properties.computeIfAbsent(name + "=", n -> new HashSet<>()).add(field.getDeclaringClass());
            }
            for (Method method : type.getMethods()) {
                if (method.isBridge()) {continue;}
                String           name       = method.getName();
                List<Class<?>> parameters = List.of(method.getParameterTypes());
                methods.computeIfAbsent(name, n -> new HashMap<>()).putIfAbsent(parameters, method);
                if (parameters.isEmpty()) {
                    properties.computeIfAbsent(capitalized(name), n -> new HashSet<>()).add(name);
                    if (name.startsWith("get")) {properties.computeIfAbsent(name.substring(3), n -> new HashSet<>()).add(name);}
                    if (name.startsWith("is")) {properties.computeIfAbsent(name.substring(2), n -> new HashSet<>()).add(name);}
                } else if (parameters.size() == 1 && name.startsWith("set")) {
                    properties.computeIfAbsent(name.substring(3) + "=", n -> new HashSet<>()).add(parameters);
                }
            }
            Set<String> shared = new HashSet<>();
            properties.forEach((name, ways) -> {
                if (ways.size() > 1 && !name.isEmpty() && !name.equals("=")) {
                    String property = name.replace("=", "");
                    shared.add(property);
                    shared.add(Character.toLowerCase(property.charAt(0)) + property.substring(1));
                }
            });
            Map<String, Long> counts = new HashMap<>();
            methods.forEach((name, overloads) -> {
                long once = 0, several = 0;
                for (Method method : overloads.values()) {
                    // with varargs it takes any number from the fixed ones on
                    long takes = method.isVarArgs() ? -1L << Math.min(63, method.getParameterCount() - 1) : bit(method.getParameterCount());
                    several |= once & takes;
                    once |= takes;
                }
                if (several != 0) {counts.put(name, several);}
            });
            return new SharedNames(Map.copyOf(counts), Set.copyOf(shared));
        }
    };

    private static long bit(int count) {
        return 1L << Math.min(63, count);
    }

    private static String capitalized(String name) {
        return name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /** Whether the class has several methods that take that number of arguments, so that another type may have fewer. */
    static boolean hasSeveral(Class<?> type, String method, int arguments) {
        Long counts = SHARED.get(type).methods().get(method);
        return counts != null && (counts & bit(arguments)) != 0;
    }

    /** Whether the class has several fields or accessors for the property, so that another type may have others. */
    static boolean hasSeveral(Class<?> type, String property) {
        return SHARED.get(type).properties().contains(property);
    }

    /** The type of an object whose class has no name: what it extends, except for the members that it declares. */
    private record Anonymous(Type parent, Set<String> members) implements Type {}

    // ---- the types

    /** The class that Java gives the expression, or null if it is not known. */
    Class<?> classOf(ParseTree expression) {
        return known(of(expression));
    }

    /** The class of what the name stands for where it is used, or null if it is not known. */
    Class<?> classOf(String variable, ParserRuleContext use) {
        return known(variable(variable, use));
    }

    /** The class of a type. A type variable that can be anything says nothing, nor does one of a method, which Java infers from the call. */
    private static Class<?> known(Type type) {
        if (type instanceof Anonymous || type instanceof GenericArrayType array && array.getGenericComponentType() instanceof TypeVariable<?>) {return null;}
        Class<?> raw = FunctionalTypes.rawClass(type);
        return type instanceof TypeVariable<?> variable && (raw == Object.class || isOfMethod(variable)) ? null : raw;
    }

    /** The type with its type arguments, or null if it is not known. */
    private Type of(ParseTree expression) {
        Type type = ofAny(expression);
        return type instanceof Anonymous ? null : type;
    }

    /** The type that has the member of the object, or null if it is not known. */
    private Type ownerOf(ParseTree object, String member) {
        Type type = ofAny(object);
        return type instanceof Anonymous anonymous ? anonymous.members().contains(member) ? null : anonymous.parent() : type;
    }

    private Type ofAny(ParseTree expression) {
        if (!(expression instanceof ParserRuleContext) || expression instanceof Mvel3Parser.LiteralContext) {return null;}
        Map<ParserRuleContext, Optional<Type>> known = context.getExpressionTypes();
        Optional<Type>                         type  = known.get(expression);
        if (type == null) { // it is the same each time
            type = Optional.ofNullable(find(expression));
            known.put((ParserRuleContext) expression, type);
        }
        return type.orElse(null);
    }

    private Type find(ParseTree expression) {
        if (expression instanceof Mvel3Parser.PrimaryExpressionContext nested) {return ofPrimary(nested.primary());}
        if (expression instanceof Mvel3Parser.CastExpressionContext cast) {
            return cast.typeType().size() == 1 ? named(cast.typeType(0).getText()) : null;
        }
        if (expression instanceof Mvel3Parser.InlineCastExpressionContext cast) {
            Type type = named(cast.typeType().getText());
            if (cast.identifier() != null) {return member(type, cast.identifier().getText(), cast.arguments(), false);}
            return cast.expression().size() > 1 ? elementOf(type) : type;
        }
        if (expression instanceof Mvel3Parser.NullSafeExpressionContext access) {
            return member(ownerOf(access.expression(), access.identifier().getText()), access.identifier().getText(), access.arguments(), false);
        }
        if (expression instanceof Mvel3Parser.NullAssertExpressionContext access) {
            return member(ownerOf(access.expression(), access.identifier().getText()), access.identifier().getText(), access.arguments(), false);
        }
        if (expression instanceof Mvel3Parser.MemberReferenceExpressionContext access) {return ofMember(access);}
        if (expression instanceof Mvel3Parser.MethodCallExpressionContext call) {return ofCall(call.methodCall());}
        if (expression instanceof Mvel3Parser.SquareBracketExpressionContext element) {return elementOf(of(element.expression(0)));}
        if (expression instanceof Mvel3Parser.TernaryExpressionContext conditional) {
            return common(conditional.expression(1), conditional.expression(2));
        }
        if (expression instanceof Mvel3Parser.ElvisExpressionContext elvis) {return common(elvis.expression(0), elvis.expression(1));}
        if (expression instanceof Mvel3Parser.BinaryOperatorExpressionContext binary) {
            return binary.bop != null && binary.bop.getText().equals("=") ? of(binary.expression(0)) : null;
        }
        if (expression instanceof Mvel3Parser.ObjectCreationExpressionContext creation) {
            Mvel3Parser.CreatorContext creator = creation.creator();
            if (creator.createdName() == null) {return null;}
            if (creator.arrayCreatorRest() != null) {
                return named(creator.createdName().getText() + "[]".repeat(creator.arrayCreatorRest().LBRACK().size()));
            }
            if (creator.classCreatorRest() == null) {return null;}
            Type type = named(creator.createdName().getText());
            return type == null || creator.classCreatorRest().classBody() == null ? type : new Anonymous(type, namesOf(creator.classCreatorRest().classBody()));
        }
        return null;
    }

    /** The names of the fields and methods that a class declares. */
    private static Set<String> namesOf(Mvel3Parser.ClassBodyContext body) {
        Set<String> names = new HashSet<>();
        for (Mvel3Parser.ClassBodyDeclarationContext declaration : body.classBodyDeclaration()) {
            Mvel3Parser.MemberDeclarationContext member = declaration.memberDeclaration();
            if (member == null) {continue;}
            if (member.fieldDeclaration() != null) {
                member.fieldDeclaration().variableDeclarators().variableDeclarator().forEach(field -> names.add(field.variableDeclaratorId().identifier().getText()));
            }
            if (member.methodDeclaration() != null) {names.add(member.methodDeclaration().identifier().getText());}
            if (member.genericMethodDeclaration() != null) {names.add(member.genericMethodDeclaration().methodDeclaration().identifier().getText());}
        }
        return names;
    }

    private Type ofPrimary(Mvel3Parser.PrimaryContext primary) {
        if (primary.expression() != null) {return ofAny(primary.expression());}
        if (primary.THIS() != null && primary.arguments() == null) {
            InterpretedClass.ClassScope scope = context.getClassScope();
            return scope == null ? null : scope.getOwner().getType();
        }
        return primary.identifier() == null ? null : variable(primary.identifier().getText(), primary);
    }

    private Type variable(String name, ParserRuleContext use) {
        Type parameter = ofLambda(name, use);
        if (parameter != null) {return parameter;}
        if (!context.hasVariable(name)) {
            Field constant = context.findImportedConstant(name);
            return constant == null ? null : constant.getGenericType();
        }
        Type type = context.getDeclaredType(name);
        if (type != null && !(type instanceof Class<?> raw && raw.getTypeParameters().length > 0)) {return type;}
        Type written = declaredBefore(name, use);
        return written == null || type != null && FunctionalTypes.rawClass(written) != type ? type : written;
    }

    private Type ofMember(Mvel3Parser.MemberReferenceExpressionContext access) {
        if (!".".equals(access.bop.getText())) {return null;}
        if (access.THIS() != null) { // Point.this
            for (var scope = context.getClassScope(); scope != null; scope = scope.getOuterClassScope()) {
                if (scope.getOwner().getSimpleName().equals(access.expression().getText())) {return scope.getOwner().getType();}
            }
            return null;
        }
        boolean isCall = access.methodCall() != null && access.methodCall().identifier() != null;
        if (!isCall && access.identifier() == null) {return null;}
        Class<?> named = classNamed(access.expression());
        String   name  = (isCall ? access.methodCall().identifier() : access.identifier()).getText();
        return member(named != null ? named : ownerOf(access.expression(), name), name,
                      isCall ? access.methodCall().arguments() : null, named != null);
    }

    /** The class that an expression names, as before the dot in <code>Desk.WIDTH</code>, or null. */
    Class<?> classNamed(Mvel3Parser.ExpressionContext name) {
        String text = name.getText();
        if (!text.matches("(\\w+\\.)*[A-Z]\\w*") || context.hasVariable(text.replaceFirst("\\..*", ""))) {return null;}
        return FunctionalTypes.rawClass(named(text));
    }

    /** What the code calls by the name of a type, or null if it is none, or one that the script may not use. */
    private Type named(String text) {
        try {
            return context.resolveGenericType(text);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Type ofCall(Mvel3Parser.MethodCallContext call) {
        if (call.identifier() == null) {return null;}
        String name = call.identifier().getText();
        for (var scope = context.getClassScope(); scope != null; scope = scope.getOuterClassScope()) {
            Type type = returned(scope.getOwner().getType(), name, call.arguments(), false);
            if (type != null) {return type;}
        }
        return context.getStaticImportsOf(name).stream().map(owner -> returned(owner, name, call.arguments(), true))
                      .filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** @param arguments those of a call, or null for a property */
    private Type member(Type owner, String name, Mvel3Parser.ArgumentsContext arguments, boolean isStatic) {
        if (owner == null) {return null;}
        if (arguments != null) {return returned(owner, name, arguments, isStatic);}
        Class<?> raw = FunctionalTypes.rawClass(owner);
        if (isStatic) {
            try {
                return raw.getField(name).getGenericType();
            } catch (NoSuchFieldException e) {
                return null;
            }
        }
        if (Map.class.isAssignableFrom(raw)) {return elementOf(owner);}
        if (raw.isArray()) {return "length".equals(name) ? int.class : null;}
        Member property = ReflectivePropertyResolver.memberOf(raw, name);
        return property == null ? null : typeOf(property, owner);
    }

    /** What the method returns, if that is the same for all it can be, or the types of the arguments tell which it is. */
    private Type returned(Type owner, String name, Mvel3Parser.ArgumentsContext call, boolean isStatic) {
        List<? extends ParseTree> arguments  = argumentsOf(call);
        Type                      declaring  = declaring(owner, name, arguments.size());
        List<Method>              candidates = methods(declaring, name, arguments.size());
        if (isStatic) {candidates.removeIf(method -> !Modifier.isStatic(method.getModifiers()));}
        if (candidates.isEmpty()) {return null;}
        if (candidates.stream().map(Method::getGenericReturnType).distinct().count() > 1) {
            Object[] typed = arguments.stream().map(this::typed).toArray();
            var      found = Arrays.asList(typed).contains(null) ? null : MethodInvoker.Target.select(candidates, typed);
            if (found == null) {return null;}
            candidates = List.of(found.executable());
        }
        Type type = typeOf(candidates.get(0), declaring);
        return type instanceof Class<?> ? type : inferred(type, candidates.get(0), arguments, declaring);
    }

    /** The type with what the arguments of the call say about the type parameters of the method. */
    private Type inferred(Type type, Method method, List<? extends ParseTree> arguments, Type declaring) {
        if (method.getTypeParameters().length == 0) {return type;}
        Map<TypeVariable<?>, Type> known      = new HashMap<>();
        Type[]                     parameters = method.getGenericParameterTypes();
        for (int i = 0; i < arguments.size(); i++) {
            if (isNull(arguments.get(i))) {continue;}
            Type parameter = parameters[Math.min(i, parameters.length - 1)];
            if (method.isVarArgs() && i >= parameters.length - 1
                && !(arguments.size() == parameters.length && isArray(arguments.get(i)))) {
                parameter = componentOf(parameter);
            }
            infer(FunctionalTypes.resolve(parameter, declaring), arguments.get(i), known);
        }
        known.values().removeIf(Objects::isNull); // the arguments do not agree
        // what one stands for may have others in it, as those of a collector have
        return FunctionalTypes.resolve(FunctionalTypes.resolve(type, known), known);
    }

    private boolean isArray(ParseTree argument) {
        Class<?> type = classOf(argument);
        return type != null && type.isArray();
    }

    private static Type componentOf(Type array) {
        return array instanceof GenericArrayType generic ? generic.getGenericComponentType() : array instanceof Class<?> type ? type.getComponentType() : null;
    }

    private void infer(Type parameter, ParseTree argument, Map<TypeVariable<?>, Type> known) {
        if (parameter == null) {return;}
        boolean isLambda = argument instanceof Mvel3Parser.ExpressionLambdaContext;
        if (!isLambda && !(argument instanceof Mvel3Parser.MethodReferenceExpressionContext)) {
            infer(parameter, valueType(argument), known);
            return;
        }
        if (!MethodInvoker.isFunctionalInterface(FunctionalTypes.rawClass(parameter))) {return;}
        Type returned = FunctionalTypes.returnType(parameter, MethodInvoker.findSAMMethod(FunctionalTypes.rawClass(parameter)));
        if (isLambda) {
            infer(returned, valueType(((Mvel3Parser.ExpressionLambdaContext) argument).lambdaExpression().lambdaBody().expression()), known);
        } else {
            infer(returned, ofReference((Mvel3Parser.MethodReferenceExpressionContext) argument), known);
        }
    }

    /** What a method reference returns, if it names a class, and that has only one method of the name. */
    private Type ofReference(Mvel3Parser.MethodReferenceExpressionContext reference) {
        if (reference.identifier() == null) {return null;}
        Class<?> owner = reference.expression() != null ? classNamed(reference.expression())
                         : reference.typeType() != null ? FunctionalTypes.rawClass(named(reference.typeType().getText())) : null;
        if (owner == null) {return null;}
        List<Type> types = Stream.of(owner.getMethods()).filter(method -> method.getName().equals(reference.identifier().getText()) && !method.isBridge())
                                 .map(method -> typeOf(method, owner)).distinct().toList();
        return types.size() == 1 ? types.get(0) : null;
    }

    private Type valueType(ParseTree expression) {
        if (expression == null) {return null;}
        Type type = of(expression);
        return type != null ? type : new NumericTypes(context).of(expression);
    }

    /** Adds what the type of an argument says about the type parameters of methods in the type of the parameter. */
    private static void infer(Type parameter, Type argument, Map<TypeVariable<?>, Type> known) {
        if (parameter instanceof WildcardType wildcard) {
            infer(FunctionalTypes.bound(wildcard), argument, known);
        } else if (isOfMethod(parameter)) {
            Type type = argument instanceof Class<?> raw ? raw == void.class ? null : MethodInvoker.boxType(raw) : argument;
            if (known.containsKey((TypeVariable<?>) parameter) && !Objects.equals(known.get(parameter), type)) {type = null;}
            known.put((TypeVariable<?>) parameter, type);
        } else if (isOfMethod(argument)) {
            infer(argument, parameter, known);
        } else if (parameter instanceof GenericArrayType array) {
            if (argument instanceof Class<?> type && type.isArray()) {infer(array.getGenericComponentType(), type.getComponentType(), known);}
        } else if (parameter instanceof ParameterizedType generic && argument != null
                   && FunctionalTypes.rawClass(generic).isAssignableFrom(FunctionalTypes.rawClass(argument))) {
            TypeVariable<?>[] variables = FunctionalTypes.rawClass(generic).getTypeParameters();
            for (int i = 0; i < variables.length; i++) {
                Type given = FunctionalTypes.resolve(variables[i], argument);
                if (given != variables[i]) {infer(generic.getActualTypeArguments()[i], given, known);}
            }
        }
    }

    private static boolean isOfMethod(Type type) {
        return type instanceof TypeVariable<?> variable && variable.getGenericDeclaration() instanceof Method;
    }

    /** The type of a field, or what a method returns, with the type arguments of the type that has it. */
    static Type typeOf(Member member, Type owner) {
        owner = InterpretedClass.parentOf(owner, member.getDeclaringClass());
        Type written = InterpretedClass.writtenType(member, owner);
        return written != null ? written
               : FunctionalTypes.resolve(member instanceof Field field ? field.getGenericType() : ((Method) member).getGenericReturnType(), owner);
    }

    private static List<? extends ParseTree> argumentsOf(Mvel3Parser.ArgumentsContext call) {
        return call == null || call.expressionList() == null ? List.of() : call.expressionList().expression();
    }

    /** An argument without a value, of which only the type is known, or null if that is not known either. */
    private TypedArgument typed(ParseTree argument) {
        Class<?> type = new NumericTypes(context).of(argument);
        if (type == null) {type = classOf(argument);}
        if (type == null && argument instanceof Mvel3Parser.PrimaryExpressionContext nested && nested.primary().literal() != null) {
            Object value = new Mvel3InterpreterVisitor("").visit(nested.primary().literal());
            type = value == null ? void.class : value.getClass();
        }
        return type == null ? null : new TypedArgument(null, type);
    }

    /** The type itself, or the one of MVEL that has the method for every Iterable. */
    private static Type declaring(Type owner, String name, int arguments) {
        Class<?> raw = FunctionalTypes.rawClass(owner);
        if (!Iterable.class.isAssignableFrom(raw) || !methods(owner, name, arguments).isEmpty()) {return owner;}
        Type element = elementOf(owner);
        return element == null ? MvelIterable.class : new FunctionalTypes.Parameterized(MvelIterable.class, List.of(element));
    }

    private static List<Method> methods(Type owner, String name, int arguments) {
        Class<?>     raw    = MethodInvoker.boxType(FunctionalTypes.rawClass(owner));
        List<Method> result = new ArrayList<>();
        Stream.concat(Stream.of(raw.getMethods()), raw.isInterface() ? Stream.of(Object.class.getMethods()) : Stream.empty())
              .filter(method -> method.getName().equals(name) && !method.isBridge()
                                && (method.getParameterCount() == arguments || method.isVarArgs() && arguments >= method.getParameterCount() - 1))
              .forEach(result::add);
        return result;
    }

    /** What an array, a list or a map holds, or null if that is not known. */
    private static Type elementOf(Type container) {
        if (container == null) {return null;}
        Class<?> raw = FunctionalTypes.rawClass(container);
        if (container instanceof GenericArrayType array) {return array.getGenericComponentType();}
        if (raw.isArray()) {return raw.getComponentType();}
        TypeVariable<?>[] parameters = Map.class.isAssignableFrom(raw) ? Map.class.getTypeParameters()
                                       : Iterable.class.isAssignableFrom(raw) ? Iterable.class.getTypeParameters() : null;
        return parameters == null ? null
               : FunctionalTypes.resolve(parameters[parameters.length - 1], InterpretedClass.parentOf(container, parameters.length == 2 ? Map.class : Iterable.class));
    }

    /** The type of a conditional, if one of its sides has it, and the other one a subtype. */
    private Type common(ParseTree one, ParseTree other) {
        Type left  = of(one);
        Type right = of(other);
        if (isNull(one)) {return right;}
        if (isNull(other)) {return left;}
        if (left == null || right == null) {return null;}
        if (FunctionalTypes.rawClass(left).isAssignableFrom(FunctionalTypes.rawClass(right))) {return left;}
        return FunctionalTypes.rawClass(right).isAssignableFrom(FunctionalTypes.rawClass(left)) ? right : null;
    }

    private static boolean isNull(ParseTree expression) {
        return expression.getText().equals("null");
    }

    // ---- the types of variables, as the code declares them

    /** The type of a parameter of a lambda around the use. That lambda need not run now, as its type can say what a stream holds. */
    private Type ofLambda(String name, ParserRuleContext use) {
        for (ParserRuleContext outer = use.getParent(); outer != null && !(outer instanceof Mvel3Parser.ClassBodyContext); outer = outer.getParent()) {
            if (outer instanceof Mvel3Parser.LambdaExpressionContext lambda) {
                int index = namesOf(lambda.lambdaParameters()).indexOf(name);
                if (index >= 0) {return ofParameter(lambda, index);}
            }
        }
        return null;
    }

    /** The type that the closest declaration around a use gives the name, or null if it is not known. */
    private Type declaredBefore(String name, ParserRuleContext use) {
        for (ParseTree inner = use, outer = use.getParent(); outer != null; inner = outer, outer = outer.getParent()) {
            if (outer instanceof Mvel3Parser.LambdaExpressionContext lambda) {
                int index = namesOf(lambda.lambdaParameters()).indexOf(name);
                if (index >= 0) {return ofParameter(lambda, index);}
            } else if (outer instanceof Mvel3Parser.StatementContext loop && loop.forControl() != null && loop.forControl().enhancedForControl() != null) {
                Mvel3Parser.EnhancedForControlContext each = loop.forControl().enhancedForControl();
                if (inner != loop.forControl() && each.variableDeclaratorId().identifier().getText().equals(name)) {
                    return each.typeType() != null && !each.typeType().getText().equals("var") ? named(each.typeType().getText()) : elementOf(of(each.expression()));
                }
            }
            for (int i = 0; i < outer.getChildCount() && outer.getChild(i) != inner; i++) {
                ParseTree before = outer.getChild(i);
                if (before instanceof Mvel3Parser.BlockStatementContext statement && statement.localVariableDeclaration() != null
                    && declares(statement.localVariableDeclaration(), name)) {
                    return ofDeclaration(statement.localVariableDeclaration(), name);
                }
            }
            if (outer instanceof Mvel3Parser.ClassBodyContext) {return null;} // a field, or a variable of the code around it
        }
        return null;
    }

    private static boolean declares(Mvel3Parser.LocalVariableDeclarationContext declaration, String name) {
        return declaration.variableDeclarators() == null
               ? declaration.identifier().stream().anyMatch(identifier -> identifier.getText().equals(name))
               : declaration.variableDeclarators().variableDeclarator().stream()
                            .anyMatch(variable -> variable.variableDeclaratorId().identifier().getText().equals(name));
    }

    private Type ofDeclaration(Mvel3Parser.LocalVariableDeclarationContext declaration, String name) {
        if (declaration.variableDeclarators() == null) {
            return declaration.identifier().size() == 1 && declaration.LBRACK() == null ? ofAny(declaration.expression()) : null;
        }
        if (declaration.typeType().mvelIterableType() != null) {return null;}
        int dimensions = declaration.variableDeclarators().variableDeclarator().stream().map(Mvel3Parser.VariableDeclaratorContext::variableDeclaratorId)
                                    .filter(variable -> variable.identifier().getText().equals(name)).findFirst().orElseThrow().LBRACK().size();
        return named(declaration.typeType().getText() + "[]".repeat(dimensions));
    }

    private static List<String> namesOf(Mvel3Parser.LambdaParametersContext parameters) {
        Stream<? extends ParseTree> names = !parameters.identifier().isEmpty() ? parameters.identifier().stream()
                : parameters.formalParameterList() != null
                  ? parameters.formalParameterList().formalParameter().stream().map(parameter -> parameter.variableDeclaratorId().identifier())
                : parameters.lambdaLVTIList() != null
                  ? parameters.lambdaLVTIList().lambdaLVTIParameter().stream().map(Mvel3Parser.LambdaLVTIParameterContext::identifier)
                : Stream.empty();
        return names.map(ParseTree::getText).toList();
    }

    /** The type of a parameter of a lambda: the written one, or the one that the functional interface gives it. */
    private Type ofParameter(Mvel3Parser.LambdaExpressionContext lambda, int index) {
        var formal = lambda.lambdaParameters().formalParameterList();
        if (formal != null) {return named(formal.formalParameter(index).typeType().getText());}
        ParseTree expression = lambda.getParent();
        ParseTree user       = expression.getParent();
        if (user instanceof Mvel3Parser.VariableInitializerContext && user.getParent().getParent().getParent() instanceof Mvel3Parser.LocalVariableDeclarationContext declaration) {
            return ofParameter(named(declaration.typeType().getText()), null, index);
        }
        if (!(user instanceof Mvel3Parser.ExpressionListContext list && list.getParent() instanceof Mvel3Parser.ArgumentsContext arguments)) {return null;}
        Type   owner;
        String name;
        if (arguments.getParent() instanceof Mvel3Parser.MethodCallContext call && call.identifier() != null) {
            name = call.identifier().getText();
            if (call.getParent() instanceof Mvel3Parser.MemberReferenceExpressionContext access) {
                Class<?> named = classNamed(access.expression());
                owner = named != null ? named : ownerOf(access.expression(), name);
            } else {
                InterpretedClass.ClassScope scope = context.getClassScope();
                owner = scope == null ? null : scope.getOwner().getType();
            }
        } else if (arguments.getParent() instanceof Mvel3Parser.NullSafeExpressionContext access) {
            name  = access.identifier().getText();
            owner = ownerOf(access.expression(), name);
        } else {
            return null;
        }
        if (owner == null) {return null;}
        if (FunctionalTypes.rawClass(owner).isArray()) {return index == 0 && !name.equals("reduce") ? elementOf(owner) : null;}
        int        position  = list.expression().indexOf(expression);
        Type       declaring = declaring(owner, name, list.expression().size());
        List<Type> found     = methods(declaring, name, list.expression().size()).stream()
                .filter(method -> !method.isVarArgs())
                .map(method -> ofParameter(method.getGenericParameterTypes()[position], declaring, index))
                .filter(Objects::nonNull).distinct().toList();
        return found.size() == 1 ? found.get(0) : null;
    }

    private static Type ofParameter(Type functional, Type declaring, int index) {
        if (functional == null || !MethodInvoker.isFunctionalInterface(FunctionalTypes.rawClass(functional))) {return null;}
        Type   type   = declaring == null ? functional : FunctionalTypes.resolve(functional, declaring);
        Method method = MethodInvoker.findSAMMethod(FunctionalTypes.rawClass(type));
        return index < method.getParameterCount() ? FunctionalTypes.parameterTypes(type, method)[index] : null;
    }
}
