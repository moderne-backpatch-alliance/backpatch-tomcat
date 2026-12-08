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

import org.junit.Assert;
import org.junit.Test;

public class TestHttp2InitialSettingsNotAcked extends Http2TestBase {

    @Test
    public void testMaxConcurrentStreamsAppliesBeforeSettingsAck() throws Exception {
        enableHttp2(1);
        configureAndStartWebApplication();
        openClientConnection(false, false);
        doHttpUpgrade();
        sendClientPreface();
        validateHttp2InitialResponse(1);

        sendLargeGetRequest(3);

        sendSimpleGetRequest(5);

        // Stream 3 uses the rest of the connection window (1 * headers, 7 * data) and stream 5 is refused
        for (int i = 0; i < 9; i++) {
            parser.readFrame();
        }

        Assert.assertTrue(output.getTrace(),
                output.getTrace().contains("5-RST-[" + Http2Error.REFUSED_STREAM.getCode() + "]"));
    }
}
