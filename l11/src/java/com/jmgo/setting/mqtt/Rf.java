package com.jmgo.setting.mqtt;

import android.content.Context;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/** Small reflection helper: the module talks to app/firmware classes through the same entry points as the UI. */
final class Rf {
    private static final Map<String, Method> CACHE = new HashMap<>();

    static Class<?> cls(String n) throws Exception { return Class.forName(n); }

    static Object companion(String cls) throws Exception { return cls(cls).getField("Companion").get(null); }

    /** Kotlin singleton: X.Companion.getInstance(Context) */
    static Object kt(String cls, Context c) throws Exception { return call(companion(cls), "getInstance", c); }

    /** Java singleton: X.getInstance(Context) */
    static Object single(String cls, Context c) throws Exception { return scall(cls, "getInstance", c); }

    static Object scall(String cls, String name, Object... a) throws Exception { return invoke(cls(cls), null, name, a); }

    static Object call(Object o, String name, Object... a) throws Exception { return invoke(o.getClass(), o, name, a); }

    static Object enumVal(String cls, String name) throws Exception {
        for (Object o : cls(cls).getEnumConstants()) if (((Enum<?>) o).name().equals(name)) return o;
        return null;
    }

    private static Object invoke(Class<?> k, Object o, String name, Object[] a) throws Exception {
        String key = k.getName() + "#" + name + "#" + a.length;
        Method m = CACHE.get(key);
        if (m == null || !fits(m, a)) {
            m = null;
            for (Method x : k.getMethods()) if (x.getName().equals(name) && fits(x, a)) { m = x; break; }
            if (m == null) for (Method x : k.getDeclaredMethods()) if (x.getName().equals(name) && fits(x, a)) { m = x; m.setAccessible(true); break; }
            if (m == null) throw new NoSuchMethodException(k.getName() + "." + name + "/" + a.length);
            CACHE.put(key, m);
        }
        try { return m.invoke(o, a); }
        catch (java.lang.reflect.InvocationTargetException e) { Throwable t = e.getCause(); throw (t instanceof Exception) ? (Exception) t : e; }
    }

    private static boolean fits(Method m, Object[] a) {
        Class<?>[] p = m.getParameterTypes();
        if (p.length != a.length) return false;
        for (int i = 0; i < p.length; i++) {
            Class<?> t = p[i];
            if (a[i] == null) { if (t.isPrimitive()) return false; continue; }
            Class<?> v = a[i].getClass();
            if (t.isPrimitive()) {
                if (t == int.class && v == Integer.class) continue;
                if (t == boolean.class && v == Boolean.class) continue;
                if (t == long.class && (v == Long.class || v == Integer.class)) continue;
                if (t == double.class && v == Double.class) continue;
                return false;
            }
            if (!t.isAssignableFrom(v)) return false;
        }
        return true;
    }

    static int i(Object o, int def) { return (o instanceof Number) ? ((Number) o).intValue() : def; }
}
