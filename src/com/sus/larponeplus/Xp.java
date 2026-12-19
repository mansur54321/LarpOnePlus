package com.sus.larponeplus;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;

import io.github.libxposed.api.XposedModule;

/**
 * Хуки «до/после» поверх цепочек libxposed API и рефлексия на месте XposedHelpers:
 * логика модуля осталась прежней, поменялась только обёртка.
 */
final class Xp {
    static XposedModule module;

    /** Параметры вызова. setResult() в before() пропускает оригинал. */
    static final class Param {
        final Object thisObject;
        final Object[] args;
        private Object result;
        private Throwable throwable;
        private boolean skip;

        Param(Object thisObject, Object[] args) {
            this.thisObject = thisObject;
            this.args = args;
        }

        void setResult(Object r) {
            result = r;
            throwable = null;
            skip = true;
        }

        Object getResult() {
            return result;
        }

        boolean hasThrowable() {
            return throwable != null;
        }
    }

    abstract static class Hook {
        void before(Param p) throws Throwable {
        }

        void after(Param p) throws Throwable {
        }
    }

    static void hook(Executable m, final Hook h) {
        m.setAccessible(true);
        module.hook(m).intercept(chain -> {
            Param p = new Param(chain.getThisObject(), chain.getArgs().toArray());
            try {
                h.before(p);
            } catch (Throwable t) {
                com.sus.larponeplus.Hook.log("before " + chain.getExecutable(), t);
            }
            if (p.skip) return p.result;
            try {
                p.result = chain.proceed(p.args);
            } catch (Throwable t) {
                p.throwable = t;
            }
            try {
                h.after(p);
            } catch (Throwable t) {
                com.sus.larponeplus.Hook.log("after " + chain.getExecutable(), t);
            }
            if (p.throwable != null) throw p.throwable;
            return p.result;
        });
    }

    static void hookAllMethods(Class<?> c, String name, Hook h) {
        for (Method m : c.getDeclaredMethods()) {
            if (m.getName().equals(name) && !Modifier.isAbstract(m.getModifiers())) hook(m, h);
        }
    }

    static void hookAllConstructors(Class<?> c, Hook h) {
        for (Constructor<?> k : c.getDeclaredConstructors()) hook(k, h);
    }

    static Class<?> findClass(String name, ClassLoader cl) throws ClassNotFoundException {
        return Class.forName(name, false, cl);
    }

    static Class<?> findClassIfExists(String name, ClassLoader cl) {
        try {
            return findClass(name, cl);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Метод с точными типами параметров, объявленный в самом классе. */
    static Method findMethod(Class<?> c, String name, Class<?>... types) throws NoSuchMethodException {
        Method m = c.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m;
    }

    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(c.getName() + "#" + name);
    }

    static Object getObjectField(Object o, String name) throws ReflectiveOperationException {
        return field(o.getClass(), name).get(o);
    }

    static long getLongField(Object o, String name) throws ReflectiveOperationException {
        return field(o.getClass(), name).getLong(o);
    }

    static int getStaticIntField(Class<?> c, String name) throws ReflectiveOperationException {
        return field(c, name).getInt(null);
    }

    private static final Map<Class<?>, Class<?>> BOXED = new HashMap<>();

    static {
        BOXED.put(boolean.class, Boolean.class);
        BOXED.put(int.class, Integer.class);
        BOXED.put(long.class, Long.class);
        BOXED.put(float.class, Float.class);
        BOXED.put(double.class, Double.class);
        BOXED.put(byte.class, Byte.class);
        BOXED.put(short.class, Short.class);
        BOXED.put(char.class, Character.class);
    }

    private static boolean fits(Class<?>[] types, Object[] args) {
        if (types.length != args.length) return false;
        for (int i = 0; i < types.length; i++) {
            Class<?> t = types[i];
            if (args[i] == null) {
                if (t.isPrimitive()) return false;
            } else if (!(t.isPrimitive() ? BOXED.get(t) : t).isInstance(args[i])) {
                return false;
            }
        }
        return true;
    }

    /** Как XposedHelpers.callMethod: первый подходящий по имени и типам аргументов метод в иерархии. */
    static Object callMethod(Object o, String name, Object... args) throws ReflectiveOperationException {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals(name) && fits(m.getParameterTypes(), args)) {
                    m.setAccessible(true);
                    return m.invoke(o, args);
                }
            }
        }
        throw new NoSuchMethodException(o.getClass().getName() + "#" + name);
    }
}
