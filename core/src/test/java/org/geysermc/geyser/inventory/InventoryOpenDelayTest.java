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

package org.geysermc.geyser.inventory;

import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.util.InventoryUtils;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.concurrent.TimeUnit;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Menus that switch pages close one container and open the next straight away. The Bedrock client throws away a
 * container opened while it still animates the previous one closed (https://github.com/GeyserMC/Geyser/issues/6858).
 */
class InventoryOpenDelayTest {

    @Test
    void opensRightAwayWhenNothingClosedRecently() {
        mockContext(() -> {
            GeyserSession session = session(0);
            InventoryHolder<?> holder = holder(session);

            InventoryUtils.displayInventory(holder);

            verify(holder).openInventory();
            verify(session, never()).scheduleInEventLoop(any(), anyLong(), any());
        });
    }

    @Test
    void waitsForTheCloseAnimationAfterAClose() {
        mockContext(() -> {
            GeyserSession session = session(System.currentTimeMillis());
            InventoryHolder<?> holder = holder(session);

            InventoryUtils.displayInventory(holder);

            verify(holder, never()).openInventory();
            verify(holder).pending(true);
            ArgumentCaptor<Long> delay = ArgumentCaptor.forClass(Long.class);
            verify(session).scheduleInEventLoop(any(), delay.capture(), eq(TimeUnit.MILLISECONDS));
            assertTrue(delay.getValue() > 0 && delay.getValue() <= 300, "delay was " + delay.getValue());
        });
    }

    private static GeyserSession session(long lastContainerCloseTime) {
        GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
        when(session.getLastContainerCloseTime()).thenReturn(lastContainerCloseTime);
        return session;
    }

    private static InventoryHolder<?> holder(GeyserSession session) {
        InventoryHolder<?> holder = mock(InventoryHolder.class, RETURNS_DEEP_STUBS);
        when(holder.session()).thenReturn(session);
        when(holder.prepareInventory()).thenReturn(true);
        when(holder.requiresOpeningDelay()).thenReturn(false);
        when(holder.bedrockId()).thenReturn(3);
        return holder;
    }
}
