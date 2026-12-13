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

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.socket.DatagramPacket;
import org.cloudburstmc.netty.channel.raknet.RakChildChannel;
import org.cloudburstmc.netty.channel.raknet.RakServerChannel;
import org.cloudburstmc.netty.handler.codec.raknet.server.RakServerRateLimiter;
import org.geysermc.geyser.GeyserImpl;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The RakNet rate limiter blocks an address for 10 seconds once it sends more datagrams than the packet limit within
 * one 10ms window. That stops floods from unknown addresses, but it also hits players who are already connected:
 * when their connection stalls (mobile networks, Wi-Fi roaming) or the server pauses (GC, a lag spike) the datagrams
 * queued up meanwhile all arrive at once. The block then outlasts the 10 second session timeout and the player is
 * disconnected.
 * <p>
 * Here, an address with an open RakNet connection is never blocked: datagrams over the limit in a window are dropped
 * instead, and RakNet resends whatever was reliable. Addresses without a connection are limited exactly as before.
 */
public class GeyserRakServerRateLimiter extends RakServerRateLimiter {
    private final RakServerChannel channel;
    private final Map<InetSocketAddress, AtomicInteger> connectedCounts = new ConcurrentHashMap<>();

    public GeyserRakServerRateLimiter(RakServerChannel channel) {
        super(channel);
        this.channel = channel;
    }

    @Override
    protected void onRakTick() {
        super.onRakTick();
        this.connectedCounts.clear();
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket datagram) throws Exception {
        InetSocketAddress address = datagram.sender();
        RakChildChannel child = this.channel.getChildChannel(address);
        if (child == null || !child.isActive() || this.isAddressBlocked(address)) {
            super.channelRead0(ctx, datagram);
            return;
        }

        int count = this.connectedCounts.computeIfAbsent(address, a -> new AtomicInteger()).incrementAndGet();
        int limit = this.getAddressMaxPacketCount(address);
        if (count > limit) {
            if (count == limit + 1) {
                GeyserImpl.getInstance().getLogger().debug("[%s] Dropping datagrams over the packet limit (%s per 10ms) instead of blocking a connected player",
                    address, limit);
            }
            return; // Released by SimpleChannelInboundHandler
        }
        ctx.fireChannelRead(datagram.retain());
    }
}
