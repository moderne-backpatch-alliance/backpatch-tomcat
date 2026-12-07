/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.tomcat.util.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;

import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;

import org.apache.catalina.Context;
import org.apache.catalina.startup.TesterServlet;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.startup.TomcatBaseTest;

public class TestSslKeyUpdate extends TomcatBaseTest {

    // More than the 100 queued handshake wraps NIO2 accepts without an intervening write
    private static final int KEY_UPDATES = 200;

    @Test
    public void testManyClientKeyUpdatesWithoutServerWrite() throws Exception {
        Assume.assumeTrue(TesterSupport.isTlsv13Available());
        boolean nio2 = getProtocol().contains("Nio2");
        Assume.assumeTrue(nio2 || getProtocol().contains("Nio"));

        Tomcat tomcat = getTomcatInstance();
        TesterSupport.initSsl(tomcat);
        Context root = tomcat.addContext("", TEMP_DIR);
        Tomcat.addServlet(root, "tester", new TesterServlet());
        root.addServletMappingDecoded("/", "tester");
        tomcat.start();

        SSLContext sslCtx = SSLContext.getInstance(Constants.SSL_PROTO_TLSv1_3);
        sslCtx.init(null, new TrustManager[] { new TesterSupport.TrustAllCerts() }, null);

        try (SSLSocket socket = (SSLSocket) sslCtx.getSocketFactory().createSocket("localhost", getPort())) {
            socket.setSoTimeout(10000);
            OutputStream os = socket.getOutputStream();
            InputStream is = socket.getInputStream();

            Assert.assertEquals("HTTP/1.1 200 ", doRequest(os, is));

            String statusLine;
            try {
                // On a TLS 1.3 connection each call sends a key update that requests one back
                for (int i = 0; i < KEY_UPDATES; i++) {
                    socket.startHandshake();
                }
                statusLine = doRequest(os, is);
            } catch (SocketTimeoutException e) {
                // NIO2 stops reading the connection but may not close it before the client times out
                if (!nio2) {
                    throw e;
                }
                statusLine = null;
            } catch (IOException e) {
                statusLine = null;
            }

            if (nio2) {
                Assert.assertNull("NIO2 should stop serving the connection", statusLine);
            } else {
                Assert.assertEquals("HTTP/1.1 200 ", statusLine);
            }
        }
    }


    private static String doRequest(OutputStream os, InputStream is) throws IOException {
        os.write(("GET / HTTP/1.1\r\n" + "Host: localhost\r\n" + "Connection: keep-alive\r\n\r\n")
                .getBytes(StandardCharsets.ISO_8859_1));
        os.flush();

        String statusLine = readLine(is);
        if (statusLine == null) {
            return null;
        }
        int contentLength = 0;
        String header;
        while ((header = readLine(is)) != null && header.length() > 0) {
            if (header.toLowerCase().startsWith("content-length:")) {
                contentLength = Integer.parseInt(header.substring(15).trim());
            }
        }
        for (int i = 0; i < contentLength; i++) {
            if (is.read() == -1) {
                break;
            }
        }
        return statusLine;
    }


    private static String readLine(InputStream is) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        int b;
        while ((b = is.read()) != -1) {
            if (b == '\n') {
                String result = line.toString("ISO-8859-1");
                return result.endsWith("\r") ? result.substring(0, result.length() - 1) : result;
            }
            line.write(b);
        }
        return null;
    }
}
