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

package org.geysermc.geyser.network.bedrock;

import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.EncoderException;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.session.GeyserSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class InvalidPacketHandlerTest {
    // Worded as Netty words it, from MessageToMessageCodec's anonymous encoder
    private static final String EMPTY_ENCODE = "MessageToMessageCodec$2 must produce at least one message.";

    private MockedStatic<GeyserImpl> geyserInstance;
    private GeyserSession session;
    private EmbeddedChannel channel;

    @BeforeEach
    void setUp() {
        GeyserImpl geyser = mock(GeyserImpl.class, RETURNS_DEEP_STUBS);
        geyserInstance = mockStatic(GeyserImpl.class);
        geyserInstance.when(GeyserImpl::getInstance).thenReturn(geyser);

        session = mock(GeyserSession.class);
        InvalidPacketHandler handler = new InvalidPacketHandler();
        handler.setSession(session);
        channel = new EmbeddedChannel(handler);
    }

    @AfterEach
    void tearDown() {
        channel.finishAndReleaseAll();
        geyserInstance.close();
    }

    @Test
    void emptyEncodeKeepsThePlayerConnected() {
        channel.pipeline().fireExceptionCaught(new EncoderException(EMPTY_ENCODE));
        channel.pipeline().fireExceptionCaught(new EncoderException(EMPTY_ENCODE));

        verify(session, never()).disconnect(anyString());
        verify(session, never()).forciblyCloseUpstream();
        assertTrue(channel.isOpen());
    }

    @Test
    void otherErrorsStillKickAfterAnEmptyEncode() {
        channel.pipeline().fireExceptionCaught(new EncoderException(EMPTY_ENCODE));
        channel.pipeline().fireExceptionCaught(new IllegalStateException("broken"));

        verify(session).disconnect("An internal error occurred!");
        verify(session).forciblyCloseUpstream();
    }

    @Test
    void onlyTheEmptyEncodeIsRecognised() {
        assertTrue(InvalidPacketHandler.isEmptyEncode(new EncoderException(EMPTY_ENCODE)));
        // An encoder that failed has a cause and may have left the stream broken
        assertFalse(InvalidPacketHandler.isEmptyEncode(new EncoderException(new IllegalStateException())));
        assertFalse(InvalidPacketHandler.isEmptyEncode(new EncoderException("something else")));
        assertFalse(InvalidPacketHandler.isEmptyEncode(new IllegalStateException(EMPTY_ENCODE)));
    }
}
