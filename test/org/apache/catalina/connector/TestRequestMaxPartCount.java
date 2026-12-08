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

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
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
import org.apache.tomcat.util.IntrospectionUtils;
import org.apache.tomcat.util.buf.ByteChunk;

public class TestRequestMaxPartCount extends TomcatBaseTest {

    private static final String BOUNDARY = "----TestRequestMaxPartCount";

    @Test
    public void testDefaultLimitRejectsMorePartsThanFifty() throws Exception {
        Assert.assertEquals("rejected", doRequest(null, 51));
    }

    @Test
    public void testDefaultLimitAcceptsFiftyParts() throws Exception {
        Assert.assertEquals("parts=50", doRequest(null, 50));
    }

    @Test
    public void testNegativeLimitAcceptsMorePartsThanFifty() throws Exception {
        Assert.assertEquals("parts=51", doRequest("-1", 51));
    }

    @Test
    public void testLowerLimitRejectsMoreParts() throws Exception {
        Assert.assertEquals("rejected", doRequest("5", 6));
    }

    private String doRequest(String maxPartCount, int partCount) throws Exception {
        Tomcat tomcat = getTomcatInstance();
        if (maxPartCount != null) {
            IntrospectionUtils.setProperty(tomcat.getConnector(), "maxPartCount", maxPartCount);
        }
        Context ctx = tomcat.addContext("", null);
        Wrapper w = Tomcat.addServlet(ctx, "parts", new PartCountServlet());
        w.setMultipartConfigElement(new MultipartConfigElement(""));
        ctx.addServletMappingDecoded("/", "parts");
        tomcat.start();

        StringBuilder body = new StringBuilder();
        for (int i = 0; i < partCount; i++) {
            body.append("--").append(BOUNDARY).append("\r\n");
            body.append("Content-Disposition: form-data; name=\"p").append(i).append("\"\r\n\r\n");
            body.append("v").append(i).append("\r\n");
        }
        body.append("--").append(BOUNDARY).append("--\r\n");

        Map<String,List<String>> reqHead = new HashMap<>();
        reqHead.put("Content-Type", Collections.singletonList(
                "multipart/form-data; boundary=" + BOUNDARY));
        ByteChunk res = new ByteChunk();
        int rc = postUrl(body.toString().getBytes(StandardCharsets.ISO_8859_1),
                "http://localhost:" + getPort() + "/", res, reqHead, null);
        Assert.assertEquals(HttpServletResponse.SC_OK, rc);
        return res.toString().trim();
    }

    private static class PartCountServlet extends HttpServlet {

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
