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

package org.geysermc.geyser.network.bedrock.nethernet;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.util.concurrent.ScheduledFuture;
import org.cloudburstmc.netty.channel.TransportDisconnectReason;
import org.cloudburstmc.netty.channel.nethernet.NetherNetChannel;
import org.geysermc.geyser.GeyserLogger;
import tel.schich.libdatachannel.SctpStats;

import java.util.concurrent.TimeUnit;

/**
 * Closes a NetherNet connection whose outbound direction has stopped making progress.
 * <p>
 * usrsctp clears the association's error counter on every DATA chunk it receives from the peer, so a client that
 * keeps sending (movement, chat) keeps the association alive even when none of the server's data is being
 * acknowledged. Nothing else notices: the channel hands every write to libdatachannel and only closes past 64 MiB of
 * backlog, and Geyser never checks writability. The player then sees a frozen world while their input still
 * arrives. This closes such a connection so the client can reconnect.
 */
final class NetherNetStallDetector extends ChannelInboundHandlerAdapter {
    static final String NAME = "geyser-nethernet-stall-detector";

    /** How long outbound data may sit unacknowledged, with retransmission timeouts firing, before the connection is closed. 0 disables. */
    private static final long STALL_MILLIS = TimeUnit.SECONDS.toMillis(Integer.getInteger("Geyser.NetherNetStallSeconds", 30));
    private static final long SAMPLE_MILLIS = 5000;
    /** Retransmission timeouts within the window; a healthy connection has next to none since the usrsctp T3-rtx fix. */
    private static final long MIN_TIMEOUTS = 3;

    private final GeyserLogger logger;
    private ScheduledFuture<?> task;

    private long windowStart = -1;
    private long timeoutsAtStart;
    private long backlogAtStart;

    NetherNetStallDetector(GeyserLogger logger) {
        this.logger = logger;
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        if (STALL_MILLIS > 0 && ctx.channel() instanceof NetherNetChannel channel) {
            task = ctx.executor().scheduleAtFixedRate(() -> sample(ctx, channel), SAMPLE_MILLIS, SAMPLE_MILLIS, TimeUnit.MILLISECONDS);
        }
        super.channelActive(ctx);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        cancel();
        super.channelInactive(ctx);
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        cancel();
    }

    private void cancel() {
        if (task != null) {
            task.cancel(false);
            task = null;
        }
    }

    private void sample(ChannelHandlerContext ctx, NetherNetChannel channel) {
        if (!channel.isActive()) {
            cancel();
            return;
        }
        SctpStats stats = channel.sctpStats();
        long now = System.currentTimeMillis();
        // Nothing in flight, or the backlog shrank: the client is acknowledging data, so start over
        if (stats == null || stats.unackedChunks() == 0 || (windowStart >= 0 && stats.sendQueueBytes() < backlogAtStart)) {
            windowStart = -1;
            return;
        }
        if (windowStart < 0) {
            windowStart = now;
            timeoutsAtStart = stats.dataTimeouts();
            backlogAtStart = stats.sendQueueBytes();
            return;
        }
        long timeouts = stats.dataTimeouts() - timeoutsAtStart;
        if (now - windowStart < STALL_MILLIS || timeouts < MIN_TIMEOUTS) {
            return;
        }

        logger.warning("Closing NetherNet connection " + channel.id() + ": its outbound data has made no progress for "
            + (now - windowStart) / 1000 + " s (" + timeouts + " retransmission timeouts, rto " + stats.rto().toMillis()
            + " ms, " + stats.unackedChunks() + " chunks in flight, " + NetherNetConnectionStats.bytes(stats.sendQueueBytes())
            + " queued, peer window " + NetherNetConnectionStats.bytes(stats.peerReceiveWindow()) + ", writable "
            + channel.isWritable() + ")");
        cancel();
        ctx.pipeline().fireUserEventTriggered(TransportDisconnectReason.TIMED_OUT);
        ctx.channel().close();
    }
}
