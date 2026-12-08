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

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.MultipartConfigElement;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.junit.Assert;
import org.junit.Test;

import org.apache.catalina.Context;
import org.apache.catalina.Wrapper;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.startup.TomcatBaseTest;
import org.apache.tomcat.util.buf.ByteChunk;

public class TestRequestPartCleanup extends TomcatBaseTest {

    private static final String BOUNDARY = "----TestRequestPartCleanup";

    @Test
    public void testFailedUploadLeavesNoTemporaryFiles() throws Exception {
        File location = new File(getTemporaryDirectory(), "upload");
        Assert.assertTrue(location.mkdirs());
        addDeleteOnTearDown(location);

        Tomcat tomcat = getTomcatInstance();
        tomcat.getConnector().setMaxPostSize(100);
        Context ctx = tomcat.addContext("", null);
        Wrapper w = Tomcat.addServlet(ctx, "parts", new PartsServlet());
        // A threshold of zero writes every non-empty part to a file in the location
        w.setMultipartConfigElement(new MultipartConfigElement(location.getAbsolutePath(), -1, -1, 0));
        ctx.addServletMappingDecoded("/", "parts");
        tomcat.start();

        char[] large = new char[200];
        Arrays.fill(large, 'x');
        StringBuilder body = new StringBuilder();
        body.append("--").append(BOUNDARY).append("\r\n");
        body.append("Content-Disposition: form-data; name=\"file\"; filename=\"a.txt\"\r\n");
        body.append("Content-Type: text/plain\r\n\r\n");
        body.append("file content\r\n");
        body.append("--").append(BOUNDARY).append("\r\n");
        body.append("Content-Disposition: form-data; name=\"field\"\r\n\r\n");
        body.append(large).append("\r\n");
        body.append("--").append(BOUNDARY).append("--\r\n");

        Map<String,List<String>> reqHead = new HashMap<>();
        reqHead.put("Content-Type", Collections.singletonList("multipart/form-data; boundary=" + BOUNDARY));
        ByteChunk res = new ByteChunk();
        int rc = postUrl(body.toString().getBytes(StandardCharsets.ISO_8859_1),
                "http://localhost:" + getPort() + "/", res, reqHead, null);
        Assert.assertEquals(HttpServletResponse.SC_OK, rc);
        Assert.assertEquals("rejected", res.toString().trim());

        String[] left = location.list();
        Assert.assertNotNull(left);
        Assert.assertEquals(Arrays.toString(left), 0, left.length);
    }

    private static class PartsServlet extends HttpServlet {

        private static final long serialVersionUID = 1L;

        @Override
        protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
            resp.setContentType("text/plain");
            PrintWriter pw = resp.getWriter();
            try {
                pw.print("parts=" + req.getParts().size());
            } catch (Exception e) {
                pw.print("rejected");
            }
        }
    }
}
