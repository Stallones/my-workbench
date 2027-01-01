package cn.iocoder.yudao.module.erp.architecture;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.mockito.Mockito;
import org.mockito.invocation.Invocation;
import org.mockito.listeners.MockCreationListener;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Auto-registered JUnit 5 extension that checks every mocked MyBatis-Plus
 * {@link BaseMapper#insert} / {@link BaseMapper#insertBatch} invocation against
 * the effective PostgreSQL schema parsed from Flyway migrations.
 *
 * <p>Prevents Mockito mapper unit tests from giving a false green when a service
 * writes {@code null} into a {@code NOT NULL} column with no {@code DEFAULT}
 * (e.g. {@code erp_contract.party_type} before V83, {@code erp_purchase_in.account_id} before V47).
 */
public class FlywayInsertNullabilityGuard implements BeforeAllCallback, AfterEachCallback {

    private static final AtomicBoolean LISTENER_REGISTERED = new AtomicBoolean(false);

    private static final ThreadLocal<Set<Object>> TRACKED_MAPPERS =
            ThreadLocal.withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<>()));

    private static final MockCreationListener LISTENER = (mock, settings) -> {
        if (mock instanceof BaseMapper<?>) {
            TRACKED_MAPPERS.get().add(mock);
        }
    };

    @Override
    public void beforeAll(ExtensionContext context) {
        ensureListenerRegistered();
    }

    @Override
    public void afterEach(ExtensionContext context) {
        Set<Object> mappers = Collections.newSetFromMap(new IdentityHashMap<>());
        mappers.addAll(TRACKED_MAPPERS.get());
        TRACKED_MAPPERS.get().clear();

        if (context.getExecutionException().isPresent()) {
            return;
        }

        context.getTestInstance().ifPresent(instance -> collectFieldMappers(instance, mappers));
        if (mappers.isEmpty()) {
            return;
        }

        FlywaySchemaRegistry registry = FlywaySchemaRegistry.current();
        List<String> violations = new ArrayList<>();
        for (Object mapper : mappers) {
            for (Invocation invocation : Mockito.mockingDetails(mapper).getInvocations()) {
                String methodName = invocation.getMethod().getName();
                Object[] args = invocation.getArguments();
                if (args == null || args.length == 0 || args[0] == null) {
                    continue;
                }
                String location = invocation.getLocation().toString();
                if ("insert".equals(methodName) && args.length == 1) {
                    violations.addAll(registry.validateInsert(args[0], location));
                } else if ("insertBatch".equals(methodName) && args[0] instanceof Collection<?> batch) {
                    for (Object entity : batch) {
                        if (entity != null) {
                            violations.addAll(registry.validateInsert(entity, location));
                        }
                    }
                }
            }
        }

        if (!violations.isEmpty()) {
            throw new AssertionError(
                    "FlywayInsertNullabilityGuard detected NOT NULL constraint violation(s) on mocked mapper insert:\n  - "
                            + String.join("\n  - ", violations));
        }
    }

    private static void ensureListenerRegistered() {
        if (LISTENER_REGISTERED.compareAndSet(false, true)) {
            Mockito.framework().addListener(LISTENER);
        }
    }

    private static void collectFieldMappers(Object instance, Set<Object> mappers) {
        Class<?> current = instance.getClass();
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(instance);
                    if (value instanceof BaseMapper<?> && Mockito.mockingDetails(value).isMock()) {
                        mappers.add(value);
                    }
                } catch (IllegalAccessException | RuntimeException ignored) {
                    // Best-effort scan for mocks declared as test fields
                }
            }
            current = current.getSuperclass();
        }
    }
}
