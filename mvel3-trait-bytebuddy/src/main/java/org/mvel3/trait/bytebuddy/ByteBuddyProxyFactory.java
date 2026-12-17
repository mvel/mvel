package org.mvel3.trait.bytebuddy;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.implementation.FieldAccessor;
import net.bytebuddy.implementation.MethodDelegation;
import net.bytebuddy.implementation.bind.annotation.AllArguments;
import net.bytebuddy.implementation.bind.annotation.Origin;
import net.bytebuddy.implementation.bind.annotation.RuntimeType;
import net.bytebuddy.matcher.ElementMatchers;
import org.mvel3.trait.AbstractClassProxyFactory;
import org.mvel3.trait.DataAccessor;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.TraitProxied;
import org.mvel3.trait.TraitProxy;
import org.mvel3.trait.TypeDescriptor;

import java.beans.Introspector;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ByteBuddyProxyFactory implements AbstractClassProxyFactory {

    private final ConcurrentHashMap<String, Class<?>> classCache = new ConcurrentHashMap<>();

    @Override
    public Object create(MetaModel metaModel, TypeDescriptor type, DataAccessor accessor, Object target) {
        Class<?> proxyClass = classCache.computeIfAbsent(type.name(), name -> generateProxyClass(type));

        try {
            Object proxy = proxyClass.getConstructor().newInstance();
            proxyClass.getField("__metaModel").set(proxy, metaModel);
            proxyClass.getField("__type").set(proxy, type);
            proxyClass.getField("__accessor").set(proxy, accessor);
            proxyClass.getField("__target").set(proxy, target);
            return proxy;
        } catch (Exception e) {
            throw new RuntimeException("Failed to create ByteBuddy proxy for " + type.name(), e);
        }
    }

    private Class<?> generateProxyClass(TypeDescriptor type) {
        try {
            DynamicType.Builder<?> builder = new ByteBuddy()
                    .subclass(type.javaType())
                    .implement(TraitProxied.class)
                    .defineField("__metaModel", MetaModel.class, Modifier.PUBLIC)
                    .defineField("__type", TypeDescriptor.class, Modifier.PUBLIC)
                    .defineField("__accessor", DataAccessor.class, Modifier.PUBLIC)
                    .defineField("__target", Object.class, Modifier.PUBLIC)
                    .method(ElementMatchers.named("traitTarget"))
                    .intercept(FieldAccessor.ofField("__target"));

            for (Method m : type.javaType().getMethods()) {
                if (!Modifier.isAbstract(m.getModifiers())) continue;

                String propName = resolvePropertyName(m);

                if (m.getParameterCount() == 0 && m.getReturnType() != void.class) {
                    builder = builder.method(ElementMatchers.is(m))
                            .intercept(MethodDelegation.to(new GetterInterceptor(propName)));
                } else if (m.getParameterCount() == 1 && m.getName().startsWith("set")) {
                    builder = builder.method(ElementMatchers.is(m))
                            .intercept(MethodDelegation.to(new SetterInterceptor(propName)));
                }
            }

            return builder.make()
                    .load(type.javaType().getClassLoader())
                    .getLoaded();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate ByteBuddy proxy class for " + type.name(), e);
        }
    }

    private String resolvePropertyName(Method method) {
        String name = method.getName();
        if (name.startsWith("get") && name.length() > 3) {
            return Introspector.decapitalize(name.substring(3));
        }
        if (name.startsWith("is") && name.length() > 2
                && (method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class)) {
            return Introspector.decapitalize(name.substring(2));
        }
        if (name.startsWith("set") && name.length() > 3) {
            return Introspector.decapitalize(name.substring(3));
        }
        return name;
    }

    public static class GetterInterceptor {
        private final String propertyName;

        public GetterInterceptor(String propertyName) {
            this.propertyName = propertyName;
        }

        @RuntimeType
        public Object intercept(@net.bytebuddy.implementation.bind.annotation.This Object self) throws Exception {
            DataAccessor accessor = (DataAccessor) self.getClass().getField("__accessor").get(self);
            Object target = self.getClass().getField("__target").get(self);
            MetaModel metaModel = (MetaModel) self.getClass().getField("__metaModel").get(self);
            TypeDescriptor type = (TypeDescriptor) self.getClass().getField("__type").get(self);

            boolean hasValue = accessor.has(target, propertyName);
            if (!hasValue) {
                PropertyDescriptor pd = type.properties().get(propertyName);
                if (pd == null) pd = metaModel.findProperty(type.name(), propertyName);
                if (pd != null && pd.required()) {
                    throw new org.mvel3.trait.TraitPropertyException(propertyName, type.name(), target);
                }
                return null;
            }

            Object value = accessor.get(target, propertyName);
            if (value != null) {
                PropertyDescriptor pd = type.properties().get(propertyName);
                if (pd == null) pd = metaModel.findProperty(type.name(), propertyName);
                if (pd != null) {
                    TypeDescriptor nestedType = metaModel.getType(pd.typeName());
                    if (nestedType != null && value instanceof Map) {
                        return TraitProxy.create(metaModel, pd.typeName(), value);
                    }
                }
            }
            return value;
        }
    }

    public static class SetterInterceptor {
        private final String propertyName;

        public SetterInterceptor(String propertyName) {
            this.propertyName = propertyName;
        }

        @RuntimeType
        public void intercept(@net.bytebuddy.implementation.bind.annotation.This Object self,
                              @AllArguments Object[] args) throws Exception {
            DataAccessor accessor = (DataAccessor) self.getClass().getField("__accessor").get(self);
            Object target = self.getClass().getField("__target").get(self);
            accessor.set(target, propertyName, args[0]);
        }
    }
}
