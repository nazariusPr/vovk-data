package org.nazarius.VovkDataCore.engine.relation;

import static net.bytebuddy.matcher.ElementMatchers.isClone;
import static net.bytebuddy.matcher.ElementMatchers.isFinalizer;
import static net.bytebuddy.matcher.ElementMatchers.isVirtual;
import static net.bytebuddy.matcher.ElementMatchers.not;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.function.Supplier;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.NamingStrategy;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.dynamic.scaffold.subclass.ConstructorStrategy;
import net.bytebuddy.implementation.FieldAccessor;
import net.bytebuddy.implementation.InvocationHandlerAdapter;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.MetadataUtils;

/** Entities, and collections of them, that are loaded on first use */
public final class LazyEntities {
    private static final String LOADER_FIELD = "vovkLazyLoader";

    // Generated classes live as long as the entity class they extend
    private static final ClassValue<Class<?>> PROXY_CLASSES = new ClassValue<>() {
        @Override
        protected Class<?> computeValue(Class<?> type) {
            return defineProxyClass(type);
        }
    };

    private LazyEntities() {}

    /** False only for a lazy entity or collection that has not been loaded yet */
    public static boolean isLoaded(Object value) {
        LazyCollection collection = LazyCollection.of(value);
        if (collection != null) {
            return collection.isLoaded();
        }
        return !(value instanceof LazyProxy proxy) || proxy.vovkLazyLoader().isLoaded();
    }

    /** The entity or collection itself, loading it if necessary. Anything that is not lazy is returned as is. */
    @SuppressWarnings("unchecked")
    public static <T> T unwrap(T value) {
        LazyCollection collection = LazyCollection.of(value);
        if (collection != null) {
            return (T) collection.load();
        }
        return value instanceof LazyProxy proxy ? (T) proxy.vovkLazyLoader().load() : value;
    }

    static Object create(TableMetadata<?> metadata, Object id, Supplier<Object> source) {
        Class<?> type = metadata.getClazz();
        LazyLoader loader = new LazyLoader(id, MetadataUtils.requirePrimaryKey(metadata), source);

        try {
            Class<?> proxyClass = PROXY_CLASSES.get(type);
            Constructor<?> constructor = proxyClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object proxy = constructor.newInstance();

            Field field = proxyClass.getDeclaredField(LOADER_FIELD);
            field.setAccessible(true);
            field.set(proxy, loader);
            return proxy;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(unsupported(type, "it could not be instantiated"), e);
        }
    }

    private static Class<?> defineProxyClass(Class<?> type) {
        requireExtensible(type);

        try {
            // The lookup puts the proxy into the package of the entity, so neither has to be public
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());

            return new ByteBuddy()
                    .with(new NamingStrategy.SuffixingRandom("VovkLazy"))
                    .subclass(type, ConstructorStrategy.Default.DEFAULT_CONSTRUCTOR)
                    .defineField(LOADER_FIELD, LazyLoader.class, Visibility.PRIVATE)
                    .method(isVirtual().and(not(isFinalizer())).and(not(isClone())))
                    .intercept(InvocationHandlerAdapter.toField(LOADER_FIELD))
                    .implement(LazyProxy.class)
                    .intercept(FieldAccessor.ofField(LOADER_FIELD))
                    .make()
                    .load(type.getClassLoader(), ClassLoadingStrategy.UsingLookup.of(lookup))
                    .getLoaded();
        } catch (IllegalAccessException | RuntimeException e) {
            throw new IllegalStateException(unsupported(type, "it could not be extended"), e);
        }
    }

    // A final method would run on the empty proxy and quietly return nulls
    private static void requireExtensible(Class<?> type) {
        if (Modifier.isFinal(type.getModifiers()) || Modifier.isPrivate(type.getModifiers())) {
            throw new IllegalStateException(unsupported(type, "the class is final or private"));
        }

        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method method : c.getDeclaredMethods()) {
                int modifiers = method.getModifiers();
                if (Modifier.isFinal(modifiers) && !Modifier.isStatic(modifiers) && !Modifier.isPrivate(modifiers)) {
                    throw new IllegalStateException(unsupported(type, "the method " + method.getName() + " is final"));
                }
            }
        }
    }

    private static String unsupported(Class<?> type, String reason) {
        return "Cannot load " + type.getName() + " lazily: " + reason
                + ". It needs a non-final class with non-final methods and a no-argument constructor,"
                + " otherwise use FetchType.EAGER";
    }
}
