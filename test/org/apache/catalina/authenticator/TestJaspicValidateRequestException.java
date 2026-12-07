/**
 *  Licensed to the Apache Software Foundation (ASF) under one or more
 *  contributor license agreements.  See the NOTICE file distributed with
 *  this work for additional information regarding copyright ownership.
 *  The ASF licenses this file to You under the Apache License, Version 2.0
 *  (the "License"); you may not use this file except in compliance with
 *  the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.apache.catalina.authenticator;

import java.util.HashMap;
import java.util.Map;

import javax.security.auth.Subject;
import javax.security.auth.callback.CallbackHandler;
import javax.security.auth.message.AuthException;
import javax.security.auth.message.AuthStatus;
import javax.security.auth.message.MessageInfo;
import javax.security.auth.message.MessagePolicy;
import javax.security.auth.message.config.AuthConfigFactory;
import javax.security.auth.message.module.ServerAuthModule;
import javax.servlet.http.HttpServletResponse;

import org.junit.Assert;
import org.junit.Test;

import org.apache.catalina.Context;
import org.apache.catalina.authenticator.jaspic.SimpleAuthConfigProvider;
import org.apache.catalina.realm.NullRealm;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.startup.TomcatBaseTest;
import org.apache.tomcat.util.buf.ByteChunk;
import org.apache.tomcat.util.descriptor.web.LoginConfig;

public class TestJaspicValidateRequestException extends TomcatBaseTest {

    @Test
    public void testExceptionFromValidateRequestSetsInternalServerError() throws Exception {
        Tomcat tomcat = getTomcatInstance();
        Context ctx = tomcat.addContext("", null);
        Tomcat.addServlet(ctx, "hello", new HelloWorldServlet());
        ctx.addServletMappingDecoded("/", "hello");
        ctx.setRealm(new NullRealm());
        ctx.setLoginConfig(new LoginConfig("BASIC", null, null, null));
        ctx.getPipeline().addValve(new BasicAuthenticator());
        tomcat.start();

        Map<String,String> properties = new HashMap<>();
        properties.put("org.apache.catalina.authenticator.jaspic.ServerAuthModule.1",
                ThrowingServerAuthModule.class.getName());
        AuthConfigFactory factory = AuthConfigFactory.getFactory();
        String appContext = ctx.getServletContext().getVirtualServerName() + " " + ctx.getPath();
        String registrationID = factory.registerConfigProvider(new SimpleAuthConfigProvider(properties, null),
                "HttpServlet", appContext, "Throws from validateRequest");
        try {
            ByteChunk body = new ByteChunk();
            int rc = getUrl("http://localhost:" + getPort() + "/", body, null);
            Assert.assertEquals(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, rc);
            // an empty body reads as null
            String text = body.toString();
            Assert.assertTrue(text == null || !text.contains(HelloWorldServlet.RESPONSE_TEXT));
        } finally {
            factory.removeRegistration(registrationID);
        }
    }


    public static class ThrowingServerAuthModule implements ServerAuthModule {

        @Override
        public void initialize(MessagePolicy requestPolicy, MessagePolicy responsePolicy, CallbackHandler handler,
                @SuppressWarnings("rawtypes") Map options) throws AuthException {
            // NO-OP
        }

        @SuppressWarnings("rawtypes")
        @Override
        public Class[] getSupportedMessageTypes() {
            return null;
        }

        @Override
        public AuthStatus validateRequest(MessageInfo messageInfo, Subject clientSubject, Subject serviceSubject)
                throws AuthException {
            throw new AuthException();
        }

        @Override
        public AuthStatus secureResponse(MessageInfo messageInfo, Subject serviceSubject) throws AuthException {
            return AuthStatus.SEND_SUCCESS;
        }

        @Override
        public void cleanSubject(MessageInfo messageInfo, Subject subject) throws AuthException {
            // NO-OP
        }
    }
}
