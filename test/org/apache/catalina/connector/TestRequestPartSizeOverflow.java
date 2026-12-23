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
package org.apache.catalina.connector;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.servlet.MultipartConfigElement;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.junit.Assert;
import org.junit.Test;

import org.apache.catalina.Context;
import org.apache.catalina.Globals;
import org.apache.catalina.Wrapper;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.startup.TomcatBaseTest;

public class TestRequestPartSizeOverflow extends TomcatBaseTest {

    private static final String BOUNDARY = "----TestRequestPartSizeOverflow";
    private static final String VALUE = "value";

    @Test
    public void testFieldWithinMaxPostSizeIsAccepted() throws Exception {
        Assert.assertEquals("parts=2", postTwoFields(VALUE.length()));
    }

    @Test
    public void testFieldLargerThanIntegerRangeExceedsMaxPostSize() throws Exception {
        Assert.assertEquals("POST_TOO_LARGE", postTwoFields(Integer.MAX_VALUE + 1L));
    }

    // The size of a field is the length of its temporary file, read once the whole request has arrived. Extending that
    // file while the request is under way gives a field of any size without sending or storing it.
    private String postTwoFields(long firstFieldSize) throws Exception {
        File location = new File(getTemporaryDirectory(), "overflow-" + firstFieldSize);
        Assert.assertTrue(location.mkdirs());
        addDeleteOnTearDown(location);

        Tomcat tomcat = getTomcatInstance();
        tomcat.getConnector().setMaxPostSize(100);
        Context ctx = tomcat.addContext("", null);
        Wrapper w = Tomcat.addServlet(ctx, "parts", new PartsServlet());
        w.setMultipartConfigElement(new MultipartConfigElement(location.getAbsolutePath(), -1, -1, 0));
        ctx.addServletMappingDecoded("/", "parts");
        tomcat.start();

        byte[] first = (field("a") + "--" + BOUNDARY + "\r\n").getBytes(StandardCharsets.ISO_8859_1);
        byte[] second = (field("b").substring(BOUNDARY.length() + 4) + "--" + BOUNDARY + "--\r\n")
                .getBytes(StandardCharsets.ISO_8859_1);

        HttpURLConnection connection = (HttpURLConnection) new URL("http://localhost:" + getPort() + "/").openConnection();
        connection.setDoOutput(true);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + BOUNDARY);
        connection.setFixedLengthStreamingMode(first.length + second.length);
        try (OutputStream out = connection.getOutputStream()) {
            out.write(first);
            out.flush();
            try (RandomAccessFile file = new RandomAccessFile(waitForFile(location), "rw")) {
                file.setLength(firstFieldSize);
            }
            out.write(second);
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(connection.getInputStream(), StandardCharsets.ISO_8859_1))) {
            return reader.readLine();
        }
    }

    private static String field(String name) {
        return "--" + BOUNDARY + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + VALUE + "\r\n";
    }

    private static File waitForFile(File location) throws InterruptedException {
        for (int i = 0; i < 1000; i++) {
            File[] files = location.listFiles();
            if (files != null && files.length == 1 && files[0].length() == VALUE.length()) {
                return files[0];
            }
            Thread.sleep(10);
        }
        throw new AssertionError("The first field was not written to " + location);
    }

    private static class PartsServlet extends HttpServlet {

        private static final long serialVersionUID = 1L;

        @Override
        protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            resp.setContentType("text/plain");
            String result;
            try {
                result = "parts=" + req.getParts().size();
            } catch (Exception e) {
                result = String.valueOf(req.getAttribute(Globals.PARAMETER_PARSE_FAILED_REASON_ATTR));
            }
            resp.getWriter().println(result);
        }
    }
}
