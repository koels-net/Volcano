/*
 * Copyright (c) 2019-2026 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.network.bedrock.raknet;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.socket.DatagramPacket;
import org.cloudburstmc.netty.channel.raknet.RakChildChannel;
import org.cloudburstmc.netty.channel.raknet.RakServerChannel;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GeyserRakServerRateLimiterTest {
    private static final int LIMIT = 120;
    private static final InetSocketAddress SERVER = new InetSocketAddress("127.0.0.1", 19132);
    private static final InetSocketAddress PLAYER = new InetSocketAddress("10.0.0.2", 50000);

    @Test
    void connectedPlayerBurstIsTrimmedNotBlocked() throws Exception {
        mockContext(() -> {
            RakServerChannel channel = channel(true);
            GeyserRakServerRateLimiter limiter = new GeyserRakServerRateLimiter(channel);
            ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);

            // A stalled connection delivering its backlog at once
            read(limiter, ctx, LIMIT + 30);
            verify(ctx, times(LIMIT)).fireChannelRead(any());
            assertFalse(limiter.isAddressBlocked(PLAYER), "a connected player must not be blocked");

            // The next window starts from zero
            limiter.onRakTick();
            read(limiter, ctx, 1);
            verify(ctx, times(LIMIT + 1)).fireChannelRead(any());
        });
    }

    @Test
    void unconnectedAddressIsStillBlocked() throws Exception {
        mockContext(() -> {
            GeyserRakServerRateLimiter limiter = new GeyserRakServerRateLimiter(channel(false));
            read(limiter, mock(ChannelHandlerContext.class), LIMIT + 1);
            assertTrue(limiter.isAddressBlocked(PLAYER));
        });
    }

    private static RakServerChannel channel(boolean connected) {
        RakServerChannel channel = mock(RakServerChannel.class, RETURNS_DEEP_STUBS);
        when(channel.config().getPacketLimit()).thenReturn(LIMIT);
        when(channel.config().getGlobalPacketLimit()).thenReturn(100_000);
        if (connected) {
            RakChildChannel child = mock(RakChildChannel.class);
            when(child.isActive()).thenReturn(true);
            when(channel.getChildChannel(PLAYER)).thenReturn(child);
        } else {
            when(channel.getChildChannel(any())).thenReturn(null);
        }
        return channel;
    }

    private static void read(GeyserRakServerRateLimiter limiter, ChannelHandlerContext ctx, int datagrams) {
        try {
            for (int i = 0; i < datagrams; i++) {
                DatagramPacket datagram = new DatagramPacket(Unpooled.buffer(1).writeByte(0), SERVER, PLAYER);
                limiter.channelRead0(ctx, datagram);
                datagram.release();
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
