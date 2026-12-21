package org.mvel3.shadow;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.CertaintyFactor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ShadowRegistryTest {

    @Imperfect(dimensions = {CertaintyFactor.class})
    public record Diagnosis(String name) {}

    @Test
    void registerAndLookupSchema() {
        ShadowRegistry registry = new ShadowRegistry();
        ShadowSchema schema = ShadowSchema.fromClass(Diagnosis.class);
        registry.register(schema);
        assertThat(registry.schemaFor(Diagnosis.class)).isSameAs(schema);
    }

    @Test
    void schemaFor_unregistered_returnsNull() {
        ShadowRegistry registry = new ShadowRegistry();
        assertThat(registry.schemaFor(String.class)).isNull();
    }

    @Test
    void attachAndGet_roundTrips() {
        ShadowRegistry registry = new ShadowRegistry();
        ShadowSchema schema = ShadowSchema.fromClass(Diagnosis.class);
        registry.register(schema);
        Diagnosis d = new Diagnosis("flu");
        Shadow shadow = Shadow.create(schema);
        shadow.set(0, 0, new CertaintyFactor(0.7));
        registry.attach(d, shadow);
        assertThat(registry.get(d).get(0, 0)).isEqualTo(new CertaintyFactor(0.7));
    }

    @Test
    void get_unattached_throwsShadowNotAttached() {
        ShadowRegistry registry = new ShadowRegistry();
        Diagnosis d = new Diagnosis("flu");
        assertThatThrownBy(() -> registry.get(d))
                .isInstanceOf(ShadowNotAttachedException.class)
                .hasMessageContaining("Diagnosis");
    }

    @Test
    void identitySemantics_equalObjectsDifferentInstances() {
        ShadowRegistry registry = new ShadowRegistry();
        ShadowSchema schema = ShadowSchema.fromClass(Diagnosis.class);
        Diagnosis d1 = new Diagnosis("flu");
        Diagnosis d2 = new Diagnosis("flu");
        Shadow s1 = Shadow.create(schema);
        s1.set(0, 0, new CertaintyFactor(0.7));
        registry.attach(d1, s1);
        assertThatThrownBy(() -> registry.get(d2))
                .isInstanceOf(ShadowNotAttachedException.class);
    }

    @Test
    void concurrentAttachAndGet() throws Exception {
        ShadowRegistry registry = new ShadowRegistry();
        ShadowSchema   schema   = ShadowSchema.fromClass(Diagnosis.class);
        registry.register(schema);

        int threadCount    = 8;
        int itemsPerThread = 100;
        var latch          = new java.util.concurrent.CountDownLatch(1);
        var done           = new java.util.concurrent.CountDownLatch(threadCount);
        var errors         = new java.util.concurrent.atomic.AtomicInteger(0);

        for (int t = 0; t < threadCount; t++) {
            new Thread(() -> {
                try {
                    latch.await();
                    for (int i = 0; i < itemsPerThread; i++) {
                        Diagnosis d      = new Diagnosis("d-" + i);
                        Shadow    shadow = Shadow.create(schema);
                        shadow.set(0, 0, new CertaintyFactor(0.5));
                        registry.attach(d, shadow);
                        Shadow retrieved = registry.get(d);
                        if (retrieved != shadow) {errors.incrementAndGet();}
                    }
                } catch (Exception e) {
                    errors.incrementAndGet();
                } finally {
                    done.countDown();
                }
            }).start();
        }

        latch.countDown();
        done.await();
        assertThat(errors.get()).isZero();
    }


}
