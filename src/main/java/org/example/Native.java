package org.example;

import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static java.lang.foreign.ValueLayout.*;

public class Native implements InvocationHandler {
    private final Map<Method, MethodHandle> functions = new HashMap<>();

    private Native(String library, Class<?> type) {
        SymbolLookup lookup;
        try {
            lookup = SymbolLookup.libraryLookup(library, Arena.global());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Cannot load library: " + library, e);
        }

        for (Method method : type.getMethods()) {
            if (!Modifier.isAbstract(method.getModifiers())) continue;

            NativeName annotation = method.getAnnotation(NativeName.class);
            String name = annotation == null ? method.getName() : annotation.value();
            FunctionDescriptor signature = signature(method);
            MemorySegment address = lookup.find(name).orElseThrow(() ->
                    new IllegalArgumentException("Function " + name + " not found in " + library));
            MethodHandle handle = Linker.nativeLinker().downcallHandle(address, signature);
            functions.put(method, handle);
        }
    }

    public static <T> T load(String library, Class<T> type) {
        if (!type.isInterface()) {
            throw new IllegalArgumentException("Expected an interface: " + type.getName());
        }
        Native handler = new Native(library, type);
        Object proxy = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
        return type.cast(proxy);
    }

    private static ValueLayout layout(Class<?> type) {
        if (type == int.class) return JAVA_INT;
        if (type == long.class) return JAVA_LONG;
        if (type == float.class) return JAVA_FLOAT;
        if (type == double.class) return JAVA_DOUBLE;
        throw new IllegalArgumentException("Unsupported native type: " + type.getTypeName());
    }

    private static FunctionDescriptor signature(Method method) {
        Class<?>[] types = method.getParameterTypes();
        MemoryLayout[] parameters = new MemoryLayout[types.length];
        for (int i = 0; i < types.length; i++) {
            parameters[i] = types[i] == String.class ? ADDRESS : layout(types[i]);
        }
        if (method.getReturnType() == void.class) {
            return FunctionDescriptor.ofVoid(parameters);
        }
        return FunctionDescriptor.of(layout(method.getReturnType()), parameters);
    }

    private static MemorySegment toCString(Arena arena, String text) {
        if (text == null) throw new IllegalArgumentException("Null string");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 0 || c > 127) {
                throw new IllegalArgumentException("Expected ASCII text without null characters");
            }
        }
        return arena.allocateFrom(text);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (method.getDeclaringClass() == Object.class) {
            return switch (method.getName()) {
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> proxy.getClass().getName();
            };
        }
        if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);

        MethodHandle function = functions.get(method);
        if (args == null) return function.invokeWithArguments();

        // C strings only need to live until the call returns.
        try (Arena arena = Arena.ofConfined()) {
            for (int i = 0; i < args.length; i++) {
                if (args[i] == null || args[i] instanceof String) {
                    args[i] = toCString(arena, (String) args[i]);
                }
            }
            return function.invokeWithArguments(args);
        }
    }
}
