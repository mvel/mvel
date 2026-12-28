package org.mvel3.interpreter;

import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;

/**
 * Constant expressions (JLS 15.29), whose value Java knows when it compiles the code. An int that is one can become a
 * smaller type: <code>c ? 98 : 'a'</code> is a char.
 */
final class Constants {

    private Constants() {
    }

    static boolean isConstant(ParseTree expression, EvalContext context) {
        if (expression instanceof Mvel3Parser.PrimaryExpressionContext nested) {
            Mvel3Parser.PrimaryContext primary = nested.primary();
            if (primary.expression() != null) {return isConstant(primary.expression(), context);}
            if (primary.literal() != null) {return primary.literal().NULL_LITERAL() == null;}
            return primary.identifier() != null && context.isConstant(primary.identifier().getText());
        }
        if (expression instanceof Mvel3Parser.UnaryOperatorExpressionContext unary) {
            return unary.prefix.getText().length() == 1 && isConstant(unary.expression(), context);
        }
        if (expression instanceof Mvel3Parser.CastExpressionContext cast) {
            return cast.typeType().size() == 1 && isConstantType(cast.typeType(0).getText()) && isConstant(cast.expression(), context);
        }
        if (expression instanceof Mvel3Parser.BinaryOperatorExpressionContext binary) {
            return !isAssignment(binary) && isConstant(binary.expression(0), context) && isConstant(binary.expression(1), context);
        }
        if (expression instanceof Mvel3Parser.TernaryExpressionContext conditional) {
            return conditional.expression().stream().allMatch(part -> isConstant(part, context));
        }
        return expression instanceof Mvel3Parser.MemberReferenceExpressionContext access && isConstantOfClass(access, context);
    }

    private static boolean isAssignment(Mvel3Parser.BinaryOperatorExpressionContext binary) {
        return binary.bop != null && binary.bop.getText().matches(".*[^=!<>]=|=|<<=|>>=|>>>=");
    }

    /** Whether a variable of the type can be a constant. */
    static boolean isConstantType(String type) {
        return switch (type) {
            case "int", "long", "double", "float", "char", "short", "byte", "boolean", "String", "java.lang.String" -> true;
            default -> false;
        };
    }

    /** Whether it is a constant by the name of its class, as in <code>Character.MAX_RADIX</code>. */
    private static boolean isConstantOfClass(Mvel3Parser.MemberReferenceExpressionContext access, EvalContext context) {
        if (access.identifier() == null || !".".equals(access.bop.getText())) {return false;}
        Class<?> owner = new DeclaredTypes(context).classNamed(access.expression());
        if (owner == null) {return false;}
        try {
            return isConstant(owner.getField(access.identifier().getText()));
        } catch (NoSuchFieldException e) {
            return false;
        }
    }

    /** Whether the field has a value that the compiler knows. */
    static boolean isConstant(Field field) {
        InterpretedClass code = InterpretedClass.firstCodeOf(field.getDeclaringClass());
        if (code != null) {return code.isConstant(field.getName());}
        return Modifier.isStatic(field.getModifiers()) && Modifier.isFinal(field.getModifiers())
               && isConstantType(field.getType().getName()) && OF_CLASS_FILES.get(field.getDeclaringClass()).contains(field.getName());
    }

    /**
     * The class file with a version that ASM accepts. It refuses those of a Java that is newer than itself, as the
     * classes of the JDK can be, although fields and their constants have looked the same since the first one.
     */
    private static byte[] readable(byte[] file) {
        int version = (file[6] & 0xFF) << 8 | file[7] & 0xFF;
        if (version > Opcodes.V21) {
            file[6] = 0;
            file[7] = Opcodes.V21;
        }
        return file;
    }

    /** The names of the constants in a class file, which has their values. */
    private static final ClassValue<Set<String>> OF_CLASS_FILES = new ClassValue<>() {
        @Override
        protected Set<String> computeValue(Class<?> type) {
            Set<String> names = new HashSet<>();
            try (InputStream file = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
                if (file == null) {return names;}
                new ClassReader(readable(file.readAllBytes())).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                        if (value != null) {names.add(name);}
                        return null;
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (IOException | IllegalArgumentException e) {
                return Set.of(); // it cannot be read
            }
            return names;
        }
    };
}
