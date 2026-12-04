/*
 *  Licensed to the Apache Software Foundation (ASF) under one or more
 *  contributor license agreements.  See the NOTICE file distributed with
 *  this work for additional information regarding copyright ownership.
 *  The ASF licenses this file to You under the Apache License, Version 2.0
 *  (the "License"); you may not use this file except in compliance with
 *  the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.apache.coyote.http2;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import org.junit.Assert;
import org.junit.Test;

public class TestHttp2ActiveStreamCount extends Http2TestBase {

    private static final long KEEP_ALIVE_TIMEOUT = 2000;

    @Test
    public void testKeepAliveTimeoutAppliesAfterExcessiveHeaders() throws Exception {
        enableHttp2(200, false, 10000, 10000, KEEP_ALIVE_TIMEOUT, 5000, 5000);
        http2Protocol.setMaxHeaderCount(5);
        configureAndStartWebApplication();
        openClientConnection();
        doHttpUpgrade();
        sendClientPreface();
        validateHttp2InitialResponse();

        List<Header> headers = new ArrayList<>();
        headers.add(new Header(":method", "GET"));
        headers.add(new Header(":scheme", "http"));
        headers.add(new Header(":path", "/simple"));
        headers.add(new Header(":authority", "localhost:" + getPort()));
        for (int i = 0; i < 10; i++) {
            headers.add(new Header("x-test-" + i, "value"));
        }

        byte[] frameHeader = new byte[9];
        ByteBuffer headersPayload = ByteBuffer.allocate(1024);
        buildGetRequest(frameHeader, headersPayload, null, headers, 3);
        writeFrame(frameHeader, headersPayload);

        parser.readFrame();
        Assert.assertEquals("3-RST-[11]\n", output.getTrace());
        output.clearTrace();

        boolean closed = false;
        try {
            while (!closed) {
                parser.readFrame();
                closed = output.getTrace().contains("Goaway");
                output.clearTrace();
            }
        } catch (SocketTimeoutException ste) {
            Assert.fail("Idle connection was still open when the client's socket read timed out");
        } catch (IOException ioe) {
            closed = true;
        }
        Assert.assertTrue(closed);
    }
}
