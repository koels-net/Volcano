/*
 * Copyright (c) 2026 GeyserMC. http://geysermc.org
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 * @author GeyserMC
 * @link https://github.com/GeyserMC/Geyser
 */

package org.geysermc.geyser.entity;

import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataMap;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataType;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeyserEntityDataManagerTest {
    private static final List<EntityDataType<?>> TYPES = List.of(
        EntityDataTypes.VARIANT, EntityDataTypes.EFFECT_COLOR, EntityDataTypes.HURT_TICKS, EntityDataTypes.HURT_DIRECTION,
        EntityDataTypes.VALUE, EntityDataTypes.HORSE_FLAGS, EntityDataTypes.DISPLAY_OFFSET, EntityDataTypes.OLD_SWELL,
        EntityDataTypes.SWELL_DIRECTION, EntityDataTypes.PLAYER_INDEX, EntityDataTypes.MARK_VARIANT,
        EntityDataTypes.CONTAINER_SIZE, EntityDataTypes.FUSE_TIME, EntityDataTypes.STRUCTURAL_INTEGRITY);

    @BeforeAll
    static void loadRegistry() {
        // Loaded here because a static mock only covers this thread, not the ones racing below
        GeyserMockContext.mockContext(() -> {
            try {
                Class.forName(EntityDataBehaviorRegistry.class.getName());
            } catch (ClassNotFoundException e) {
                throw new AssertionError(e);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static void putAll(GeyserEntityDataManager manager, int seed) {
        for (int i = 0; i < TYPES.size(); i++) {
            EntityDataType<Integer> type = (EntityDataType<Integer>) TYPES.get((i + seed) % TYPES.size());
            manager.put(type, seed);
        }
    }

    /**
     * The API writes metadata from any thread while the session thread sends it, which once corrupted the map
     * (GeyserMC/Geyser#6893). Writers and the sender racing must neither throw nor lose entries.
     */
    @Test
    void concurrentWritesAndAppliesStayConsistent() throws Exception {
        GeyserEntityDataManager manager = new GeyserEntityDataManager();
        ExecutorService pool = Executors.newFixedThreadPool(3);
        AtomicBoolean stop = new AtomicBoolean();
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> writerA = pool.submit(() -> { await(start); for (int i = 0; i < 200_000; i++) putAll(manager, i); });
            Future<?> writerB = pool.submit(() -> { await(start); for (int i = 0; i < 200_000; i++) putAll(manager, i + 5); });
            Future<?> sender = pool.submit(() -> {
                await(start);
                while (!stop.get()) {
                    EntityDataMap map = new EntityDataMap();
                    manager.apply(map);
                    // Each entry put by a writer is a whole one, never a torn one
                    map.forEach((type, value) -> assertTrue(TYPES.contains(type)));
                }
            });
            start.countDown();
            writerA.get(60, TimeUnit.SECONDS);
            writerB.get(60, TimeUnit.SECONDS);
            stop.set(true);
            sender.get(60, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        putAll(manager, 0);
        EntityDataMap map = new EntityDataMap();
        manager.apply(map);
        assertEquals(TYPES.size(), map.size());
        assertTrue(!manager.hasEntries());
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }
}
