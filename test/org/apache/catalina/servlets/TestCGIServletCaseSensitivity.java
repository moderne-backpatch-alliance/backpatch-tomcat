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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;

import org.apache.catalina.Context;
import org.apache.catalina.Wrapper;
import org.apache.catalina.authenticator.BasicAuthenticator;
import org.apache.catalina.realm.NullRealm;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.startup.TomcatBaseTest;
import org.apache.tomcat.util.buf.ByteChunk;
import org.apache.tomcat.util.compat.JrePlatform;
import org.apache.tomcat.util.descriptor.web.LoginConfig;
import org.apache.tomcat.util.descriptor.web.SecurityCollection;
import org.apache.tomcat.util.descriptor.web.SecurityConstraint;

public class TestCGIServletCaseSensitivity extends TomcatBaseTest {

    private static final String SCRIPT =
            "echo 'Content-Type: text/plain'\n" +
            "echo ''\n" +
            "echo 'OK'\n";

    @Test
    public void testDifferentlyCasedPathDoesNotRunConstrainedScript() throws Exception {
        Assume.assumeFalse("The scripts need a POSIX shell", JrePlatform.IS_WINDOWS);

        File docBase = new File(getTemporaryDirectory(), "cgi-case");
        File cgiDir = new File(docBase, "WEB-INF/cgi");
        Assert.assertTrue(cgiDir.mkdirs());
        addDeleteOnTearDown(docBase);
        Files.write(new File(cgiDir, "public.sh").toPath(), SCRIPT.getBytes(StandardCharsets.US_ASCII));
        Files.write(new File(cgiDir, "secret.sh").toPath(), SCRIPT.getBytes(StandardCharsets.US_ASCII));

        // The bypass needs a file system that resolves a differently cased name to the script
        Assume.assumeTrue("The file system is case sensitive", new File(cgiDir, "SECRET.sh").isFile());

        Tomcat tomcat = getTomcatInstance();
        Context ctx = tomcat.addContext("", docBase.getAbsolutePath());
        ctx.setPrivileged(true);

        Wrapper w = Tomcat.addServlet(ctx, "cgi", new CGIServlet());
        w.addInitParameter("cgiPathPrefix", "WEB-INF/cgi");
        w.addInitParameter("executable", "/bin/sh");
        ctx.addServletMappingDecoded("/cgi-bin/*", "cgi");

        LoginConfig loginConfig = new LoginConfig();
        loginConfig.setAuthMethod("BASIC");
        ctx.setLoginConfig(loginConfig);
        ctx.getPipeline().addValve(new BasicAuthenticator());
        ctx.setRealm(new NullRealm());

        SecurityCollection collection = new SecurityCollection();
        collection.addPattern("/cgi-bin/secret.sh");
        SecurityConstraint constraint = new SecurityConstraint();
        constraint.setAuthConstraint(true);
        constraint.addCollection(collection);
        ctx.addConstraint(constraint);

        tomcat.start();

        ByteChunk out = new ByteChunk();
        int rc = getUrl("http://localhost:" + getPort() + "/cgi-bin/public.sh", out, null);
        Assert.assertEquals(200, rc);
        Assert.assertEquals("OK", out.toString().trim());

        out.recycle();
        rc = getUrl("http://localhost:" + getPort() + "/cgi-bin/secret.sh", out, null);
        Assert.assertEquals(403, rc);

        out.recycle();
        rc = getUrl("http://localhost:" + getPort() + "/cgi-bin/SECRET.sh", out, null);
        Assert.assertEquals(404, rc);
    }
}
