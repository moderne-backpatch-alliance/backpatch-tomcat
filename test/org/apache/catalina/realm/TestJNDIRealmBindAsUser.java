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
package org.apache.catalina.realm;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Hashtable;

import javax.naming.AuthenticationException;
import javax.naming.Context;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.DirContext;

import org.junit.Assert;
import org.junit.Test;

import org.apache.juli.logging.LogFactory;

public class TestJNDIRealmBindAsUser {

    private static final String USER_DN = "uid=test,ou=people,dc=example,dc=com";
    private static final String PASSWORD = "correct";

    @Test
    public void testGssapiBindRejectsWrongPassword() throws Exception {
        DirContext context = directory("GSSAPI");

        Assert.assertFalse(bindAsUser(context, "wrong"));
        Assert.assertEquals("GSSAPI", context.getEnvironment().get(Context.SECURITY_AUTHENTICATION));
    }

    @Test
    public void testGssapiBindAcceptsCorrectPassword() throws Exception {
        DirContext context = directory("GSSAPI");

        Assert.assertTrue(bindAsUser(context, PASSWORD));
        Assert.assertEquals("GSSAPI", context.getEnvironment().get(Context.SECURITY_AUTHENTICATION));
    }

    @Test
    public void testSimpleBindRejectsWrongPassword() throws Exception {
        Assert.assertFalse(bindAsUser(directory(null), "wrong"));
    }


    private static boolean bindAsUser(DirContext context, String credentials) throws Exception {
        JNDIRealm realm = new JNDIRealm();
        realm.containerLog = LogFactory.getLog(TestJNDIRealmBindAsUser.class);
        JNDIRealm.User user = new JNDIRealm.User("test", USER_DN, null, null, null);
        return realm.bindAsUser(context, user, credentials);
    }


    /*
     * A directory whose bind ignores the principal and credentials when the
     * environment selects GSSAPI, as a SASL GSSAPI bind uses the Kerberos
     * identity of the server rather than the user's password.
     */
    private static DirContext directory(String authentication) {
        final Hashtable<Object,Object> environment = new Hashtable<>();
        if (authentication != null) {
            environment.put(Context.SECURITY_AUTHENTICATION, authentication);
        }
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                switch (method.getName()) {
                    case "getEnvironment":
                        return environment.clone();
                    case "addToEnvironment":
                        return environment.put(args[0], args[1]);
                    case "removeFromEnvironment":
                        return environment.remove(args[0]);
                    case "getAttributes":
                        if ("GSSAPI".equals(environment.get(Context.SECURITY_AUTHENTICATION)) ||
                                USER_DN.equals(environment.get(Context.SECURITY_PRINCIPAL)) &&
                                PASSWORD.equals(environment.get(Context.SECURITY_CREDENTIALS))) {
                            return new BasicAttributes();
                        }
                        throw new AuthenticationException();
                    default:
                        throw new UnsupportedOperationException(method.getName());
                }
            }
        };
        return (DirContext) Proxy.newProxyInstance(TestJNDIRealmBindAsUser.class.getClassLoader(),
                new Class<?>[] { DirContext.class }, handler);
    }
}
