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
package org.apache.catalina.servlets;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.servlet.ServletContext;

import org.junit.Assert;
import org.junit.Test;

import org.apache.catalina.Context;
import org.apache.catalina.Wrapper;
import org.apache.catalina.startup.ExpandWar;
import org.apache.catalina.startup.SimpleHttpClient;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.startup.TomcatBaseTest;

public class TestDefaultServletPartialPutTempFile extends TomcatBaseTest {

    private static final String CRLF = SimpleHttpClient.CRLF;
    private static final String RANGE_HEADER = "Content-Range: bytes 0-7/13" + CRLF;

    private File tempDocBase;
    private File tempDir;


    @Override
    public void setUp() throws Exception {
        super.setUp();
        tempDocBase = Files.createTempDirectory(getTemporaryDirectory().toPath(), "put").toFile();

        Tomcat tomcat = getTomcatInstance();
        Context ctxt = tomcat.addContext("", tempDocBase.getAbsolutePath());
        Wrapper w = Tomcat.addServlet(ctxt, "default", DefaultServlet.class.getName());
        w.addInitParameter("readonly", "false");
        ctxt.addServletMappingDecoded("/", "default");
        tomcat.start();
        ctxt.getResources().setCachingAllowed(false);
        tempDir = (File) ctxt.getServletContext().getAttribute(ServletContext.TEMPDIR);
    }


    @Override
    public void tearDown() {
        ExpandWar.deleteDir(tempDocBase, false);
    }


    @Test
    public void testNoTempFileAfterPartialPut() throws Exception {
        Assert.assertTrue(put("", "Starting text").contains(" 201 "));
        Assert.assertTrue(put(RANGE_HEADER, "Ending *").contains(" 204 "));

        Assert.assertArrayEquals(new String[0], tempDir.list());
    }


    @Test
    public void testNoTempFileAfterFailedPartialPut() throws Exception {
        Assert.assertTrue(put("", "Starting text").contains(" 201 "));

        for (int i = 0; i < 3; i++) {
            try (Socket socket = new Socket("localhost", getPort())) {
                OutputStream os = socket.getOutputStream();
                os.write(("PUT /test.txt HTTP/1.1" + CRLF + "Host: localhost" + CRLF + "Connection: close" + CRLF +
                        RANGE_HEADER + "Content-Length: 1000" + CRLF + CRLF + "Ending *")
                                .getBytes(StandardCharsets.ISO_8859_1));
                os.flush();
                // End of input before the promised content length causes the request body read to fail
                socket.shutdownOutput();
                readResponse(socket);
            }
        }

        Assert.assertArrayEquals(new String[0], tempDir.list());
    }


    private String put(String extraHeaders, String body) throws IOException {
        try (Socket socket = new Socket("localhost", getPort())) {
            OutputStream os = socket.getOutputStream();
            os.write(("PUT /test.txt HTTP/1.1" + CRLF + "Host: localhost" + CRLF + "Connection: close" + CRLF +
                    extraHeaders + "Content-Length: " + body.length() + CRLF + CRLF + body)
                            .getBytes(StandardCharsets.ISO_8859_1));
            os.flush();
            return readResponse(socket);
        }
    }


    private String readResponse(Socket socket) throws IOException {
        socket.setSoTimeout(30000);
        InputStream is = socket.getInputStream();
        StringBuilder response = new StringBuilder();
        byte[] buffer = new byte[1024];
        int read;
        while ((read = is.read(buffer)) != -1) {
            response.append(new String(buffer, 0, read, StandardCharsets.ISO_8859_1));
        }
        return response.toString();
    }
}
